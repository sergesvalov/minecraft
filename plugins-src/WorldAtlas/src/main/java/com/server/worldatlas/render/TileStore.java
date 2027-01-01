package com.server.worldatlas.render;

import org.bukkit.World;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Stores 512×512 PNG map tiles under {@code <dataFolder>/tiles/<world>/r.<rx>.<rz>.png}.
 * Uses {@link Math#floorDiv} and {@link Math#floorMod} so negative chunk coordinates map accurately.
 */
public final class TileStore {

    public static final int TILE_CHUNKS = 32;
    public static final int TILE_SIZE = TILE_CHUNKS * 16; // 512

    private static final Pattern MCA_PATTERN = Pattern.compile("^r\\.(-?\\d+)\\.(-?\\d+)\\.mca$");
    private static final Pattern TILE_PATTERN = Pattern.compile("^r\\.(-?\\d+)\\.(-?\\d+)\\.png$");

    public record TileKey(String world, int rx, int rz) {
    }

    public record RegionFile(int rx, int rz, Path path) {
    }

    private final Path tilesRoot;
    private final int maxCachedTiles;
    private final Logger logger;

    private final Map<TileKey, BufferedImage> cache;
    private final Set<TileKey> dirty = new HashSet<>();
    private final AtomicLong revisionSeq = new AtomicLong(System.currentTimeMillis());
    private final Map<String, Map<Long, Long>> tileRevisions = new ConcurrentHashMap<>();
    private final Map<String, Set<Long>> knownTileKeys = new ConcurrentHashMap<>();

    public TileStore(Path dataFolder, int maxCachedTiles, Logger logger) {
        this.tilesRoot = dataFolder.resolve("tiles");
        this.maxCachedTiles = Math.max(2, maxCachedTiles);
        this.logger = logger;
        this.cache = new LinkedHashMap<>(16, 0.75f, true);
        scanExistingTiles();
    }

    public static int tileCoord(int chunkCoord) {
        return Math.floorDiv(chunkCoord, TILE_CHUNKS);
    }

    public static int localChunk(int chunkCoord) {
        return Math.floorMod(chunkCoord, TILE_CHUNKS);
    }

    public synchronized void paintChunk(ChunkSurface surface) {
        int rx = tileCoord(surface.cx());
        int rz = tileCoord(surface.cz());
        TileKey key = new TileKey(surface.world(), rx, rz);
        BufferedImage img = getOrLoad(key);
        int baseX = localChunk(surface.cx()) * 16;
        int baseZ = localChunk(surface.cz()) * 16;
        img.setRGB(baseX, baseZ, 16, 16, surface.argb(), 0, 16);
        dirty.add(key);
        markRevision(surface.world(), rx, rz, revisionSeq.incrementAndGet());
    }

    public synchronized void saveRenderedTile(String world, int rx, int rz, BufferedImage rendered) {
        TileKey key = new TileKey(world, rx, rz);
        writeTile(key, rendered);
        if (cache.containsKey(key)) {
            cache.put(key, rendered);
            dirty.remove(key);
        }
        markRevision(world, rx, rz, revisionSeq.incrementAndGet());
    }

    public synchronized int flushDirty() {
        if (dirty.isEmpty()) {
            return 0;
        }
        int flushed = 0;
        for (Iterator<TileKey> it = dirty.iterator(); it.hasNext(); ) {
            TileKey key = it.next();
            BufferedImage img = cache.get(key);
            if (img != null) {
                writeTile(key, img);
                flushed++;
            }
            it.remove();
        }
        return flushed;
    }

    public boolean hasTile(String world, int rx, int rz) {
        Set<Long> set = knownTileKeys.get(world);
        if (set != null && set.contains(pack(rx, rz))) {
            return true;
        }
        return Files.exists(tilePath(world, rx, rz));
    }

    public List<int[]> listTiles(String world) {
        List<int[]> result = new ArrayList<>();
        Set<Long> set = knownTileKeys.get(world);
        if (set == null) {
            return result;
        }
        synchronized (set) {
            for (long packed : set) {
                result.add(new int[]{(int) (packed >> 32), (int) packed});
            }
        }
        return result;
    }

    public List<long[]> listTilesWithRevision(String world) {
        List<long[]> result = new ArrayList<>();
        Map<Long, Long> revs = tileRevisions.get(world);
        if (revs == null) {
            return result;
        }
        for (Map.Entry<Long, Long> e : revs.entrySet()) {
            long packed = e.getKey();
            result.add(new long[]{(int) (packed >> 32), (int) packed, e.getValue()});
        }
        return result;
    }

    public synchronized byte[] readTileBytes(String world, int rx, int rz) {
        TileKey key = new TileKey(world, rx, rz);
        BufferedImage cached = cache.get(key);
        if (cached != null) {
            try {
                ByteArrayOutputStream baos = new ByteArrayOutputStream(32_768);
                ImageIO.write(cached, "png", baos);
                return baos.toByteArray();
            } catch (IOException e) {
                if (logger != null) {
                    logger.warning("Failed to encode cached tile " + key + ": " + e.getMessage());
                }
                return null;
            }
        }
        Path file = tilePath(world, rx, rz);
        if (!Files.exists(file)) {
            return null;
        }
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            return null;
        }
    }

    private BufferedImage getOrLoad(TileKey key) {
        BufferedImage img = cache.get(key);
        if (img != null) {
            return img;
        }
        // Evict oldest clean tile (or flush oldest dirty tile) when cache is full.
        while (cache.size() >= maxCachedTiles) {
            Iterator<Map.Entry<TileKey, BufferedImage>> it = cache.entrySet().iterator();
            if (!it.hasNext()) {
                break;
            }
            Map.Entry<TileKey, BufferedImage> eldest = it.next();
            if (dirty.remove(eldest.getKey())) {
                writeTile(eldest.getKey(), eldest.getValue());
            }
            it.remove();
        }
        Path file = tilePath(key.world(), key.rx(), key.rz());
        if (Files.exists(file)) {
            try {
                BufferedImage loaded = ImageIO.read(file.toFile());
                if (loaded != null) {
                    BufferedImage argb = new BufferedImage(TILE_SIZE, TILE_SIZE, BufferedImage.TYPE_INT_ARGB);
                    argb.getGraphics().drawImage(loaded, 0, 0, null);
                    cache.put(key, argb);
                    return argb;
                }
            } catch (IOException e) {
                if (logger != null) {
                    logger.warning("Failed to read tile " + file + ": " + e.getMessage());
                }
            }
        }
        BufferedImage fresh = new BufferedImage(TILE_SIZE, TILE_SIZE, BufferedImage.TYPE_INT_ARGB);
        cache.put(key, fresh);
        return fresh;
    }

    private void writeTile(TileKey key, BufferedImage img) {
        Path target = tilePath(key.world(), key.rx(), key.rz());
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName().toString() + ".tmp");
            ImageIO.write(img, "png", tmp.toFile());
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            if (logger != null) {
                logger.warning("Failed to write tile " + target + ": " + e.getMessage());
            }
        }
    }

    private Path tilePath(String world, int rx, int rz) {
        return tilesRoot.resolve(world).resolve("r." + rx + "." + rz + ".png");
    }

    private void markRevision(String world, int rx, int rz, long rev) {
        long packed = pack(rx, rz);
        Set<Long> set = knownTileKeys.computeIfAbsent(world, k -> java.util.Collections.synchronizedSet(new HashSet<>()));
        set.add(packed);
        Map<Long, Long> revs = tileRevisions.computeIfAbsent(world, k -> new ConcurrentHashMap<>());
        revs.put(packed, rev);
    }

    private void scanExistingTiles() {
        if (!Files.isDirectory(tilesRoot)) {
            return;
        }
        try (Stream<Path> worlds = Files.list(tilesRoot)) {
            for (Path worldDir : worlds.filter(Files::isDirectory).toList()) {
                String w = worldDir.getFileName().toString();
                try (Stream<Path> files = Files.list(worldDir)) {
                    for (Path f : files.toList()) {
                        Matcher m = TILE_PATTERN.matcher(f.getFileName().toString());
                        if (m.matches()) {
                            long mtime = 1L;
                            try {
                                mtime = Files.getLastModifiedTime(f).toMillis();
                            } catch (IOException ignored) {
                            }
                            markRevision(w, Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), mtime);
                        }
                    }
                }
            }
        } catch (IOException e) {
            if (logger != null) {
                logger.warning("Failed to scan existing tiles: " + e.getMessage());
            }
        }
    }

    private static long pack(int rx, int rz) {
        return (((long) rx) << 32) | (rz & 0xFFFFFFFFL);
    }

    /** Resolves Paper 26.4.1 (`dimensions/minecraft/overworld/region`) or classic (`region`) region folder. */
    public static Path resolveRegionDir(World world) {
        Path root = world.getWorldFolder().toPath();
        Path paperOverworld = root.resolve("dimensions").resolve("minecraft").resolve("overworld").resolve("region");
        if (Files.isDirectory(paperOverworld) && world.getEnvironment() == World.Environment.NORMAL) {
            return paperOverworld;
        }
        Path paperNether = root.resolve("dimensions").resolve("minecraft").resolve("the_nether").resolve("region");
        if (Files.isDirectory(paperNether) && world.getEnvironment() == World.Environment.NETHER) {
            return paperNether;
        }
        Path paperEnd = root.resolve("dimensions").resolve("minecraft").resolve("the_end").resolve("region");
        if (Files.isDirectory(paperEnd) && world.getEnvironment() == World.Environment.THE_END) {
            return paperEnd;
        }
        Path classic = root.resolve("region");
        return Files.isDirectory(classic) ? classic : null;
    }

    /** Lists all non-empty {@code r.<rx>.<rz>.mca} files inside a region directory. */
    public static List<RegionFile> discoverRegionFiles(Path regionDir) {
        List<RegionFile> regions = new ArrayList<>();
        if (regionDir == null || !Files.isDirectory(regionDir)) {
            return regions;
        }
        try (Stream<Path> stream = Files.list(regionDir)) {
            for (Path file : stream.toList()) {
                Matcher m = MCA_PATTERN.matcher(file.getFileName().toString());
                if (!m.matches()) {
                    continue;
                }
                if (Files.size(file) < 4096) {
                    continue;
                }
                regions.add(new RegionFile(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), file));
            }
        } catch (IOException ignored) {
        }
        return regions;
    }

    /** Fast header-only scan of all existing {@code .mca} region files (no NBT decompression). */
    public static List<int[]> discoverExistingChunks(Path regionDir) {
        List<int[]> chunks = new ArrayList<>();
        if (regionDir == null || !Files.isDirectory(regionDir)) {
            return chunks;
        }
        try (Stream<Path> stream = Files.list(regionDir)) {
            for (Path file : stream.toList()) {
                Matcher m = MCA_PATTERN.matcher(file.getFileName().toString());
                if (!m.matches()) {
                    continue;
                }
                int rx = Integer.parseInt(m.group(1));
                int rz = Integer.parseInt(m.group(2));
                if (Files.size(file) < 4096) {
                    continue;
                }
                try (DataInputStream in = new DataInputStream(Files.newInputStream(file))) {
                    for (int idx = 0; idx < 1024; idx++) {
                        int entry = in.readInt();
                        if ((entry >>> 8) != 0 && (entry & 0xFF) != 0) {
                            int cx = rx * TILE_CHUNKS + (idx & 31);
                            int cz = rz * TILE_CHUNKS + (idx >>> 5);
                            chunks.add(new int[]{cx, cz});
                        }
                    }
                }
            }
        } catch (IOException ignored) {
        }
        return chunks;
    }
}


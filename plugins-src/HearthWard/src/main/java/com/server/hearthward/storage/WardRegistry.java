package com.server.hearthward.storage;

import com.server.hearthward.model.Ward;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Persists wards as gzipped binary files ({@code <dataFolder>/wards/<id>.ward}) with atomic writes,
 * backed by an in-memory chunk spatial index for fast O(1) lookup during block/entity events.
 */
public final class WardRegistry {

    private static final String MAGIC = "HWRD";
    private static final int FORMAT_VERSION = 1;

    private record ChunkKey(String world, int cx, int cz) {
    }

    private final Path wardsDir;
    private final Logger logger;
    private final Map<String, Ward> byId = new ConcurrentHashMap<>();
    private final Map<ChunkKey, List<Ward>> byChunk = new ConcurrentHashMap<>();

    public WardRegistry(Path dataFolder, Logger logger) {
        this.wardsDir = dataFolder.resolve("wards");
        this.logger = logger;
    }

    public synchronized void loadAll() {
        byId.clear();
        byChunk.clear();
        if (!Files.isDirectory(wardsDir)) {
            return;
        }
        try (Stream<Path> stream = Files.list(wardsDir)) {
            for (Path file : stream.filter(p -> p.toString().endsWith(".ward")).toList()) {
                try {
                    Ward ward = readFile(file);
                    indexWard(ward);
                } catch (IOException | RuntimeException e) {
                    if (logger != null) {
                        logger.warning("Skipping corrupt ward file " + file.getFileName() + ": " + e.getMessage());
                    }
                }
            }
        } catch (IOException e) {
            if (logger != null) {
                logger.warning("Failed to list wards directory: " + e.getMessage());
            }
        }
    }

    public synchronized void add(Ward ward) throws IOException {
        save(ward);
        indexWard(ward);
    }

    public synchronized void save(Ward ward) throws IOException {
        Files.createDirectories(wardsDir);
        Path target = wardsDir.resolve(ward.id() + ".ward");
        Path tmp = wardsDir.resolve(ward.id() + ".ward.tmp");
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(tmp)))) {
            out.writeUTF(MAGIC);
            out.writeInt(FORMAT_VERSION);
            out.writeUTF(ward.id());
            out.writeUTF(ward.name());
            out.writeLong(ward.ownerUuid().getMostSignificantBits());
            out.writeLong(ward.ownerUuid().getLeastSignificantBits());
            out.writeUTF(ward.ownerName());
            out.writeUTF(ward.worldName());
            out.writeInt(ward.minX());
            out.writeInt(ward.minY());
            out.writeInt(ward.minZ());
            out.writeInt(ward.maxX());
            out.writeInt(ward.maxY());
            out.writeInt(ward.maxZ());
            out.writeInt(ward.blockCount());
            out.writeInt(ward.roomCount());
            out.writeLong(ward.createdAt());

            Map<UUID, String> trusted = ward.trustedView();
            out.writeInt(trusted.size());
            for (Map.Entry<UUID, String> e : trusted.entrySet()) {
                out.writeLong(e.getKey().getMostSignificantBits());
                out.writeLong(e.getKey().getLeastSignificantBits());
                out.writeUTF(e.getValue());
            }

            byte[] bytes = ward.copyVoxels().toByteArray();
            out.writeInt(bytes.length);
            out.write(bytes);
        }
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException | UnsupportedOperationException e) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public synchronized Optional<Ward> remove(String id) {
        Ward existing = byId.remove(id);
        if (existing == null) {
            return Optional.empty();
        }
        unindexWard(existing);
        try {
            Files.deleteIfExists(wardsDir.resolve(id + ".ward"));
        } catch (IOException e) {
            if (logger != null) {
                logger.warning("Failed to delete ward file for " + id + ": " + e.getMessage());
            }
        }
        return Optional.of(existing);
    }

    public Ward findAt(String worldName, int x, int y, int z) {
        List<Ward> candidates = byChunk.get(new ChunkKey(worldName, x >> 4, z >> 4));
        if (candidates == null) {
            return null;
        }
        for (Ward ward : candidates) {
            if (ward.contains(x, y, z)) {
                return ward;
            }
        }
        return null;
    }

    public Optional<Ward> findOverlapping(Ward candidate) {
        Set<Ward> checked = new HashSet<>();
        int cx1 = candidate.minX() >> 4, cx2 = candidate.maxX() >> 4;
        int cz1 = candidate.minZ() >> 4, cz2 = candidate.maxZ() >> 4;
        for (int cx = cx1; cx <= cx2; cx++) {
            for (int cz = cz1; cz <= cz2; cz++) {
                List<Ward> list = byChunk.get(new ChunkKey(candidate.worldName(), cx, cz));
                if (list == null) {
                    continue;
                }
                for (Ward other : list) {
                    if (checked.add(other) && other.overlaps(candidate)) {
                        return Optional.of(other);
                    }
                }
            }
        }
        return Optional.empty();
    }

    public Collection<Ward> all() {
        return Collections.unmodifiableCollection(byId.values());
    }

    public List<Ward> byOwner(UUID ownerUuid) {
        List<Ward> result = new ArrayList<>();
        for (Ward w : byId.values()) {
            if (w.ownerUuid().equals(ownerUuid)) {
                result.add(w);
            }
        }
        return result;
    }

    public Optional<Ward> byNameForOwner(UUID ownerUuid, String name) {
        for (Ward w : byId.values()) {
            if (w.ownerUuid().equals(ownerUuid) && w.name().equalsIgnoreCase(name)) {
                return Optional.of(w);
            }
        }
        return Optional.empty();
    }

    public Optional<Ward> byName(String name) {
        for (Ward w : byId.values()) {
            if (w.name().equalsIgnoreCase(name) || w.id().equalsIgnoreCase(name)) {
                return Optional.of(w);
            }
        }
        return Optional.empty();
    }

    public String nextId(String ownerName) {
        String safe = ownerName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
        if (safe.isEmpty()) {
            safe = "ward";
        }
        for (int i = 1; i <= 10_000; i++) {
            String candidate = safe + "_" + i;
            if (!byId.containsKey(candidate)) {
                return candidate;
            }
        }
        return safe + "_" + UUID.randomUUID().toString().substring(0, 8);
    }

    private void indexWard(Ward ward) {
        Ward prev = byId.put(ward.id(), ward);
        if (prev != null) {
            unindexWard(prev);
        }
        int cx1 = ward.minX() >> 4, cx2 = ward.maxX() >> 4;
        int cz1 = ward.minZ() >> 4, cz2 = ward.maxZ() >> 4;
        for (int cx = cx1; cx <= cx2; cx++) {
            for (int cz = cz1; cz <= cz2; cz++) {
                byChunk.computeIfAbsent(new ChunkKey(ward.worldName(), cx, cz), k -> new ArrayList<>()).add(ward);
            }
        }
    }

    private void unindexWard(Ward ward) {
        int cx1 = ward.minX() >> 4, cx2 = ward.maxX() >> 4;
        int cz1 = ward.minZ() >> 4, cz2 = ward.maxZ() >> 4;
        for (int cx = cx1; cx <= cx2; cx++) {
            for (int cz = cz1; cz <= cz2; cz++) {
                ChunkKey key = new ChunkKey(ward.worldName(), cx, cz);
                List<Ward> list = byChunk.get(key);
                if (list != null) {
                    list.remove(ward);
                    if (list.isEmpty()) {
                        byChunk.remove(key);
                    }
                }
            }
        }
    }

    private static Ward readFile(Path file) throws IOException {
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(Files.newInputStream(file)))) {
            String magic = in.readUTF();
            if (!MAGIC.equals(magic)) {
                throw new IOException("Invalid magic: " + magic);
            }
            int version = in.readInt();
            if (version != FORMAT_VERSION) {
                throw new IOException("Unsupported version: " + version);
            }
            String id = in.readUTF();
            String name = in.readUTF();
            UUID ownerUuid = new UUID(in.readLong(), in.readLong());
            String ownerName = in.readUTF();
            String worldName = in.readUTF();
            int minX = in.readInt();
            int minY = in.readInt();
            int minZ = in.readInt();
            int maxX = in.readInt();
            int maxY = in.readInt();
            int maxZ = in.readInt();
            int blockCount = in.readInt();
            int roomCount = in.readInt();
            long createdAt = in.readLong();

            int trustedCount = in.readInt();
            Map<UUID, String> trusted = new HashMap<>();
            for (int i = 0; i < trustedCount; i++) {
                trusted.put(new UUID(in.readLong(), in.readLong()), in.readUTF());
            }

            int byteLen = in.readInt();
            byte[] bytes = in.readNBytes(byteLen);
            BitSet voxels = BitSet.valueOf(bytes);
            return new Ward(id, name, ownerUuid, ownerName, worldName,
                    minX, minY, minZ, maxX, maxY, maxZ,
                    voxels, blockCount, roomCount, createdAt, trusted);
        }
    }
}


package com.server.worldatlas.render;

import org.bukkit.Bukkit;
import org.bukkit.ChunkSnapshot;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Throttled chunk renderer tuned for Raspberry Pi 4:
 * snapshots chunks in tiny batches on the main thread and paints/compresses PNG tiles
 * on a single daemon background thread. Never generates new terrain ({@code generate = false}).
 */
public final class RenderManager {

    private record ChunkKey(String world, int cx, int cz) {
    }

    private final JavaPlugin plugin;
    private final TileStore tileStore;
    private final int chunksPerBatch;
    private final int batchIntervalTicks;
    private final int flushSeconds;

    private final Queue<ChunkKey> dirtyQueue = new ConcurrentLinkedQueue<>();
    private final Set<ChunkKey> dirtySet = ConcurrentHashMap.newKeySet();
    private final Set<ChunkKey> renderedThisSession = ConcurrentHashMap.newKeySet();

    private final Queue<ChunkKey> backfillQueue = new ConcurrentLinkedQueue<>();
    private final Set<ChunkKey> backfillSet = ConcurrentHashMap.newKeySet();
    private final AtomicInteger inFlightLoads = new AtomicInteger();
    private final AtomicInteger backfillTotal = new AtomicInteger();
    private final AtomicInteger backfillDone = new AtomicInteger();
    private final AtomicLong totalRendered = new AtomicLong();

    private final AtomicBoolean mcaScanning = new AtomicBoolean();
    private final AtomicBoolean mcaCancelled = new AtomicBoolean();
    private final AtomicInteger mcaRegionsTotal = new AtomicInteger();
    private final AtomicInteger mcaRegionsDone = new AtomicInteger();

    private ExecutorService worker;
    private ExecutorService mcaExecutor;
    private BukkitTask batchTask;
    private BukkitTask flushTask;

    public RenderManager(JavaPlugin plugin, TileStore tileStore,
                         int chunksPerBatch, int batchIntervalTicks, int flushSeconds) {
        this.plugin = plugin;
        this.tileStore = tileStore;
        this.chunksPerBatch = Math.max(1, chunksPerBatch);
        this.batchIntervalTicks = Math.max(2, batchIntervalTicks);
        this.flushSeconds = Math.max(2, flushSeconds);
    }

    public void start() {
        worker = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "WorldAtlas-Renderer");
            t.setDaemon(true);
            return t;
        });
        mcaExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "WorldAtlas-McaScanner");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
        batchTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickBatch, batchIntervalTicks, batchIntervalTicks);
        flushTask = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, tileStore::flushDirty,
                flushSeconds * 20L, flushSeconds * 20L);
    }

    public void shutdown() {
        mcaCancelled.set(true);
        if (batchTask != null) {
            batchTask.cancel();
            batchTask = null;
        }
        if (flushTask != null) {
            flushTask.cancel();
            flushTask = null;
        }
        if (mcaExecutor != null) {
            mcaExecutor.shutdownNow();
            try {
                mcaExecutor.awaitTermination(3, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            mcaExecutor = null;
        }
        if (worker != null) {
            worker.shutdown();
            try {
                worker.awaitTermination(5, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            worker = null;
        }
        tileStore.flushDirty();
    }

    public void enqueueDirty(String world, int cx, int cz) {
        ChunkKey key = new ChunkKey(world, cx, cz);
        if (dirtySet.add(key)) {
            dirtyQueue.add(key);
        }
    }

    public void enqueueIfNew(String world, int cx, int cz) {
        ChunkKey key = new ChunkKey(world, cx, cz);
        if (renderedThisSession.contains(key) && tileStore.hasTile(world, TileStore.tileCoord(cx), TileStore.tileCoord(cz))) {
            return;
        }
        enqueueDirty(world, cx, cz);
    }

    public int enqueueBackfill(String world, Collection<int[]> chunks) {
        int added = 0;
        for (int[] c : chunks) {
            ChunkKey key = new ChunkKey(world, c[0], c[1]);
            if (backfillSet.add(key)) {
                backfillQueue.add(key);
                added++;
            }
        }
        backfillTotal.addAndGet(added);
        return added;
    }

    public int enqueueRadius(World world, int centerCx, int centerCz, int radiusChunks) {
        Path regionDir = TileStore.resolveRegionDir(world);
        Set<Long> existing = new HashSet<>();
        for (int[] c : TileStore.discoverExistingChunks(regionDir)) {
            existing.add((((long) c[0]) << 32) | (c[1] & 0xFFFFFFFFL));
        }
        int added = 0;
        for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
            for (int dx = -radiusChunks; dx <= radiusChunks; dx++) {
                int cx = centerCx + dx;
                int cz = centerCz + dz;
                if (existing.isEmpty() || existing.contains((((long) cx) << 32) | (cz & 0xFFFFFFFFL))) {
                    added += enqueueBackfill(world.getName(), List.of(new int[]{cx, cz}));
                }
            }
        }
        return added;
    }

    /**
     * Scans existing {@code .mca} region files directly on a low-priority background thread
     * with zero main-thread tick impact. Regions closest to {@code (centerRx, centerRz)} render first.
     */
    public int startMcaScan(World world, boolean overwrite, int centerRx, int centerRz) {
        ExecutorService exec = mcaExecutor;
        if (exec == null || exec.isShutdown() || world == null) {
            return 0;
        }
        Path regionDir = TileStore.resolveRegionDir(world);
        List<TileStore.RegionFile> discovered = TileStore.discoverRegionFiles(regionDir);
        String wName = world.getName();
        List<TileStore.RegionFile> todo = new ArrayList<>();
        for (TileStore.RegionFile rf : discovered) {
            if (overwrite || !tileStore.hasTile(wName, rf.rx(), rf.rz())) {
                todo.add(rf);
            }
        }
        if (todo.isEmpty()) {
            return 0;
        }
        todo.sort(Comparator.comparingLong(rf -> {
            long dx = (long) rf.rx() - centerRx;
            long dz = (long) rf.rz() - centerRz;
            return dx * dx + dz * dz;
        }));

        mcaCancelled.set(false);
        mcaScanning.set(true);
        mcaRegionsDone.set(0);
        mcaRegionsTotal.set(todo.size());

        final int total = todo.size();
        exec.submit(() -> {
            long startMs = System.currentTimeMillis();
            int renderedRegions = 0;
            long renderedChunks = 0;
            try {
                for (TileStore.RegionFile rf : todo) {
                    if (mcaCancelled.get() || Thread.currentThread().isInterrupted()) {
                        break;
                    }
                    try {
                        McaRegionRenderer.Result res = McaRegionRenderer.renderRegion(rf.path());
                        if (res.image() != null && res.chunksRendered() > 0) {
                            tileStore.saveRenderedTile(wName, rf.rx(), rf.rz(), res.image());
                            totalRendered.addAndGet(res.chunksRendered());
                            renderedChunks += res.chunksRendered();
                            renderedRegions++;
                        }
                    } catch (Exception e) {
                        plugin.getLogger().warning("Failed to render region " + rf.path().getFileName() + ": " + e.getMessage());
                    }
                    mcaRegionsDone.incrementAndGet();
                    try {
                        Thread.sleep(15);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            } finally {
                mcaScanning.set(false);
                long elapsedSec = Math.max(1L, (System.currentTimeMillis() - startMs) / 1000L);
                plugin.getLogger().info("MCA scan finished for '" + wName + "': "
                        + renderedRegions + "/" + total + " regions, "
                        + renderedChunks + " chunks in " + elapsedSec + "s"
                        + (mcaCancelled.get() ? " (cancelled)" : ""));
            }
        });
        return total;
    }

    public int cancelBackfill() {
        mcaCancelled.set(true);
        int dropped = backfillQueue.size();
        backfillQueue.clear();
        backfillSet.clear();
        backfillTotal.set(0);
        backfillDone.set(0);
        return dropped;
    }

    public boolean mcaScanning() {
        return mcaScanning.get();
    }

    public int mcaRegionsDone() {
        return mcaRegionsDone.get();
    }

    public int mcaRegionsTotal() {
        return mcaRegionsTotal.get();
    }

    public long totalRendered() {
        return totalRendered.get();
    }

    public int dirtyQueueSize() {
        return dirtyQueue.size();
    }

    public int backfillRemaining() {
        return backfillQueue.size();
    }

    public int backfillTotal() {
        return backfillTotal.get();
    }

    public int backfillDone() {
        return backfillDone.get();
    }

    private void tickBatch() {
        // 1. Live dirty chunks already loaded
        int taken = 0;
        while (taken < chunksPerBatch) {
            ChunkKey key = dirtyQueue.poll();
            if (key == null) break;
            dirtySet.remove(key);
            World w = Bukkit.getWorld(key.world());
            if (w == null || !w.isChunkLoaded(key.cx(), key.cz())) {
                continue;
            }
            ChunkSnapshot snap = w.getChunkAt(key.cx(), key.cz()).getChunkSnapshot(true, false, false);
            int minY = w.getMinHeight();
            renderedThisSession.add(key);
            submitSnapshot(key.world(), key.cx(), key.cz(), snap, minY);
            taken++;
        }

        // 2. Backfill queue (never generates new chunks; keeps at most 2 async loads in flight)
        while (inFlightLoads.get() < 2) {
            ChunkKey key = backfillQueue.poll();
            if (key == null) break;
            World w = Bukkit.getWorld(key.world());
            if (w == null) {
                backfillSet.remove(key);
                backfillDone.incrementAndGet();
                continue;
            }
            if (w.isChunkLoaded(key.cx(), key.cz())) {
                ChunkSnapshot snap = w.getChunkAt(key.cx(), key.cz()).getChunkSnapshot(true, false, false);
                renderedThisSession.add(key);
                submitSnapshot(key.world(), key.cx(), key.cz(), snap, w.getMinHeight());
                backfillSet.remove(key);
                backfillDone.incrementAndGet();
                continue;
            }
            inFlightLoads.incrementAndGet();
            w.getChunkAtAsync(key.cx(), key.cz(), false).whenComplete((chunk, err) -> {
                if (chunk == null || err != null) {
                    inFlightLoads.decrementAndGet();
                    backfillSet.remove(key);
                    backfillDone.incrementAndGet();
                    return;
                }
                Bukkit.getScheduler().runTask(plugin, () -> {
                    try {
                        if (chunk.isLoaded()) {
                            ChunkSnapshot snap = chunk.getChunkSnapshot(true, false, false);
                            renderedThisSession.add(key);
                            submitSnapshot(key.world(), key.cx(), key.cz(), snap, w.getMinHeight());
                        }
                    } finally {
                        inFlightLoads.decrementAndGet();
                        backfillSet.remove(key);
                        backfillDone.incrementAndGet();
                    }
                });
            });
        }
    }

    private void submitSnapshot(String world, int cx, int cz, ChunkSnapshot snap, int minY) {
        ExecutorService exec = worker;
        if (exec == null || exec.isShutdown()) {
            return;
        }
        exec.submit(() -> {
            ChunkSurface surface = ChunkSurface.fromSnapshot(world, cx, cz, snap, minY);
            tileStore.paintChunk(surface);
            totalRendered.incrementAndGet();
        });
    }
}


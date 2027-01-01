package com.server.worldatlas.listener;

import com.server.worldatlas.render.RenderManager;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkLoadEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Marks loaded and edited chunks dirty so the map updates automatically as players explore and build. */
public final class MapChunkListener implements Listener {

    private final String worldName;
    private final RenderManager renderer;
    private final boolean autoRenderOnLoad;

    public MapChunkListener(String worldName, RenderManager renderer, boolean autoRenderOnLoad) {
        this.worldName = worldName;
        this.renderer = renderer;
        this.autoRenderOnLoad = autoRenderOnLoad;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        if (!autoRenderOnLoad || !event.getWorld().getName().equals(worldName)) {
            return;
        }
        renderer.enqueueIfNew(worldName, event.getChunk().getX(), event.getChunk().getZ());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        markBlock(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        markBlock(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        markBlocks(event.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        markBlocks(event.blockList());
    }

    private void markBlock(Block block) {
        if (!block.getWorld().getName().equals(worldName)) {
            return;
        }
        int cx = block.getX() >> 4;
        int cz = block.getZ() >> 4;
        renderer.enqueueDirty(worldName, cx, cz);
        // If on southern edge of chunk, northern neighbor's relief uses z-1
        if ((block.getZ() & 15) == 15) {
            renderer.enqueueDirty(worldName, cx, cz + 1);
        }
    }

    private void markBlocks(List<Block> blocks) {
        Set<Long> seen = new HashSet<>();
        for (Block b : blocks) {
            if (!b.getWorld().getName().equals(worldName)) continue;
            int cx = b.getX() >> 4;
            int cz = b.getZ() >> 4;
            long k = (((long) cx) << 32) | (cz & 0xFFFFFFFFL);
            if (seen.add(k)) {
                renderer.enqueueDirty(worldName, cx, cz);
            }
        }
    }
}


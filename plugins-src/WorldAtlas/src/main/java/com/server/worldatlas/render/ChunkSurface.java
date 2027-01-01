package com.server.worldatlas.render;

import org.bukkit.ChunkSnapshot;
import org.bukkit.Material;

/**
 * Pure 16×16 ARGB pixel buffer captured from a {@link ChunkSnapshot} so painting tiles
 * onto disk never touches the live server thread.
 */
public record ChunkSurface(String world, int cx, int cz, int[] argb) {

    public static ChunkSurface fromSnapshot(String world, int cx, int cz, ChunkSnapshot snap, int minY) {
        int[] heights = new int[256];
        int[] baseRgb = new int[256];

        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int topY = snap.getHighestBlockYAt(lx, lz);
                Material top = null;
                while (topY > minY) {
                    Material m = snap.getBlockType(lx, topY, lz);
                    if (!m.isAir() && m != Material.BARRIER && m != Material.LIGHT) {
                        top = m;
                        break;
                    }
                    topY--;
                }
                int idx = (lz << 4) | lx;
                heights[idx] = topY;
                if (top == null) {
                    baseRgb[idx] = 0x1A1E24;
                } else if (top == Material.WATER || top == Material.BUBBLE_COLUMN) {
                    int depth = 1;
                    int y = topY - 1;
                    while (y >= minY && depth < 24) {
                        Material below = snap.getBlockType(lx, y, lz);
                        if (below == Material.WATER || below == Material.BUBBLE_COLUMN
                                || below == Material.KELP || below == Material.KELP_PLANT
                                || below == Material.SEAGRASS || below == Material.TALL_SEAGRASS) {
                            depth++;
                            y--;
                        } else {
                            break;
                        }
                    }
                    baseRgb[idx] = BlockColors.shadeWater(depth);
                } else {
                    baseRgb[idx] = BlockColors.colorFor(top);
                }
            }
        }

        int[] pixels = new int[256];
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int idx = (lz << 4) | lx;
                int deltaY = lz > 0 ? Integer.compare(heights[idx], heights[((lz - 1) << 4) | lx]) : 0;
                pixels[idx] = BlockColors.toArgb(BlockColors.applyRelief(baseRgb[idx], deltaY));
            }
        }
        return new ChunkSurface(world, cx, cz, pixels);
    }
}


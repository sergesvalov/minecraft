package com.server.worldatlas;

import com.server.worldatlas.render.BlockColors;
import com.server.worldatlas.render.ChunkSurface;
import com.server.worldatlas.render.TileStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TileRendererTest {

    @TempDir
    Path tempDir;

    @Test
    void reliefShadingAndWaterDepthWork() {
        int base = BlockColors.colorForName("GRASS_BLOCK");
        int brighter = BlockColors.applyRelief(base, 1);
        int darker = BlockColors.applyRelief(base, -1);
        assertEquals(base, BlockColors.applyRelief(base, 0));
        assertTrue((brighter & 0xFF) > (base & 0xFF));
        assertTrue((darker & 0xFF) < (base & 0xFF));

        int shallow = BlockColors.shadeWater(1);
        int deep = BlockColors.shadeWater(20);
        assertTrue((shallow & 0xFF) > (deep & 0xFF));
    }

    @Test
    void negativeAndPositiveChunksMapToExactTilePixelsAndPersist() throws Exception {
        assertEquals(-2, TileStore.tileCoord(-37));
        assertEquals(27, TileStore.localChunk(-37));
        assertEquals(8, TileStore.tileCoord(283));
        assertEquals(27, TileStore.localChunk(283));

        TileStore store = new TileStore(tempDir, 4, null);
        int[] argb = new int[256];
        Arrays.fill(argb, 0xFF33AA55);
        store.paintChunk(new ChunkSurface("world", -37, 283, argb));
        assertEquals(1, store.flushDirty());

        assertTrue(store.hasTile("world", -2, 8));
        byte[] png = store.readTileBytes("world", -2, 8);
        assertNotNull(png);
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
        assertEquals(512, img.getWidth());
        assertEquals(512, img.getHeight());
        assertEquals(0xFF33AA55, img.getRGB(27 * 16 + 5, 27 * 16 + 7));
        assertEquals(0x00000000, img.getRGB(0, 0)); // untouched pixel stays transparent

        // Reload from disk in fresh TileStore instance
        TileStore reloaded = new TileStore(tempDir, 4, null);
        assertEquals(1, reloaded.listTiles("world").size());
        assertArrayEquals(new int[]{-2, 8}, reloaded.listTiles("world").get(0));
    }

    @Test
    void discoversChunksFromSyntheticMcaHeader() throws Exception {
        Path regionDir = tempDir.resolve("region");
        Files.createDirectories(regionDir);
        Path mca = regionDir.resolve("r.-2.8.mca");
        try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(mca))) {
            for (int idx = 0; idx < 1024; idx++) {
                // Only local (27, 27) -> idx = 27*32 + 27 = 891
                if (idx == 891) {
                    out.writeInt((2 << 8) | 1);
                } else {
                    out.writeInt(0);
                }
            }
        }
        List<int[]> found = TileStore.discoverExistingChunks(regionDir);
        assertEquals(1, found.size());
        assertArrayEquals(new int[]{-37, 283}, found.get(0));
    }
}


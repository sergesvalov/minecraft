package com.server.worldatlas;

import com.server.worldatlas.render.BlockColors;
import com.server.worldatlas.render.ChunkSurface;
import com.server.worldatlas.render.McaRegionRenderer;
import com.server.worldatlas.render.TileStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.zip.DeflaterOutputStream;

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

    @Test
    void mcaRegionRendererHandlesPaper26FormatAndLegacyFormat() throws Exception {
        // Chunk (0, 0): Paper 26.4.1 DataVersion 5141 palette formats
        byte[] paper26Chunk = buildSyntheticChunk(true);
        // Chunk (1, 0): Legacy Anvil {"Name": "..."} format
        byte[] legacyChunk = buildSyntheticChunk(false);

        Path mca = tempDir.resolve("r.0.0.mca");
        writeSyntheticMca(mca, new int[]{0, 1}, new byte[][]{paper26Chunk, legacyChunk});

        McaRegionRenderer.Result res = McaRegionRenderer.renderRegion(mca);
        assertNotNull(res.image());
        assertEquals(2, res.chunksRendered());

        BufferedImage img = res.image();
        int grassRgb = BlockColors.colorForName("GRASS_BLOCK");
        int sulfurRgb = BlockColors.colorForName("minecraft:sulfur");
        int waterShallow = BlockColors.shadeWater(1);
        int waterDeep = BlockColors.shadeWater(2);

        // Paper 26.4.1 chunk (0,0):
        // (0,0) top is grass at y=65 (lz=0 -> no north relief)
        assertEquals(BlockColors.toArgb(grassRgb), img.getRGB(0, 0));
        // (0,1) top is grass at y=66 (deltaY=+1 vs y=65 at (0,0) -> brighter relief)
        assertEquals(BlockColors.toArgb(BlockColors.applyRelief(grassRgb, 1)), img.getRGB(0, 1));
        // (1,0) top is sulfur (empty-key wrapper {"": "minecraft:sulfur"}) at y=65
        assertEquals(BlockColors.toArgb(sulfurRgb), img.getRGB(1, 0));
        // (2,0) top is water depth 1 (y=65 over stone y=64)
        assertEquals(BlockColors.toArgb(waterShallow), img.getRGB(2, 0));
        // (3,0) top is water depth 2 (y=65 + y=64 water over stone y=63)
        assertEquals(BlockColors.toArgb(waterDeep), img.getRGB(3, 0));

        // Legacy chunk (1,0) at pixel offset x=16:
        assertEquals(BlockColors.toArgb(grassRgb), img.getRGB(16, 0));
        assertEquals(BlockColors.toArgb(BlockColors.applyRelief(grassRgb, 1)), img.getRGB(16, 1));
        // Unpainted chunk stays transparent
        assertEquals(0x00000000, img.getRGB(48, 48));

        // Verify saveRenderedTile persists and bumps revision
        TileStore store = new TileStore(tempDir.resolve("tiles_test"), 4, null);
        store.saveRenderedTile("world", 0, 0, img);
        long rev1 = store.listTilesWithRevision("world").get(0)[2];
        store.saveRenderedTile("world", 0, 0, img);
        long rev2 = store.listTilesWithRevision("world").get(0)[2];
        assertTrue(rev2 > rev1, "Revision should increment on tile rewrite");
    }

    private static byte[] buildSyntheticChunk(boolean paper26Format) throws IOException {
        ByteArrayOutputStream nbt = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(nbt);

        // Root TAG_Compound ""
        out.writeByte(10);
        out.writeUTF("");

        // status = "minecraft:full" (or legacy "full")
        out.writeByte(8);
        out.writeUTF("status");
        out.writeUTF(paper26Format ? "minecraft:full" : "full");

        // Extra skipped tag (int array) to verify skipFully handles arrays safely
        out.writeByte(11);
        out.writeUTF("dummy_ints");
        out.writeInt(3);
        out.writeInt(10);
        out.writeInt(20);
        out.writeInt(30);

        // sections TAG_List of TAG_Compound (2 sections: Y=5 all air, Y=4 surface)
        out.writeByte(9);
        out.writeUTF("sections");
        out.writeByte(10);
        out.writeInt(2);

        // Section Y=5: single-entry air palette (tests TAG_String in Paper 26.4.1)
        out.writeByte(1);
        out.writeUTF("Y");
        out.writeByte(5);
        out.writeByte(10);
        out.writeUTF("block_states");
        out.writeByte(9);
        out.writeUTF("palette");
        if (paper26Format) {
            out.writeByte(8); // TAG_String list
            out.writeInt(1);
            out.writeUTF("minecraft:air");
        } else {
            out.writeByte(10);
            out.writeInt(1);
            out.writeByte(8);
            out.writeUTF("Name");
            out.writeUTF("minecraft:air");
            out.writeByte(0);
        }
        out.writeByte(0); // end block_states
        out.writeByte(0); // end section Y=5

        // Section Y=4 (base Y = 64):
        // palette: 0=air, 1=grass_block, 2=sulfur, 3=water, 4=stone
        int[] indices = new int[4096];
        // default 0 (air)
        // (0, y=64 -> ly=0, z=0) stone, (0, y=65 -> ly=1, z=0) grass
        indices[(0 << 8) | (0 << 4) | 0] = 4;
        indices[(1 << 8) | (0 << 4) | 0] = 1;
        // (0, ly=0..2, z=1) grass up to y=66
        indices[(0 << 8) | (1 << 4) | 0] = 4;
        indices[(1 << 8) | (1 << 4) | 0] = 1;
        indices[(2 << 8) | (1 << 4) | 0] = 1;
        // (1, ly=1, z=0) sulfur
        indices[(1 << 8) | (0 << 4) | 1] = 2;
        // (2, ly=0, z=0) stone, (2, ly=1, z=0) water -> depth 1
        indices[(0 << 8) | (0 << 4) | 2] = 4;
        indices[(1 << 8) | (0 << 4) | 2] = 3;
        // (3, ly=0..1, z=0) water -> depth 2
        indices[(0 << 8) | (0 << 4) | 3] = 3;
        indices[(1 << 8) | (0 << 4) | 3] = 3;

        // 5 entries -> bits=4, 16 per long, 256 longs
        long[] packed = new long[256];
        for (int i = 0; i < 4096; i++) {
            int li = i / 16;
            int sh = (i % 16) * 4;
            packed[li] |= ((long) indices[i]) << sh;
        }

        out.writeByte(1);
        out.writeUTF("Y");
        out.writeByte(4);
        out.writeByte(10);
        out.writeUTF("block_states");
        out.writeByte(9);
        out.writeUTF("palette");
        out.writeByte(10);
        out.writeInt(5);

        String[] names = {"minecraft:air", "minecraft:grass_block", "minecraft:sulfur", "minecraft:water", "minecraft:stone"};
        for (int i = 0; i < names.length; i++) {
            out.writeByte(8);
            if (paper26Format) {
                // Mix {"": ...} and {"id": ..., "properties": {...}}
                if (i == 3) {
                    out.writeUTF("id");
                    out.writeUTF(names[i]);
                    out.writeByte(10);
                    out.writeUTF("properties");
                    out.writeByte(8);
                    out.writeUTF("level");
                    out.writeUTF("0");
                    out.writeByte(0);
                } else {
                    out.writeUTF("");
                    out.writeUTF(names[i]);
                }
            } else {
                out.writeUTF("Name");
                out.writeUTF(names[i]);
            }
            out.writeByte(0);
        }

        out.writeByte(12); // TAG_Long_Array
        out.writeUTF("data");
        out.writeInt(packed.length);
        for (long l : packed) {
            out.writeLong(l);
        }
        out.writeByte(0); // end block_states
        out.writeByte(0); // end section Y=4

        out.writeByte(0); // end root compound
        out.flush();

        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (DeflaterOutputStream dos = new DeflaterOutputStream(compressed)) {
            dos.write(nbt.toByteArray());
        }
        return compressed.toByteArray();
    }

    private static void writeSyntheticMca(Path mca, int[] slotIndices, byte[][] zlibChunks) throws IOException {
        byte[] header = new byte[8192]; // locations + timestamps
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        int currentSector = 2;

        for (int i = 0; i < slotIndices.length; i++) {
            byte[] payload = zlibChunks[i];
            int totalBytes = 5 + payload.length;
            int sectors = (totalBytes + 4095) / 4096;
            int entry = (currentSector << 8) | (sectors & 0xFF);
            int h = slotIndices[i] * 4;
            header[h] = (byte) (entry >>> 24);
            header[h + 1] = (byte) (entry >>> 16);
            header[h + 2] = (byte) (entry >>> 8);
            header[h + 3] = (byte) entry;

            int lenField = payload.length + 1;
            body.write((lenField >>> 24) & 0xFF);
            body.write((lenField >>> 16) & 0xFF);
            body.write((lenField >>> 8) & 0xFF);
            body.write(lenField & 0xFF);
            body.write(2); // ZLIB
            body.write(payload);
            int pad = sectors * 4096 - totalBytes;
            if (pad > 0) {
                body.write(new byte[pad]);
            }
            currentSector += sectors;
        }

        ByteArrayOutputStream all = new ByteArrayOutputStream();
        all.write(header);
        all.write(body.toByteArray());
        Files.write(mca, all.toByteArray());
    }
}


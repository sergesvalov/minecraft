package com.server.worldatlas.render;

import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/**
 * Pure-Java, zero-dependency offline {@code .mca} Anvil region reader and top-down
 * 512×512 PNG renderer. Supports Paper 26.4.1 ({@code DataVersion 5141}) palette formats
 * ({@code TAG_String}, empty-key compound wrapper {@code {"": "..."}}, {@code "id"})
 * as well as legacy Anvil {@code {"Name": "..."}}.
 */
public final class McaRegionRenderer {

    private static final int TILE_SIZE = TileStore.TILE_SIZE; // 512

    public record Result(BufferedImage image, int chunksRendered) {
    }

    private static final class Section {
        final int y;
        final String[] palette;
        final long[] data;
        final boolean[] isIgnored;
        final boolean[] isWater;
        final boolean[] isSubmerged;
        final int[] rgb;
        final boolean allIgnored;
        final int bits;
        final int perLong;
        final long mask;

        Section(int y, List<String> paletteList, long[] data) {
            this.y = y;
            int size = paletteList.size();
            this.palette = paletteList.toArray(new String[0]);
            this.data = data;
            this.isIgnored = new boolean[size];
            this.isWater = new boolean[size];
            this.isSubmerged = new boolean[size];
            this.rgb = new int[size];
            for (int i = 0; i < size; i++) {
                String id = this.palette[i];
                this.isIgnored[i] = BlockColors.isIgnoredSurface(id);
                this.isWater[i] = BlockColors.isWaterBlock(id);
                this.isSubmerged[i] = BlockColors.isSubmergedWaterPlant(id);
                this.rgb[i] = BlockColors.colorForName(id);
            }
            this.allIgnored = size == 0 || (size == 1 && this.isIgnored[0]);
            if (size > 1) {
                this.bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(size - 1));
                this.perLong = 64 / this.bits;
                this.mask = (1L << this.bits) - 1L;
            } else {
                this.bits = 0;
                this.perLong = 1;
                this.mask = 0L;
            }
        }

        int paletteIndex(int lx, int ly, int lz) {
            if (palette.length <= 1 || data == null || data.length == 0) {
                return 0;
            }
            int blockIndex = (ly << 8) | (lz << 4) | lx;
            int longIdx = blockIndex / perLong;
            if (longIdx >= data.length) {
                return 0;
            }
            int bitShift = (blockIndex % perLong) * bits;
            int idx = (int) ((data[longIdx] >>> bitShift) & mask);
            return (idx >= 0 && idx < palette.length) ? idx : 0;
        }
    }

    private static final class ChunkData {
        String status;
        final List<Section> sections = new ArrayList<>();
    }

    private McaRegionRenderer() {
    }

    public static Result renderRegion(Path mcaFile) throws IOException {
        byte[] raw = Files.readAllBytes(mcaFile);
        if (raw.length < 4096) {
            return new Result(null, 0);
        }

        int[] heights = new int[TILE_SIZE * TILE_SIZE];
        Arrays.fill(heights, Integer.MIN_VALUE);
        int[] baseRgb = new int[TILE_SIZE * TILE_SIZE];
        boolean[] painted = new boolean[TILE_SIZE * TILE_SIZE];
        int chunksRendered = 0;

        for (int idx = 0; idx < 1024; idx++) {
            int hdrOff = idx * 4;
            int entry = readIntBE(raw, hdrOff);
            int offset = (entry >>> 8) * 4096;
            int sectors = entry & 0xFF;
            if (offset == 0 || sectors == 0 || offset + 5 > raw.length) {
                continue;
            }
            int length = readIntBE(raw, offset);
            int comp = raw[offset + 4] & 0xFF;
            if (length <= 1 || offset + 4 + length > raw.length) {
                continue;
            }

            ChunkData chunk;
            try {
                chunk = decodeChunk(raw, offset + 5, length - 1, comp);
            } catch (Exception ignored) {
                // Skip chunk safely if Paper is concurrently flushing it or it is corrupt.
                continue;
            }
            if (chunk == null) {
                continue;
            }
            if (chunk.status != null && !chunk.status.equals("full") && !chunk.status.equals("minecraft:full")) {
                continue;
            }
            if (chunk.sections.isEmpty()) {
                continue;
            }

            chunk.sections.sort(Comparator.comparingInt((Section s) -> s.y).reversed());
            int localX = idx & 31;
            int localZ = idx >>> 5;
            boolean anyPixel = paintChunkColumns(chunk.sections, localX, localZ, heights, baseRgb, painted);
            if (anyPixel) {
                chunksRendered++;
            }
        }

        if (chunksRendered == 0) {
            return new Result(null, 0);
        }

        BufferedImage img = new BufferedImage(TILE_SIZE, TILE_SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int py = 0; py < TILE_SIZE; py++) {
            int rowOff = py * TILE_SIZE;
            for (int px = 0; px < TILE_SIZE; px++) {
                int p = rowOff + px;
                if (!painted[p]) {
                    continue;
                }
                int deltaY = (py > 0 && painted[p - TILE_SIZE])
                        ? Integer.compare(heights[p], heights[p - TILE_SIZE])
                        : 0;
                img.setRGB(px, py, BlockColors.toArgb(BlockColors.applyRelief(baseRgb[p], deltaY)));
            }
        }
        return new Result(img, chunksRendered);
    }

    private static boolean paintChunkColumns(List<Section> sections, int localX, int localZ,
                                             int[] heights, int[] baseRgb, boolean[] painted) {
        int secCount = sections.size();
        boolean anyPixel = false;
        int chunkBaseX = localX * 16;
        int chunkBaseZ = localZ * 16;

        for (int lz = 0; lz < 16; lz++) {
            int py = chunkBaseZ + lz;
            int rowOff = py * TILE_SIZE;
            for (int lx = 0; lx < 16; lx++) {
                int foundSi = -1;
                int foundLy = -1;
                int foundPal = -1;

                for (int si = 0; si < secCount; si++) {
                    Section sec = sections.get(si);
                    if (sec.allIgnored) {
                        continue;
                    }
                    if (sec.palette.length == 1) {
                        foundSi = si;
                        foundLy = 15;
                        foundPal = 0;
                        break;
                    }
                    for (int ly = 15; ly >= 0; ly--) {
                        int palIdx = sec.paletteIndex(lx, ly, lz);
                        if (!sec.isIgnored[palIdx]) {
                            foundSi = si;
                            foundLy = ly;
                            foundPal = palIdx;
                            break;
                        }
                    }
                    if (foundSi >= 0) {
                        break;
                    }
                }

                if (foundSi < 0) {
                    continue;
                }

                Section topSec = sections.get(foundSi);
                int topY = (topSec.y << 4) + foundLy;
                int color;
                if (topSec.isWater[foundPal]) {
                    int depth = 1;
                    int si = foundSi;
                    int ly = foundLy - 1;
                    while (depth < 24 && si < secCount) {
                        if (ly < 0) {
                            si++;
                            if (si >= secCount) {
                                break;
                            }
                            Section next = sections.get(si);
                            if (next.y != sections.get(si - 1).y - 1) {
                                break;
                            }
                            ly = 15;
                        }
                        Section cur = sections.get(si);
                        int palIdx = cur.paletteIndex(lx, ly, lz);
                        if (cur.isSubmerged[palIdx]) {
                            depth++;
                            ly--;
                        } else {
                            break;
                        }
                    }
                    color = BlockColors.shadeWater(depth);
                } else {
                    color = topSec.rgb[foundPal];
                }

                int p = rowOff + chunkBaseX + lx;
                heights[p] = topY;
                baseRgb[p] = color;
                painted[p] = true;
                anyPixel = true;
            }
        }
        return anyPixel;
    }

    private static ChunkData decodeChunk(byte[] raw, int dataOff, int dataLen, int comp) throws IOException {
        ByteArrayInputStream bais = new ByteArrayInputStream(raw, dataOff, dataLen);
        InputStream stream = switch (comp) {
            case 1 -> new GZIPInputStream(bais);
            case 2 -> new InflaterInputStream(bais);
            case 3 -> bais;
            default -> null;
        };
        if (stream == null) {
            return null;
        }
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(stream, 8192))) {
            int rootType = in.readUnsignedByte();
            if (rootType != 10) {
                return null;
            }
            skipString(in); // root tag name
            return readRootCompound(in);
        }
    }

    private static ChunkData readRootCompound(DataInputStream in) throws IOException {
        ChunkData chunk = new ChunkData();
        while (true) {
            int type = in.readUnsignedByte();
            if (type == 0) {
                break;
            }
            String name = readString(in);
            if (type == 8 && (name.equals("status") || name.equals("Status"))) {
                chunk.status = readString(in);
            } else if (type == 9 && name.equals("sections")) {
                readSectionsList(in, chunk.sections);
            } else {
                skipTag(in, type);
            }
        }
        return chunk;
    }

    private static void readSectionsList(DataInputStream in, List<Section> out) throws IOException {
        int elemType = in.readUnsignedByte();
        int len = in.readInt();
        if (len <= 0) {
            return;
        }
        if (elemType != 10) {
            for (int i = 0; i < len; i++) {
                skipTag(in, elemType);
            }
            return;
        }
        for (int i = 0; i < len; i++) {
            Section s = readSectionCompound(in);
            if (s != null) {
                out.add(s);
            }
        }
    }

    private static Section readSectionCompound(DataInputStream in) throws IOException {
        Integer secY = null;
        List<String> palette = null;
        long[] data = null;

        while (true) {
            int type = in.readUnsignedByte();
            if (type == 0) {
                break;
            }
            String name = readString(in);
            if (name.equals("Y")) {
                if (type == 1) {
                    secY = (int) in.readByte();
                } else if (type == 3) {
                    secY = in.readInt();
                } else {
                    skipTag(in, type);
                }
            } else if (name.equals("block_states") && type == 10) {
                BlockStates bs = readBlockStates(in);
                palette = bs.palette;
                data = bs.data;
            } else {
                skipTag(in, type);
            }
        }

        if (secY == null || palette == null || palette.isEmpty()) {
            return null;
        }
        return new Section(secY, palette, data);
    }

    private record BlockStates(List<String> palette, long[] data) {
    }

    private static BlockStates readBlockStates(DataInputStream in) throws IOException {
        List<String> palette = null;
        long[] data = null;

        while (true) {
            int type = in.readUnsignedByte();
            if (type == 0) {
                break;
            }
            String name = readString(in);
            if (name.equals("palette") && type == 9) {
                palette = readPalette(in);
            } else if (name.equals("data") && type == 12) {
                int len = in.readInt();
                data = new long[len];
                for (int i = 0; i < len; i++) {
                    data[i] = in.readLong();
                }
            } else {
                skipTag(in, type);
            }
        }
        return new BlockStates(palette, data);
    }

    /**
     * Reads palette entries in all supported Anvil formats:
     * 1. TAG_List of TAG_String: ["minecraft:air"]
     * 2. TAG_List of TAG_Compound with empty-key wrapper: {"": "minecraft:bedrock"}
     * 3. TAG_List of TAG_Compound with "id" (Paper 26.4.1) or "Name" (legacy Anvil)
     */
    private static List<String> readPalette(DataInputStream in) throws IOException {
        int elemType = in.readUnsignedByte();
        int len = in.readInt();
        List<String> palette = new ArrayList<>(Math.max(0, len));
        if (len <= 0) {
            return palette;
        }
        if (elemType == 8) {
            for (int i = 0; i < len; i++) {
                palette.add(readString(in));
            }
            return palette;
        }
        if (elemType == 10) {
            for (int i = 0; i < len; i++) {
                String blockId = "";
                while (true) {
                    int t = in.readUnsignedByte();
                    if (t == 0) {
                        break;
                    }
                    String key = readString(in);
                    if (t == 8 && (key.isEmpty() || key.equals("id") || key.equals("Name"))) {
                        String val = readString(in);
                        if (blockId.isEmpty() || key.equals("id") || key.equals("Name")) {
                            blockId = val;
                        }
                    } else {
                        skipTag(in, t);
                    }
                }
                palette.add(blockId);
            }
            return palette;
        }
        for (int i = 0; i < len; i++) {
            skipTag(in, elemType);
        }
        return palette;
    }

    private static String readString(DataInputStream in) throws IOException {
        int len = in.readUnsignedShort();
        byte[] bytes = in.readNBytes(len);
        if (bytes.length < len) {
            throw new EOFException("Truncated NBT string");
        }
        return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
    }

    private static void skipString(DataInputStream in) throws IOException {
        int len = in.readUnsignedShort();
        skipFully(in, len);
    }

    private static void skipTag(DataInputStream in, int type) throws IOException {
        switch (type) {
            case 1 -> skipFully(in, 1);
            case 2 -> skipFully(in, 2);
            case 3, 5 -> skipFully(in, 4);
            case 4, 6 -> skipFully(in, 8);
            case 7 -> {
                int len = in.readInt();
                skipFully(in, len);
            }
            case 8 -> skipString(in);
            case 9 -> {
                int elemType = in.readUnsignedByte();
                int len = in.readInt();
                if (len > 0) {
                    for (int i = 0; i < len; i++) {
                        skipTag(in, elemType);
                    }
                }
            }
            case 10 -> {
                while (true) {
                    int t = in.readUnsignedByte();
                    if (t == 0) {
                        break;
                    }
                    skipString(in);
                    skipTag(in, t);
                }
            }
            case 11 -> {
                int len = in.readInt();
                skipFully(in, (long) len * 4L);
            }
            case 12 -> {
                int len = in.readInt();
                skipFully(in, (long) len * 8L);
            }
            default -> throw new IOException("Unknown NBT tag type: " + type);
        }
    }

    /** Loops until exact byte count is skipped (InflaterInputStream.skip can return short). */
    private static void skipFully(DataInputStream in, long count) throws IOException {
        long remaining = count;
        byte[] discard = null;
        while (remaining > 0) {
            long skipped = in.skip(remaining);
            if (skipped > 0) {
                remaining -= skipped;
                continue;
            }
            if (discard == null) {
                discard = new byte[Math.min(4096, (int) Math.min(remaining, 4096))];
            }
            int read = in.read(discard, 0, (int) Math.min(discard.length, remaining));
            if (read < 0) {
                throw new EOFException("Unexpected EOF while skipping " + count + " bytes");
            }
            remaining -= read;
        }
    }

    private static int readIntBE(byte[] b, int off) {
        return ((b[off] & 0xFF) << 24)
                | ((b[off + 1] & 0xFF) << 16)
                | ((b[off + 2] & 0xFF) << 8)
                | (b[off + 3] & 0xFF);
    }
}


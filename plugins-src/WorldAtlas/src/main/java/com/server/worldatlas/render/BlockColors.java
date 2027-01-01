package com.server.worldatlas.render;

import org.bukkit.Material;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Pure RGB palette and relief shading for top-down 2D map rendering.
 * Keyed by material name so it stays testable offline without Bukkit's registry.
 */
public final class BlockColors {

    private static final int DEFAULT_GRAY = 0x7A7E85;
    private static final Map<String, Integer> EXACT = new HashMap<>();

    static {
        // Grass, foliage, moss
        put(0x6FA14B, "GRASS_BLOCK", "SHORT_GRASS", "TALL_GRASS", "FERN", "LARGE_FERN", "SUGAR_CANE");
        put(0x5E8C3B, "MOSS_BLOCK", "MOSS_CARPET", "AZALEA_LEAVES", "FLOWERING_AZALEA_LEAVES");
        put(0x4E7C2F, "OAK_LEAVES", "JUNGLE_LEAVES", "ACACIA_LEAVES", "MANGROVE_LEAVES");
        put(0x36593B, "SPRUCE_LEAVES", "DARK_OAK_LEAVES", "PALE_OAK_LEAVES");
        put(0x7DA34F, "BIRCH_LEAVES");
        put(0xE89BB3, "CHERRY_LEAVES", "PINK_PETALS");
        put(0x7B6C4E, "DIRT", "COARSE_DIRT", "ROOTED_DIRT", "DIRT_PATH", "FARMLAND");
        put(0x6B5841, "PODZOL", "MUD", "MUDDY_MANGROVE_ROOTS");
        put(0x7B657F, "MYCELIUM");

        // Water & ice
        put(0x2F66B5, "WATER", "BUBBLE_COLUMN", "SEAGRASS", "TALL_SEAGRASS", "KELP", "KELP_PLANT");
        put(0x9FD2F7, "ICE", "FROSTED_ICE", "PACKED_ICE");
        put(0x75B0EE, "BLUE_ICE");
        put(0xEFF5FA, "SNOW", "SNOW_BLOCK", "POWDER_SNOW");

        // Sand & limestone / sandstone
        put(0xDEC98C, "SAND", "SANDSTONE", "CUT_SANDSTONE", "SMOOTH_SANDSTONE", "CHISELED_SANDSTONE",
                "SANDSTONE_STAIRS", "SMOOTH_SANDSTONE_STAIRS", "SANDSTONE_SLAB", "SMOOTH_SANDSTONE_SLAB", "SANDSTONE_WALL");
        put(0xB9672A, "RED_SAND", "RED_SANDSTONE", "SMOOTH_RED_SANDSTONE", "CUT_RED_SANDSTONE",
                "RED_SANDSTONE_STAIRS", "RED_SANDSTONE_SLAB", "RED_SANDSTONE_WALL");
        put(0x9E7D5A, "MUD_BRICKS", "MUD_BRICK_STAIRS", "MUD_BRICK_SLAB", "MUD_BRICK_WALL", "PACKED_MUD");

        // Stone & minerals
        put(0x7F8387, "STONE", "STONE_STAIRS", "STONE_SLAB", "SMOOTH_STONE", "SMOOTH_STONE_SLAB",
                "COBBLESTONE", "COBBLESTONE_STAIRS", "COBBLESTONE_SLAB", "COBBLESTONE_WALL",
                "STONE_BRICKS", "CRACKED_STONE_BRICKS", "CHISELED_STONE_BRICKS", "STONE_BRICK_STAIRS",
                "STONE_BRICK_SLAB", "STONE_BRICK_WALL", "ANDESITE", "POLISHED_ANDESITE", "GRAVEL", "CLAY");
        put(0xC9BD4F, "SULFUR");
        put(0x9E4343, "CINNABAR");
        put(0x6C6E66, "TUFF");
        put(0x846C5B, "DRIPSTONE_BLOCK");
        put(0x6D9C35, "BAMBOO");
        put(0x6D756A, "PALE_MOSS_BLOCK");
        put(0x637A5A, "MOSSY_COBBLESTONE", "MOSSY_STONE_BRICKS", "MOSSY_COBBLESTONE_WALL");
        put(0x52555B, "DEEPSLATE", "COBBLED_DEEPSLATE", "POLISHED_DEEPSLATE", "DEEPSLATE_BRICKS",
                "DEEPSLATE_TILES", "DEEPSLATE_TILE_STAIRS", "DEEPSLATE_TILE_SLAB", "BASALT", "POLISHED_BASALT");
        put(0x2B2531, "BLACKSTONE", "POLISHED_BLACKSTONE", "OBSIDIAN", "CRYING_OBSIDIAN", "COAL_BLOCK");
        put(0x9D6D58, "GRANITE", "POLISHED_GRANITE");
        put(0xBFC0BF, "DIORITE", "POLISHED_DIORITE");
        put(0xDFDDD6, "CALCITE", "QUARTZ_BLOCK", "SMOOTH_QUARTZ", "CHISELED_QUARTZ_BLOCK",
                "QUARTZ_PILLAR", "QUARTZ_STAIRS", "QUARTZ_SLAB", "SMOOTH_QUARTZ_SLAB", "BONE_BLOCK");
        put(0x9A5342, "BRICKS", "BRICK_STAIRS", "BRICK_SLAB", "BRICK_WALL");
        put(0x4E2B2A, "NETHER_BRICKS", "NETHER_BRICK_STAIRS", "NETHER_BRICK_SLAB", "NETHERRACK");
        put(0xDBDA9E, "END_STONE", "END_STONE_BRICKS");

        // Copper, gold, prismarine
        put(0xC06D4F, "COPPER_BLOCK", "CUT_COPPER", "WAXED_COPPER_BLOCK", "WAXED_CUT_COPPER");
        put(0x54A285, "OXIDIZED_COPPER", "OXIDIZED_CUT_COPPER", "OXIDIZED_CUT_COPPER_STAIRS",
                "OXIDIZED_CUT_COPPER_SLAB", "WEATHERED_COPPER", "WAXED_OXIDIZED_COPPER");
        put(0xE8C038, "GOLD_BLOCK", "RAW_GOLD_BLOCK", "BELL");
        put(0xD6D8D9, "IRON_BLOCK", "IRON_BARS");
        put(0x3755B8, "LAPIS_BLOCK");
        put(0x5DA095, "PRISMARINE", "PRISMARINE_BRICKS", "DARK_PRISMARINE", "SEA_LANTERN");
        put(0xE26A1B, "LAVA", "MAGMA_BLOCK", "CAMPFIRE", "FIRE");

        // Wood & planks
        put(0xA4814E, "OAK_PLANKS", "OAK_STAIRS", "OAK_SLAB", "OAK_FENCE", "OAK_DOOR", "CRAFTING_TABLE", "BOOKSHELF", "CHEST", "BARREL");
        put(0x6D4F2D, "SPRUCE_PLANKS", "SPRUCE_STAIRS", "SPRUCE_SLAB", "SPRUCE_FENCE", "SPRUCE_LOG", "OAK_LOG");
        put(0xC9B57D, "BIRCH_PLANKS", "BIRCH_STAIRS", "BIRCH_SLAB", "BIRCH_LOG");
        put(0xA55A32, "ACACIA_PLANKS", "ACACIA_STAIRS", "ACACIA_SLAB", "ACACIA_LOG");
        put(0x9C6F4C, "JUNGLE_PLANKS", "JUNGLE_STAIRS", "JUNGLE_SLAB", "JUNGLE_LOG");
        put(0x412918, "DARK_OAK_PLANKS", "DARK_OAK_STAIRS", "DARK_OAK_SLAB", "DARK_OAK_LOG", "DARK_OAK_DOOR", "DARK_OAK_FENCE");
        put(0xE4B2AD, "CHERRY_PLANKS", "CHERRY_STAIRS", "CHERRY_SLAB");
        put(0x975C43, "TERRACOTTA");

        // Terracotta / wool / carpet palette
        put(0xD1B2A1, "WHITE_TERRACOTTA");
        put(0xA15325, "ORANGE_TERRACOTTA");
        put(0x95586C, "MAGENTA_TERRACOTTA");
        put(0x716C89, "LIGHT_BLUE_TERRACOTTA");
        put(0xBA8523, "YELLOW_TERRACOTTA");
        put(0x677534, "LIME_TERRACOTTA");
        put(0xA14E4E, "PINK_TERRACOTTA");
        put(0x392A23, "GRAY_TERRACOTTA");
        put(0x876A61, "LIGHT_GRAY_TERRACOTTA");
        put(0x565B5B, "CYAN_TERRACOTTA");
        put(0x764656, "PURPLE_TERRACOTTA");
        put(0x4A3B5B, "BLUE_TERRACOTTA");
        put(0x4D3323, "BROWN_TERRACOTTA");
        put(0x4C532A, "GREEN_TERRACOTTA");
        put(0x8F3D2E, "RED_TERRACOTTA");
        put(0x251610, "BLACK_TERRACOTTA");

        put(0xE9ECEC, "WHITE_WOOL", "WHITE_CARPET", "WHITE_CONCRETE");
        put(0xF07613, "ORANGE_WOOL", "ORANGE_CARPET", "ORANGE_CONCRETE");
        put(0x3AAFD9, "LIGHT_BLUE_WOOL", "LIGHT_BLUE_CARPET", "LIGHT_BLUE_CONCRETE");
        put(0xF8C627, "YELLOW_WOOL", "YELLOW_CARPET", "YELLOW_CONCRETE");
        put(0x3C44AA, "BLUE_WOOL", "BLUE_CARPET", "BLUE_CONCRETE");
        put(0xA12722, "RED_WOOL", "RED_CARPET", "RED_CONCRETE");
        put(0x546D1B, "GREEN_WOOL", "GREEN_CARPET", "GREEN_CONCRETE");
        put(0x1D1D21, "BLACK_WOOL", "BLACK_CARPET", "BLACK_CONCRETE");

        // Crops / flowers / glass
        put(0xD2AF47, "WHEAT", "HAY_BLOCK", "SUNFLOWER", "DANDELION");
        put(0xC9382E, "POPPY", "RED_TULIP", "SWEET_BERRY_BUSH");
        put(0x9FB8C4, "GLASS", "GLASS_PANE", "LIGHT_BLUE_STAINED_GLASS");
    }

    private BlockColors() {
    }

    private static void put(int rgb, String... names) {
        for (String n : names) {
            EXACT.put(n, rgb);
        }
    }

    public static int colorFor(Material material) {
        if (material == null) {
            return DEFAULT_GRAY;
        }
        return colorForName(material.name());
    }

    private static String normalizeBlockName(String name) {
        if (name == null) {
            return "";
        }
        int colon = name.indexOf(':');
        String trimmed = colon >= 0 ? name.substring(colon + 1) : name;
        return trimmed.toUpperCase(Locale.ROOT);
    }

    public static boolean isIgnoredSurface(String blockId) {
        String upper = normalizeBlockName(blockId);
        return upper.isEmpty()
                || upper.equals("AIR")
                || upper.equals("CAVE_AIR")
                || upper.equals("VOID_AIR")
                || upper.equals("BARRIER")
                || upper.equals("LIGHT")
                || upper.equals("STRUCTURE_VOID");
    }

    public static boolean isWaterBlock(String blockId) {
        String upper = normalizeBlockName(blockId);
        return upper.equals("WATER") || upper.equals("BUBBLE_COLUMN");
    }

    public static boolean isSubmergedWaterPlant(String blockId) {
        String upper = normalizeBlockName(blockId);
        return upper.equals("WATER")
                || upper.equals("BUBBLE_COLUMN")
                || upper.equals("KELP")
                || upper.equals("KELP_PLANT")
                || upper.equals("SEAGRASS")
                || upper.equals("TALL_SEAGRASS");
    }

    public static int colorForName(String name) {
        String upper = normalizeBlockName(name);
        if (upper.isEmpty()) {
            return DEFAULT_GRAY;
        }
        Integer exact = EXACT.get(upper);
        if (exact != null) {
            return exact;
        }
        if (upper.contains("WATER")) return 0x2F66B5;
        if (upper.contains("LEAVES")) return 0x4E7C2F;
        if (upper.contains("SANDSTONE")) return 0xDEC98C;
        if (upper.contains("DEEPSLATE")) return 0x52555B;
        if (upper.contains("COPPER")) return upper.contains("OXIDIZED") ? 0x54A285 : 0xC06D4F;
        if (upper.contains("TERRACOTTA")) return 0x975C43;
        if (upper.contains("QUARTZ")) return 0xDFDDD6;
        if (upper.contains("SPRUCE")) return 0x6D4F2D;
        if (upper.contains("BIRCH")) return 0xC9B57D;
        if (upper.contains("DARK_OAK")) return 0x412918;
        if (upper.contains("ACACIA")) return 0xA55A32;
        if (upper.contains("CHERRY")) return 0xE4B2AD;
        if (upper.contains("OAK") || upper.contains("PLANKS") || upper.contains("WOOD") || upper.contains("LOG")) return 0xA4814E;
        if (upper.contains("GRASS") || upper.contains("MOSS")) return 0x6FA14B;
        if (upper.contains("SNOW")) return 0xEFF5FA;
        if (upper.contains("ICE")) return 0x9FD2F7;
        if (upper.contains("BRICK")) return 0x9A5342;
        if (upper.contains("PRISMARINE")) return 0x5DA095;
        if (upper.contains("GLASS")) return 0x9FB8C4;
        return DEFAULT_GRAY;
    }

    /** Darkens water smoothly with depth (1..24+ blocks). */
    public static int shadeWater(int depth) {
        int clamped = Math.max(1, Math.min(24, depth));
        double factor = 1.0 - (clamped - 1) * 0.022;
        return scale(0x3D7FE0, factor);
    }

    /** Applies simple northern slope lighting: brighter facing north-up, darker on north-facing drop. */
    public static int applyRelief(int rgb, int deltaY) {
        if (deltaY > 0) {
            return scale(rgb, 1.12);
        }
        if (deltaY < 0) {
            return scale(rgb, 0.88);
        }
        return rgb;
    }

    public static int toArgb(int rgb) {
        return 0xFF000000 | (rgb & 0xFFFFFF);
    }

    private static int scale(int rgb, double factor) {
        int r = clamp((int) Math.round(((rgb >> 16) & 0xFF) * factor));
        int g = clamp((int) Math.round(((rgb >> 8) & 0xFF) * factor));
        int b = clamp((int) Math.round((rgb & 0xFF) * factor));
        return (r << 16) | (g << 8) | b;
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }
}


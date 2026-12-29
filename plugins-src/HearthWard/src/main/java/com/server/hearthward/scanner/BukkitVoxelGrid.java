package com.server.hearthward.scanner;

import com.server.hearthward.model.VoxelGrid;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;

import java.util.EnumSet;
import java.util.Set;

/**
 * Bukkit-backed {@link VoxelGrid}. Furniture, chests, workstations, lights, and decorations are treated
 * as {@link CellKind#INTERIOR} so BFS flows around and through them and includes them inside the ward.
 */
public final class BukkitVoxelGrid implements VoxelGrid {

    private static final Set<Material> INTERIOR_FURNISHINGS = EnumSet.of(
            Material.LANTERN, Material.SOUL_LANTERN,
            Material.TORCH, Material.WALL_TORCH, Material.SOUL_TORCH, Material.SOUL_WALL_TORCH,
            Material.REDSTONE_TORCH, Material.REDSTONE_WALL_TORCH,
            Material.LADDER, Material.SCAFFOLDING, Material.LEVER,
            Material.CAKE, Material.BELL, Material.BREWING_STAND, Material.DECORATED_POT, Material.LECTERN,
            Material.CHEST, Material.TRAPPED_CHEST, Material.BARREL, Material.ENDER_CHEST,
            Material.CRAFTING_TABLE, Material.FURNACE, Material.BLAST_FURNACE, Material.SMOKER,
            Material.ANVIL, Material.CHIPPED_ANVIL, Material.DAMAGED_ANVIL,
            Material.ENCHANTING_TABLE, Material.GRINDSTONE, Material.LOOM, Material.CARTOGRAPHY_TABLE,
            Material.SMITHING_TABLE, Material.STONECUTTER,
            Material.CAULDRON, Material.WATER_CAULDRON, Material.LAVA_CAULDRON, Material.POWDER_SNOW_CAULDRON,
            Material.JUKEBOX, Material.BEACON,
            Material.HOPPER, Material.DISPENSER, Material.DROPPER,
            Material.COMPOSTER, Material.CONDUIT, Material.DRAGON_EGG, Material.END_ROD
    );

    private static final Set<Material> NATURAL_TERRAIN = EnumSet.of(
            Material.GRASS_BLOCK, Material.DIRT, Material.COARSE_DIRT, Material.ROOTED_DIRT,
            Material.PODZOL, Material.MYCELIUM, Material.SAND, Material.RED_SAND, Material.GRAVEL,
            Material.STONE, Material.DEEPSLATE, Material.BEDROCK, Material.GRANITE, Material.DIORITE,
            Material.ANDESITE, Material.TUFF, Material.WATER, Material.LAVA, Material.SNOW,
            Material.SNOW_BLOCK, Material.ICE, Material.PACKED_ICE, Material.BLUE_ICE,
            Material.NETHERRACK, Material.END_STONE
    );

    private final World world;

    public BukkitVoxelGrid(World world) {
        this.world = world;
    }

    @Override
    public CellKind kindAt(int x, int y, int z) {
        Material m = world.getBlockAt(x, y, z).getType();
        if (m.isAir()) {
            return CellKind.INTERIOR;
        }
        if (Tag.DOORS.isTagged(m) || Tag.TRAPDOORS.isTagged(m) || Tag.FENCE_GATES.isTagged(m)) {
            return CellKind.PORTAL;
        }
        if (isInteriorFurnishing(m)) {
            return CellKind.INTERIOR;
        }
        if (m.isSolid() || isExtraBoundary(m)) {
            return CellKind.BOUNDARY;
        }
        return CellKind.INTERIOR;
    }

    @Override
    public boolean isNaturalTerrain(int x, int y, int z) {
        Material m = world.getBlockAt(x, y, z).getType();
        return NATURAL_TERRAIN.contains(m) || Tag.LEAVES.isTagged(m);
    }

    @Override
    public int minY() {
        return world.getMinHeight();
    }

    @Override
    public int maxY() {
        return world.getMaxHeight() - 1;
    }

    private static boolean isInteriorFurnishing(Material m) {
        if (INTERIOR_FURNISHINGS.contains(m)) {
            return true;
        }
        if (Tag.BEDS.isTagged(m) || Tag.WOOL_CARPETS.isTagged(m) || Tag.SIGNS.isTagged(m)
                || Tag.BANNERS.isTagged(m) || Tag.BUTTONS.isTagged(m) || Tag.PRESSURE_PLATES.isTagged(m)
                || Tag.CANDLES.isTagged(m) || Tag.FLOWER_POTS.isTagged(m) || Tag.CAMPFIRES.isTagged(m)
                || Tag.SHULKER_BOXES.isTagged(m)) {
            return true;
        }
        String name = m.name();
        return name.equals("IRON_CHAIN") || name.equals("CHAIN") || name.equals("CHISELED_BOOKSHELF")
                || name.equals("SHELF") || name.endsWith("_SHELF") || name.equals("CRAFTER");
    }

    private static boolean isExtraBoundary(Material m) {
        String name = m.name();
        return name.endsWith("_GLASS") || name.equals("GLASS") || name.endsWith("_GLASS_PANE")
                || name.equals("GLASS_PANE") || name.equals("IRON_BARS")
                || Tag.STAIRS.isTagged(m) || Tag.SLABS.isTagged(m)
                || Tag.WALLS.isTagged(m) || Tag.FENCES.isTagged(m);
    }
}


package com.server.greatbuildings.faith;

import com.server.greatbuildings.buildings.BuildingCatalog;
import com.server.greatbuildings.engine.BlockDecorator;
import com.server.greatbuildings.model.Building;
import com.server.greatbuildings.model.Plan;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Remembers which blocks of the sacred buildings were broken and puts exactly those back at the repair hour, so
 * anything the superadmin rebuilt by hand stays. Only blocks that belong to the building's plan count. Kept in
 * {@code damage.yml}, so a restart loses nothing.
 */
final class Guardian {

    private static final List<BlockFace> SIDES = List.of(BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH,
            BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST);

    /** Damage of one building: broken blocks by "x y z" with their former state. */
    static final class Damage {
        final Map<String, String> blocks = new LinkedHashMap<>();
        /** Neighbours that may have fallen off together with a broken block; put back only if gone. */
        final Map<String, String> neighbours = new LinkedHashMap<>();
        final Set<String> byPlayers = new HashSet<>();
        long repairAt;
    }

    private final JavaPlugin plugin;
    private final BuildingCatalog catalog;
    private final File file;
    private final Map<String, Damage> damages = new HashMap<>();
    private final Map<Cult, Plan> plans = new HashMap<>();
    private final Set<String> repairing = new HashSet<>();
    private boolean dirty;

    Guardian(JavaPlugin plugin, BuildingCatalog catalog) {
        this.plugin = plugin;
        this.catalog = catalog;
        this.file = new File(plugin.getDataFolder(), "damage.yml");
        load();
    }

    /** Draws the plans off the main thread; until they are ready nothing counts as damage. */
    void start() {
        for (Cult cult : Cult.ALL) {
            Building building = catalog.byId(cult.id());
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                Plan plan = new Plan(building.bounds());
                building.draw(plan, (x, z) -> 0);
                if (plugin.isEnabled()) {
                    Bukkit.getScheduler().runTask(plugin, () -> plans.put(cult, plan));
                }
            });
        }
    }

    static long nextRepair(ZonedDateTime now, int hour) {
        ZonedDateTime at = now.with(LocalTime.of(Math.floorMod(hour, 24), 0));
        return (at.isAfter(now) ? at : at.plusDays(1)).toInstant().toEpochMilli();
    }

    /** Whether the block is still what the plan has there (the material; its state may differ). */
    static boolean belongs(Plan plan, Cult.Site site, int x, int y, int z, Material material) {
        Cult.Spot s = site.plan(x, y, z);
        String state = plan == null || s.y() < 0 ? null : plan.get(s.x(), s.y(), s.z());
        if (state == null || state.equals(Plan.AIR)) {
            return false;
        }
        int end = state.indexOf('[');
        return (end < 0 ? state : state.substring(0, end)).equals("minecraft:" + material.name().toLowerCase(java.util.Locale.ROOT));
    }

    /**
     * Notes a block about to be broken.
     *
     * @return how many blocks players have broken since the last repair if this one counts, otherwise 0
     */
    int broken(World world, Cult.Site site, Block block, boolean byPlayer) {
        if (!belongs(plans.get(site.cult()), site, block.getX(), block.getY(), block.getZ(), block.getType())) {
            return 0;
        }
        String id = Treasury.id(world, site);
        Damage damage = damages.computeIfAbsent(id, k -> new Damage());
        if (damage.blocks.isEmpty()) {
            damage.repairAt = nextRepair(ZonedDateTime.now(), plugin.getConfig().getInt("faith.repair-hour", 5));
        }
        String key = key(block);
        damage.neighbours.remove(key);
        damage.blocks.putIfAbsent(key, block.getBlockData().getAsString());
        for (BlockFace side : SIDES) {
            Block near = block.getRelative(side);
            if (!damage.blocks.containsKey(key(near)) && !near.getType().isOccluding()
                    && belongs(plans.get(site.cult()), site, near.getX(), near.getY(), near.getZ(), near.getType())) {
                damage.neighbours.putIfAbsent(key(near), near.getBlockData().getAsString());
            }
        }
        dirty = true;
        return byPlayer && damage.byPlayers.add(key) ? damage.byPlayers.size() : 0;
    }

    static int limit(JavaPlugin plugin) {
        return Math.max(0, plugin.getConfig().getInt("faith.treasure.max-broken-blocks", 5));
    }

    boolean defiled(World world, Cult.Site site) {
        Damage damage = damages.get(Treasury.id(world, site));
        return damage != null && damage.byPlayers.size() > limit(plugin);
    }

    boolean repairDue(World world, Cult.Site site, long now) {
        String id = Treasury.id(world, site);
        Damage damage = damages.get(id);
        return damage != null && now >= damage.repairAt && !repairing.contains(id);
    }

    void repairNow(World world, Cult.Site site) {
        Damage damage = damages.get(Treasury.id(world, site));
        if (damage != null) {
            damage.repairAt = 0;
        }
    }

    /** Loads the damaged chunks and puts the blocks back; {@code done} runs on the main thread after success. */
    void repair(World world, Cult.Site site, Runnable done) {
        String id = Treasury.id(world, site);
        Damage damage = damages.get(id);
        repairing.add(id);
        Set<Long> chunks = new HashSet<>();
        damage.blocks.keySet().forEach(k -> chunks.add(chunk(k)));
        damage.neighbours.keySet().forEach(k -> chunks.add(chunk(k)));
        site.cult().gold().forEach(s -> chunks.add(pack(site.x(s) >> 4, site.z(s) >> 4)));
        Cult.Spot chest = site.cult().chest();
        chunks.add(pack(site.x(chest) >> 4, site.z(chest) >> 4));
        withChunks(plugin, world, chunks, () -> {
            repairing.remove(id);
            // The place may have been built over since: then the old blocks must not come back.
            boolean stands = site.cult().gold().stream().allMatch(s -> {
                String was = damage.blocks.get(site.x(s) + " " + site.y(s) + " " + site.z(s));
                return "minecraft:gold_block".equals(was)
                        || world.getType(site.x(s), site.y(s), site.z(s)) == Material.GOLD_BLOCK;
            });
            damages.remove(id);
            dirty = true;
            if (!stands) {
                plugin.getLogger().warning("Repair of " + id + " skipped: the building is no longer there");
                return;
            }
            Set<String> restored = new HashSet<>();
            damage.blocks.forEach((k, state) -> restore(world, k, state, false, restored));
            damage.neighbours.forEach((k, state) -> restore(world, k, state, true, restored));
            Plan plan = plans.get(site.cult());
            if (plan != null) {
                BlockDecorator.restoreTexts(plan, world, catalog.byId(site.cult().id()),
                        s -> new int[]{site.x(s), site.y(s), site.z(s)},
                        p -> restored.contains(p[0] + " " + p[1] + " " + p[2]));
            }
            plugin.getLogger().info("Repaired " + id + ": " + restored.size() + " blocks");
            saveIfDirty();
            done.run();
        });
    }

    private void restore(World world, String key, String state, boolean onlyIfGone, Set<String> restored) {
        int[] p = position(key);
        Block block = world.getBlockAt(p[0], p[1], p[2]);
        boolean gone = block.isEmpty() || block.isLiquid();
        // Never erase something that may hold players' things.
        if (!gone && (onlyIfGone || block.getState() instanceof TileState)) {
            return;
        }
        try {
            BlockData data = Bukkit.createBlockData(state);
            block.setBlockData(data, false);
            restored.add(key);
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Cannot restore " + state + " at " + key);
        }
    }

    /** Gold that was broken and waits for repair still tells the building after a restart. */
    boolean wasGold(Cult cult, World world, int x, int y, int z) {
        String prefix = Treasury.prefix(cult, world);
        return damages.entrySet().stream().anyMatch(e -> e.getKey().startsWith(prefix)
                && "minecraft:gold_block".equals(e.getValue().blocks.get(x + " " + y + " " + z)));
    }

    void forget(World world, Cult.Site site) {
        if (damages.remove(Treasury.id(world, site)) != null) {
            dirty = true;
        }
    }

    /** Runs {@code action} on the main thread with the chunks loaded and held. */
    static void withChunks(JavaPlugin plugin, World world, Set<Long> chunks, Runnable action) {
        CompletableFuture<?>[] loads = chunks.stream()
                .map(c -> world.getChunkAtAsync((int) (c >> 32), c.intValue(), true)
                        .thenAccept(chunk -> chunk.addPluginChunkTicket(plugin)))
                .toArray(CompletableFuture[]::new);
        CompletableFuture.allOf(loads).whenComplete((ok, error) -> {
            if (!plugin.isEnabled()) {
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    if (error == null) {
                        action.run();
                    } else {
                        plugin.getLogger().warning("Chunks not loaded: " + error);
                    }
                } finally {
                    chunks.forEach(c -> world.removePluginChunkTicket((int) (c >> 32), c.intValue(), plugin));
                }
            });
        });
    }

    static long pack(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xffffffffL);
    }

    private static long chunk(String key) {
        int[] p = position(key);
        return pack(p[0] >> 4, p[2] >> 4);
    }

    private static String key(Block b) {
        return b.getX() + " " + b.getY() + " " + b.getZ();
    }

    private static int[] position(String key) {
        String[] p = key.split(" ");
        return new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])};
    }

    // ------------------------------------------------------------------ file

    private void load() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (String id : yaml.getKeys(false)) {
            ConfigurationSection s = yaml.getConfigurationSection(id);
            if (s == null) {
                continue;
            }
            Damage d = new Damage();
            d.repairAt = s.getLong("repair-at");
            d.byPlayers.addAll(s.getStringList("by-players"));
            read(s.getStringList("blocks"), d.blocks);
            read(s.getStringList("neighbours"), d.neighbours);
            damages.put(id, d);
        }
    }

    private static void read(List<String> lines, Map<String, String> into) {
        for (String line : lines) {
            int eq = line.indexOf('=');
            into.put(line.substring(0, eq), line.substring(eq + 1));
        }
    }

    void saveIfDirty() {
        if (!dirty) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        damages.forEach((id, d) -> {
            yaml.set(id + ".repair-at", d.repairAt);
            yaml.set(id + ".by-players", List.copyOf(d.byPlayers));
            yaml.set(id + ".blocks", d.blocks.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).toList());
            yaml.set(id + ".neighbours", d.neighbours.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).toList());
        });
        try {
            yaml.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to write damage.yml: " + e.getMessage());
        }
    }
}

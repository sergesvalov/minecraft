package com.server.greatbuildings.faith;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Treasure chests of the sacred buildings, the only blocks {@link FaithManager} puts into the world. A chest is
 * placed only into an empty spot. It gets treasure at once, later only sometimes and only while it is empty, so
 * players' things in it are never touched. Times of the next treasure are kept in {@code treasures.yml}.
 */
final class Treasury {

    private final JavaPlugin plugin;
    private final NamespacedKey key;
    private final File file;
    private final YamlConfiguration next;
    private final Set<String> reported = new HashSet<>();

    Treasury(JavaPlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "treasure");
        this.file = new File(plugin.getDataFolder(), "treasures.yml");
        this.next = YamlConfiguration.loadConfiguration(file);
    }

    static String prefix(Cult cult, World world) {
        return cult.id() + "_" + world.getName().replace('.', '_') + "_";
    }

    static String id(World world, Cult.Site site) {
        Cult.Spot s = site.cult().chest();
        return prefix(site.cult(), world) + site.x(s) + "_" + site.y(s) + "_" + site.z(s);
    }

    /** Called every few seconds while the chest's chunk is active. */
    void tend(World world, Cult.Site site) {
        tend(world, site, false);
    }

    /** @param sure give the lost treasure back now, next to whatever players keep in the chest */
    void tend(World world, Cult.Site site, boolean sure) {
        String id = id(world, site);
        long now = System.currentTimeMillis();
        boolean first = sure || !next.contains("next." + id);
        if (!first && now < next.getLong("next." + id)) {
            return;
        }
        Cult.Spot s = site.cult().chest();
        Block block = world.getBlockAt(site.x(s), site.y(s), site.z(s));
        if (block.isEmpty() && block.getRelative(0, -1, 0).isSolid()) {
            if (block.getRelative(0, 1, 0).isSolid()) {
                return;
            }
            place(block, site);
        }
        if (!(block.getState() instanceof Chest chest) || !isOurs(chest)) {
            if (reported.add(id)) {
                plugin.getLogger().info("Treasure of " + id + " skipped: the spot is taken by " + block.getType());
            }
            return;
        }
        Inventory inventory = chest.getBlockInventory();
        boolean give = (sure || inventory.isEmpty()) && inventory.getViewers().isEmpty()
                && (first || ThreadLocalRandom.current().nextDouble() < plugin.getConfig().getDouble("faith.treasure.chance", 0.5));
        // Time first: if it cannot be saved, no endless treasure after every restart.
        next.set("next." + id, now + Math.max(1, plugin.getConfig().getLong("faith.treasure.check-interval-hours", 12)) * 3_600_000L);
        if (!give) {
            save();
            return;
        }
        List<ItemStack> treasure = Goods.treasure(site.cult(), ThreadLocalRandom.current());
        next.set("given." + id, treasure);
        if (!save()) {
            return;
        }
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < inventory.getSize(); i++) {
            if (inventory.getItem(i) == null) {
                slots.add(i);
            }
        }
        Collections.shuffle(slots);
        int i = 0;
        for (ItemStack item : treasure) {
            if (i == slots.size()) {
                break;
            }
            inventory.setItem(slots.get(i++), item.clone());
        }
        plugin.getLogger().info("Treasure appeared in " + id);
    }

    private void place(Block block, Cult.Site site) {
        block.setBlockData(Material.CHEST.createBlockData(data -> {
            org.bukkit.block.data.type.Chest chest = (org.bukkit.block.data.type.Chest) data;
            chest.setFacing(site.face(site.cult().chestFace()));
            chest.setType(org.bukkit.block.data.type.Chest.Type.SINGLE);
        }), false);
        if (block.getState() instanceof Chest chest) {
            chest.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
            chest.customName(Component.text(site.cult() == Cult.APOLLO ? "Дары Лучнику" : "Сокровище Храма", NamedTextColor.DARK_PURPLE));
            chest.update();
        }
    }

    /** The gods are angry: takes back what is left of the treasure. Things players put in stay. */
    void vanish(World world, Cult.Site site) {
        String id = id(world, site);
        List<?> given = next.getList("given." + id, List.of());
        Cult.Spot s = site.cult().chest();
        if (world.getBlockAt(site.x(s), site.y(s), site.z(s)).getState() instanceof Chest chest && isOurs(chest)) {
            for (Object o : given) {
                if (o instanceof ItemStack item) {
                    chest.getBlockInventory().removeItem(item.clone());
                }
            }
        }
        next.set("given." + id, null);
        save();
        plugin.getLogger().info("Treasure of " + id + " vanished");
    }

    private boolean isOurs(Chest chest) {
        return chest.getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    /** The building was undone: takes the chest away, leaving whatever is in it on the ground. */
    void remove(World world, Cult.Site site) {
        Cult.Spot s = site.cult().chest();
        Block block = world.getBlockAt(site.x(s), site.y(s), site.z(s));
        if (block.getState() instanceof Chest chest && isOurs(chest)) {
            Location center = block.getLocation().add(0.5, 0.5, 0.5);
            for (ItemStack item : chest.getBlockInventory().getContents()) {
                if (item != null) {
                    world.dropItemNaturally(center, item);
                }
            }
            chest.getBlockInventory().clear();
            block.setType(Material.AIR);
        }
        next.set("next." + id(world, site), null);
        next.set("given." + id(world, site), null);
        save();
    }

    private boolean save() {
        try {
            next.save(file);
            return true;
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to write treasures.yml: " + e.getMessage());
            return false;
        }
    }
}

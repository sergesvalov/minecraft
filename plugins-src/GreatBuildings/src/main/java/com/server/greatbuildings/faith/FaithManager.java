package com.server.greatbuildings.faith;

import com.server.greatbuildings.storage.BuildingRegistry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Brings the temple to life: a priest and merchants in its courts, and preachers who wander the world and show
 * players the way. None of them is ever saved with the world ({@code persistent = false}): they appear while the
 * temple's chunks are loaded and leave with them, and no blocks are changed.
 */
public final class FaithManager implements Listener {

    private static final String TEMPLE_ID = "temple";
    private static final long CHECK_TICKS = 100L;
    private static final long PREACHER_TICKS = 10L;
    private static final long BLESSING_COOLDOWN_MS = 120_000L;

    private final JavaPlugin plugin;
    private final BuildingRegistry registry;
    private final NamespacedKey key;
    private final Map<BuildingRegistry.Entry, Congregation> congregations = new HashMap<>();
    private final Map<UUID, Preacher> preachers = new HashMap<>();
    private final Map<UUID, Long> blessings = new HashMap<>();
    private final List<BukkitTask> tasks = new ArrayList<>();

    public FaithManager(JavaPlugin plugin, BuildingRegistry registry) {
        this.plugin = plugin;
        this.registry = registry;
        this.key = new NamespacedKey(plugin, "faith_npc");
    }

    public void start() {
        if (!plugin.getConfig().getBoolean("faith.enabled", true)) {
            return;
        }
        var scheduler = Bukkit.getScheduler();
        tasks.add(scheduler.runTaskTimer(plugin, this::checkTemples, CHECK_TICKS, CHECK_TICKS));
        tasks.add(scheduler.runTaskTimer(plugin, this::walkPriests, 1L, 1L));
        tasks.add(scheduler.runTaskTimer(plugin, this::tickPreachers, PREACHER_TICKS, PREACHER_TICKS));
        long minutes = Math.max(1, plugin.getConfig().getLong("faith.preachers.check-interval-minutes", 10));
        tasks.add(scheduler.runTaskTimer(plugin, this::tryRandomPreacher, minutes * 1200L, minutes * 1200L));
    }

    public void stop() {
        tasks.forEach(BukkitTask::cancel);
        tasks.clear();
        congregations.values().forEach(Congregation::leave);
        congregations.clear();
        preachers.values().forEach(p -> p.body().remove());
        preachers.clear();
    }

    // ------------------------------------------------------------------ temple

    private void checkTemples() {
        Set<BuildingRegistry.Entry> standing = new HashSet<>();
        for (BuildingRegistry.Entry entry : registry.all()) {
            if (entry.id().equals(TEMPLE_ID)) {
                standing.add(entry);
            }
        }
        congregations.entrySet().removeIf(e -> {
            if (standing.contains(e.getKey())) {
                return false;
            }
            e.getValue().leave();
            return true;
        });
        for (BuildingRegistry.Entry entry : standing) {
            World world = Bukkit.getWorld(entry.world());
            if (world == null) {
                continue;
            }
            Congregation congregation = congregations.get(entry);
            if (congregation == null) {
                TempleSite site = TempleSite.detect(entry.x(), entry.y(), entry.z(), (x, y, z) ->
                        world.isChunkLoaded(x >> 4, z >> 4) && world.getType(x, y, z) == Material.GOLD_BLOCK);
                if (site == null) {
                    continue;
                }
                congregation = new Congregation(this, world, site);
                congregations.put(entry, congregation);
                plugin.getLogger().info("Temple at " + entry.serialize() + " recognised, rotation " + site.rotation());
            }
            congregation.gather();
        }
    }

    private void walkPriests() {
        congregations.values().forEach(Congregation::tick);
    }

    // ------------------------------------------------------------------ preachers

    private void tickPreachers() {
        preachers.values().removeIf(p -> !p.tick());
    }

    private void tryRandomPreacher() {
        var cfg = plugin.getConfig();
        var random = ThreadLocalRandom.current();
        if (preachers.size() >= cfg.getInt("faith.preachers.max-active", 2)
                || random.nextDouble() >= cfg.getDouble("faith.preachers.chance", 0.5)) {
            return;
        }
        List<Player> candidates = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            Location temple = nearestTemple(player.getLocation());
            if (player.getGameMode() != GameMode.SPECTATOR && temple != null
                    && horizontalDistance(player.getLocation(), temple) > 150) {
                candidates.add(player);
            }
        }
        if (candidates.isEmpty()) {
            return;
        }
        Location center = candidates.get(random.nextInt(candidates.size())).getLocation();
        for (int i = 0; i < 15; i++) {
            double angle = random.nextDouble(Math.PI * 2);
            double distance = random.nextDouble(12, 28);
            Location spot = surface(center.getWorld(), center.getX() + Math.cos(angle) * distance,
                    center.getZ() + Math.sin(angle) * distance);
            if (spot != null && Math.abs(spot.getY() - center.getY()) < 16) {
                spawnPreacher(spot);
                return;
            }
        }
    }

    /** Sends a preacher to the surface at x, z. Returns false if there is no temple in the world or no room. */
    public boolean summonPreacher(World world, double x, double z) {
        Location spot = surface(world, x, z);
        if (spot == null || nearestTemple(spot) == null) {
            return false;
        }
        spawnPreacher(spot);
        return true;
    }

    private void spawnPreacher(Location spot) {
        WanderingTrader body = spot.getWorld().spawn(spot, WanderingTrader.class, t -> {
            prepare(t, "faith.preachers.name", "Проповедник", NamedTextColor.AQUA);
            t.setCanDrinkMilk(false);
            t.setCanDrinkPotion(false);
            t.setDespawnDelay(0);
            t.setRecipes(List.of());
            t.getEquipment().setItemInMainHand(new ItemStack(Material.BOOK));
        });
        var goals = Bukkit.getMobGoals();
        for (var goal : List.copyOf(goals.getAllGoals(body))) {
            if (!goal.getKey().getNamespacedKey().getKey().equals("float")) {
                goals.removeGoal(body, goal);
            }
        }
        preachers.put(body.getUniqueId(), new Preacher(this, body));
    }

    // ------------------------------------------------------------------ shared by the characters

    /** Common traits; run inside the spawn callback so the mob is never saved even for a tick. */
    void prepare(AbstractVillager mob, String namePath, String fallback, NamedTextColor color) {
        mob.setPersistent(false);
        mob.setInvulnerable(true);
        mob.setCanPickupItems(false);
        // No default argument here: it would hide the jar's config.yml when the server's copy is older.
        String name = plugin.getConfig().getString(namePath);
        mob.customName(Component.text(name != null ? name : fallback, color));
        mob.setCustomNameVisible(true);
        mob.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        mob.getEquipment().setItemInMainHandDropChance(0f);
    }

    JavaPlugin plugin() {
        return plugin;
    }

    /** Anchor of the nearest temple in the same world, or null. */
    Location nearestTemple(Location from) {
        Location best = null;
        for (BuildingRegistry.Entry e : registry.all()) {
            if (!e.id().equals(TEMPLE_ID) || !e.world().equals(from.getWorld().getName())) {
                continue;
            }
            Location candidate = new Location(from.getWorld(), e.x() + 0.5, e.y(), e.z() + 0.5);
            if (best == null || horizontalDistance(from, candidate) < horizontalDistance(from, best)) {
                best = candidate;
            }
        }
        return best;
    }

    static double horizontalDistance(Location a, Location b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    /** Dry ground under the open sky, or null. Never loads chunks. */
    static Location surface(World world, double x, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        if (!world.isChunkLoaded(bx >> 4, bz >> 4)) {
            return null;
        }
        Block ground = world.getHighestBlockAt(bx, bz, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        Block feet = ground.getRelative(0, 1, 0);
        if (!ground.getType().isSolid() || Tag.LEAVES.isTagged(ground.getType()) || ground.getType() == Material.MAGMA_BLOCK
                || !feet.isPassable() || feet.isLiquid() || !feet.getRelative(0, 1, 0).isPassable()) {
            return null;
        }
        return feet.getLocation().add(0.5, 0, 0.5);
    }

    /** Says a random line from the config list to players within {@code radius}. */
    void speak(Entity who, String linesPath, double radius) {
        List<String> lines = plugin.getConfig().getStringList(linesPath);
        if (!lines.isEmpty()) {
            String line = lines.get(ThreadLocalRandom.current().nextInt(lines.size()));
            for (Player player : who.getLocation().getNearbyPlayers(radius)) {
                tell(player, who, line);
            }
        }
    }

    void tell(Player player, Entity who, String line) {
        Component name = who.customName() != null ? who.customName() : Component.text("?");
        player.sendMessage(Component.text("<").append(name).append(Component.text("> "))
                .append(Component.text(line, NamedTextColor.WHITE)));
    }

    // ------------------------------------------------------------------ events

    private boolean isOurs(Entity entity) {
        return entity != null && entity.getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        Entity entity = event.getRightClicked();
        if (!isOurs(entity)) {
            return;
        }
        Player player = event.getPlayer();
        Preacher preacher = preachers.get(entity.getUniqueId());
        boolean priest = entity instanceof Villager v && v.getRecipeCount() == 0;
        if (preacher == null && !priest) {
            // Merchants open their trades as usual; only renaming and leading them away is off.
            Material held = player.getInventory().getItem(event.getHand()).getType();
            if (held == Material.NAME_TAG || held == Material.LEAD) {
                event.setCancelled(true);
            }
            return;
        }
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (preacher != null) {
            preacher.guide(player);
        } else {
            bless(player, entity);
        }
    }

    private void bless(Player player, Entity priest) {
        long now = System.currentTimeMillis();
        Long last = blessings.get(player.getUniqueId());
        if (last != null && now - last < BLESSING_COOLDOWN_MS) {
            tell(player, priest, "Свет уже с тобой. Ступай и строй.");
            return;
        }
        blessings.put(player.getUniqueId(), now);
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 200, 0));
        player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 2400, 0));
        speak(priest, "faith.priest.blessings", 8);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (isOurs(event.getTarget())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) {
        if (isOurs(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        blessings.remove(event.getPlayer().getUniqueId());
    }
}

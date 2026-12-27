package com.server.greatbuildings.faith;

import com.server.greatbuildings.buildings.BuildingCatalog;
import com.server.greatbuildings.storage.BuildingRegistry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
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
 * Brings the sacred buildings ({@link Cult}) to life: priests and merchants there, preachers who wander the world
 * and show players the way, and treasure chests ({@link Treasury}). None of the people is ever saved with the world
 * ({@code persistent = false}): they appear while the building's chunks are loaded and leave with them.
 */
public final class FaithManager implements Listener {

    private static final long CHECK_TICKS = 100L;
    private static final long PREACHER_TICKS = 10L;
    private static final long BLESSING_COOLDOWN_MS = 120_000L;

    private final JavaPlugin plugin;
    private final BuildingRegistry registry;
    private final NamespacedKey key;
    private final Treasury treasury;
    private final Guardian guardian;
    private final Set<BuildingRegistry.Entry> looked = new HashSet<>();
    private final Map<BuildingRegistry.Entry, Congregation> congregations = new HashMap<>();
    private final Map<UUID, Preacher> preachers = new HashMap<>();
    private final Map<UUID, Long> blessings = new HashMap<>();
    private final List<BukkitTask> tasks = new ArrayList<>();

    public FaithManager(JavaPlugin plugin, BuildingRegistry registry, BuildingCatalog catalog) {
        this.plugin = plugin;
        this.registry = registry;
        this.key = new NamespacedKey(plugin, "faith_npc");
        this.treasury = new Treasury(plugin);
        this.guardian = new Guardian(plugin, catalog);
    }

    public void start() {
        if (!plugin.getConfig().getBoolean("faith.enabled", true)) {
            return;
        }
        guardian.start();
        var scheduler = Bukkit.getScheduler();
        tasks.add(scheduler.runTaskTimer(plugin, this::checkTemples, CHECK_TICKS, CHECK_TICKS));
        tasks.add(scheduler.runTaskTimer(plugin, this::walkPriests, 1L, 1L));
        tasks.add(scheduler.runTaskTimer(plugin, this::tickPreachers, PREACHER_TICKS, PREACHER_TICKS));
        long minutes = Math.max(1, plugin.getConfig().getLong("faith.preachers.check-interval-minutes", 20));
        tasks.add(scheduler.runTaskTimer(plugin, this::tryRandomPreacher, minutes * 1200L, minutes * 1200L));
    }

    public void stop() {
        tasks.forEach(BukkitTask::cancel);
        tasks.clear();
        guardian.saveIfDirty();
        congregations.values().forEach(Congregation::leave);
        congregations.clear();
        preachers.values().forEach(p -> p.body().remove());
        preachers.clear();
    }

    // ------------------------------------------------------------------ temple

    private void checkTemples() {
        Set<BuildingRegistry.Entry> standing = new HashSet<>();
        for (BuildingRegistry.Entry entry : registry.all()) {
            if (Cult.inhabited(entry.id()) != null) {
                standing.add(entry);
            }
        }
        guardian.saveIfDirty();
        looked.retainAll(standing);
        congregations.entrySet().removeIf(e -> {
            if (standing.contains(e.getKey())) {
                return false;
            }
            e.getValue().leave();
            if (e.getValue().site().cult().sacred()) {
                treasury.remove(e.getValue().world(), e.getValue().site());
                guardian.forget(e.getValue().world(), e.getValue().site());
            }
            return true;
        });
        for (BuildingRegistry.Entry entry : standing) {
            World world = Bukkit.getWorld(entry.world());
            if (world == null) {
                continue;
            }
            Congregation congregation = congregations.get(entry);
            if (congregation == null) {
                // The gate may be far from the players who come from behind, so its chunks are loaded once.
                if (looked.add(entry)) {
                    Set<Long> chunks = new HashSet<>();
                    for (StructureRotation rotation : StructureRotation.values()) {
                        Cult cult = Cult.inhabited(entry.id());
                        Cult.Site site = new Cult.Site(cult, entry.x(), entry.y() - 1, entry.z(), rotation);
                        cult.gold().forEach(s -> chunks.add(Guardian.pack(site.x(s) >> 4, site.z(s) >> 4)));
                    }
                    Guardian.withChunks(plugin, world, chunks, () -> recognise(entry, world));
                }
                continue;
            }
            Cult.Site site = congregation.site();
            if (!site.cult().sacred()) {
                congregation.gather(treasury, false);
                continue;
            }
            if (guardian.repairDue(world, site, System.currentTimeMillis())) {
                boolean lost = guardian.defiled(world, site);
                guardian.repair(world, site, () -> {
                    treasury.tend(world, site, lost);
                    congregation.leave(); // the people come anew within seconds
                });
            }
            congregation.gather(treasury, guardian.defiled(world, site));
        }
    }

    private void recognise(BuildingRegistry.Entry entry, World world) {
        Cult cult = Cult.inhabited(entry.id());
        Cult.Site site = cult.detect(entry.x(), entry.y(), entry.z(),
                (x, y, z) -> world.getType(x, y, z) == cult.marker()
                        || cult.sacred() && guardian.wasGold(cult, world, x, y, z));
        if (site == null) {
            plugin.getLogger().info("Nothing to bring to life at " + entry.serialize());
            return;
        }
        congregations.put(entry, new Congregation(this, world, site));
        plugin.getLogger().info("Brought to life: " + entry.serialize() + ", rotation " + site.rotation());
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
        Cult cult = Cult.ALL.get(random.nextInt(Cult.ALL.size()));
        if (preachers.size() >= cfg.getInt("faith.preachers.max-active", 1)
                || random.nextDouble() >= cfg.getDouble("faith.preachers.chance", 0.5)) {
            return;
        }
        List<Player> candidates = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            Location temple = nearestTemple(cult, player.getLocation());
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
                spawnPreacher(cult, spot);
                return;
            }
        }
    }

    /** Sends a preacher to the surface at x, z. Returns false if his faith has no building in the world or there is no room. */
    public boolean summonPreacher(Cult cult, World world, double x, double z) {
        Location spot = surface(world, x, z);
        if (spot == null || nearestTemple(cult, spot) == null) {
            return false;
        }
        spawnPreacher(cult, spot);
        return true;
    }

    private void spawnPreacher(Cult cult, Location spot) {
        WanderingTrader body = spot.getWorld().spawn(spot, WanderingTrader.class, t -> {
            prepare(t, cult.path("preachers.name"), cult == Cult.APOLLO ? NamedTextColor.YELLOW : NamedTextColor.AQUA);
            t.setCanDrinkMilk(false);
            t.setCanDrinkPotion(false);
            t.setDespawnDelay(0);
            t.setRecipes(List.of());
            t.getEquipment().setItemInMainHand(new ItemStack(cult.preacherHolds()));
        });
        var goals = Bukkit.getMobGoals();
        for (var goal : List.copyOf(goals.getAllGoals(body))) {
            if (!goal.getKey().getNamespacedKey().getKey().equals("float")) {
                goals.removeGoal(body, goal);
            }
        }
        preachers.put(body.getUniqueId(), new Preacher(this, cult, body));
    }

    // ------------------------------------------------------------------ shared by the characters

    /** Common traits; run inside the spawn callback so the mob is never saved even for a tick. */
    void prepare(LivingEntity mob, String namePath, NamedTextColor color) {
        mob.setPersistent(false);
        mob.setInvulnerable(true);
        mob.setCanPickupItems(false);
        // No default argument here: it would hide the jar's config.yml when the server's copy is older.
        String name = plugin.getConfig().getString(namePath);
        mob.customName(Component.text(name != null ? name : "?", color));
        mob.setCustomNameVisible(true);
        mob.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        if (mob instanceof Mob) {
            mob.getEquipment().setItemInMainHandDropChance(0f);
        }
    }

    JavaPlugin plugin() {
        return plugin;
    }

    /** Anchor of the nearest building of the faith in the same world, or null. */
    Location nearestTemple(Cult cult, Location from) {
        Location best = null;
        for (BuildingRegistry.Entry e : registry.all()) {
            if (!e.id().equals(cult.id()) || !e.world().equals(from.getWorld().getName())) {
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

    String line(String path) {
        String line = plugin.getConfig().getString(path);
        return line != null ? line : "";
    }

    void tell(Player player, Entity who, String line) {
        Component name = who.customName() != null ? who.customName() : Component.text("?");
        player.sendMessage(Component.text("<").append(name).append(Component.text("> "))
                .append(Component.text(line, NamedTextColor.WHITE)));
    }

    // ------------------------------------------------------------------ damage

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        broken(event.getBlock(), event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        Player player = event.getEntity() instanceof TNTPrimed tnt && tnt.getSource() instanceof Player p ? p : null;
        List.copyOf(event.blockList()).forEach(b -> broken(b, player));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        List.copyOf(event.blockList()).forEach(b -> broken(b, null));
    }

    /** @param player who did it, or null for creepers and the like: repaired, but no one is blamed */
    private void broken(Block block, Player player) {
        if (player != null && player.hasPermission("greatbuildings.build")) {
            return; // the superadmin rebuilds as they like
        }
        for (Congregation c : congregations.values()) {
            if (!c.site().cult().sacred() || !c.world().equals(block.getWorld())) {
                continue;
            }
            int count = guardian.broken(c.world(), c.site(), block, player != null);
            if (count > 0) {
                warn(player, c, count);
            }
        }
    }

    private void warn(Player player, Congregation c, int count) {
        int limit = Guardian.limit(plugin);
        Cult cult = c.site().cult();
        if (count <= limit) {
            tell(player, c.priest(), cult, line(cult.path("priest.warning")).replace("%broken%", String.valueOf(count))
                    .replace("%limit%", String.valueOf(limit)));
        } else if (count == limit + 1) {
            treasury.vanish(c.world(), c.site());
            String text = line(cult.path("priest.treasure-gone"))
                    .replace("%hour%", plugin.getConfig().getInt("faith.repair-hour", 5) + ":00");
            Set<Player> hear = new HashSet<>(block(c).getNearbyPlayers(160));
            hear.add(player);
            hear.forEach(p -> tell(p, c.priest(), cult, text));
        }
    }

    private static Location block(Congregation c) {
        Cult.Spot s = c.site().cult().altar();
        return new Location(c.world(), c.site().x(s), c.site().y(s), c.site().z(s));
    }

    /** The priest's words reach the culprit even when he is out of sight. */
    private void tell(Player player, Entity priest, Cult cult, String text) {
        if (priest != null) {
            tell(player, priest, text);
        } else {
            player.sendMessage(Component.text("<" + line(cult.path("priest.name")) + "> " + text));
        }
    }

    /** Repairs everything now instead of waiting for the repair hour. */
    public void repairAll() {
        congregations.values().stream().filter(c -> c.site().cult().sacred()).forEach(c -> guardian.repairNow(c.world(), c.site()));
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
        Congregation home = congregations.values().stream().filter(c -> c.isPriest(entity)).findFirst().orElse(null);
        if (preacher == null && home == null) {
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
            bless(player, entity, home.site().cult());
        }
    }

    private void bless(Player player, Entity priest, Cult cult) {
        long now = System.currentTimeMillis();
        Long last = blessings.get(player.getUniqueId());
        if (last != null && now - last < BLESSING_COOLDOWN_MS) {
            tell(player, priest, line(cult.path("priest.already-blessed")));
            return;
        }
        blessings.put(player.getUniqueId(), now);
        for (String id : cult.blessing()) {
            PotionEffectType type = Registry.MOB_EFFECT.get(NamespacedKey.minecraft(id));
            if (type == null) {
                continue;
            }
            player.addPotionEffect(new PotionEffect(type, type.equals(PotionEffectType.REGENERATION) ? 200 : 2400, 0));
        }
        speak(priest, cult.path("priest.blessings"), 8);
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

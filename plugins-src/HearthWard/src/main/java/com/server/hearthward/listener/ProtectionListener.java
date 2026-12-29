package com.server.hearthward.listener;

import com.server.hearthward.model.Ward;
import com.server.hearthward.storage.WardRegistry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Allay;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LeashHitch;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.entity.minecart.HopperMinecart;
import org.bukkit.entity.minecart.StorageMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketEntityEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerTakeLecternBookEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.inventory.InventoryHolder;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Enforces ward protection while keeping doors, buttons, levers, seats, and lecterns open for visitors to look around.
 */
public final class ProtectionListener implements Listener {

    private static final long DENY_COOLDOWN_MS = 1_500L;

    private static final Set<Material> PROTECTED_INTERACT = EnumSet.of(
            Material.JUKEBOX, Material.BEACON, Material.DECORATED_POT, Material.CAKE,
            Material.BEEHIVE, Material.BEE_NEST, Material.RESPAWN_ANCHOR, Material.DRAGON_EGG,
            Material.REPEATER, Material.COMPARATOR, Material.NOTE_BLOCK, Material.DAYLIGHT_DETECTOR,
            Material.COMPOSTER, Material.WATER_CAULDRON, Material.LAVA_CAULDRON, Material.POWDER_SNOW_CAULDRON,
            Material.CAULDRON
    );

    private final WardRegistry registry;
    private final String superadminName;
    private final Map<UUID, Long> lastDenyNotice = new ConcurrentHashMap<>();

    public ProtectionListener(WardRegistry registry, String superadminName) {
        this.registry = registry;
        this.superadminName = superadminName;
    }

    private boolean allowed(Player player, Ward ward) {
        return ward == null || ward.canAccess(
                player.getUniqueId(), player.getName(),
                player.hasPermission("hearthward.bypass"), superadminName);
    }

    private Ward wardAt(Block block) {
        return registry.findAt(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
    }

    private Ward wardAt(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return null;
        }
        return registry.findAt(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
    }

    private void deny(Player player, Ward ward, Location at) {
        long now = System.currentTimeMillis();
        Long prev = lastDenyNotice.get(player.getUniqueId());
        if (prev != null && now - prev < DENY_COOLDOWN_MS) {
            return;
        }
        lastDenyNotice.put(player.getUniqueId(), now);
        player.sendActionBar(Component.text(
                "Оберег «" + ward.name() + "» (" + ward.ownerName() + "): ломать и брать вещи запрещено",
                NamedTextColor.LIGHT_PURPLE));
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 0.8f);
        if (at != null && at.getWorld() != null) {
            at.getWorld().spawnParticle(Particle.ENCHANT, at.clone().add(0.5, 0.6, 0.5), 8, 0.3, 0.3, 0.3, 0.05);
        }
    }

    private static Player resolvePlayer(Entity damager) {
        if (damager instanceof Player p) {
            return p;
        }
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            return p;
        }
        return null;
    }

    // ------------------------------------------------------------------ blocks

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Ward ward = wardAt(event.getBlock());
        if (ward != null && !allowed(event.getPlayer(), ward)) {
            event.setCancelled(true);
            deny(event.getPlayer(), ward, event.getBlock().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Ward ward = wardAt(event.getBlock());
        if (ward != null && !allowed(event.getPlayer(), ward)) {
            event.setCancelled(true);
            deny(event.getPlayer(), ward, event.getBlock().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMultiPlace(BlockMultiPlaceEvent event) {
        for (BlockState state : event.getReplacedBlockStates()) {
            Ward ward = wardAt(state.getBlock());
            if (ward != null && !allowed(event.getPlayer(), ward)) {
                event.setCancelled(true);
                deny(event.getPlayer(), ward, state.getLocation());
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        Block target = event.getBlockClicked().getRelative(event.getBlockFace());
        Ward ward = wardAt(target);
        if (ward == null) {
            ward = wardAt(event.getBlockClicked());
        }
        if (ward != null && !allowed(event.getPlayer(), ward)) {
            event.setCancelled(true);
            deny(event.getPlayer(), ward, target.getLocation());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        Ward ward = wardAt(event.getBlockClicked());
        if (ward != null && !allowed(event.getPlayer(), ward)) {
            event.setCancelled(true);
            deny(event.getPlayer(), ward, event.getBlockClicked().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEntity(PlayerBucketEntityEvent event) {
        Ward ward = wardAt(event.getEntity().getLocation());
        if (ward != null && !allowed(event.getPlayer(), ward)) {
            event.setCancelled(true);
            deny(event.getPlayer(), ward, event.getEntity().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        Ward ward = wardAt(event.getBlock());
        if (ward == null) {
            return;
        }
        if (event.getPlayer() != null) {
            if (!allowed(event.getPlayer(), ward)) {
                event.setCancelled(true);
                deny(event.getPlayer(), ward, event.getBlock().getLocation());
            }
        } else {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        if (wardAt(event.getBlock()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent event) {
        if (event.getSource().getType() == Material.FIRE && wardAt(event.getBlock()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFluidFlow(BlockFromToEvent event) {
        Ward toWard = wardAt(event.getToBlock());
        if (toWard == null) {
            return;
        }
        Ward fromWard = wardAt(event.getBlock());
        if (fromWard != toWard) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        filterExplodedBlocks(event.blockList());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        filterExplodedBlocks(event.blockList());
    }

    private void filterExplodedBlocks(List<Block> blocks) {
        blocks.removeIf(block -> wardAt(block) != null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        Ward pistonWard = wardAt(event.getBlock());
        for (Block moved : event.getBlocks()) {
            Ward w = wardAt(moved);
            if (w != null && w != pistonWard) {
                event.setCancelled(true);
                return;
            }
            Ward dst = wardAt(moved.getRelative(event.getDirection()));
            if (dst != null && dst != pistonWard) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        Ward pistonWard = wardAt(event.getBlock());
        for (Block moved : event.getBlocks()) {
            Ward w = wardAt(moved);
            if (w != null && w != pistonWard) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        if (event.getEntity() instanceof Player p) {
            Ward ward = wardAt(event.getBlock());
            if (ward != null && !allowed(p, ward)) {
                event.setCancelled(true);
                deny(p, ward, event.getBlock().getLocation());
            }
            return;
        }
        if (wardAt(event.getBlock()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSignChange(SignChangeEvent event) {
        Ward ward = wardAt(event.getBlock());
        if (ward != null && !allowed(event.getPlayer(), ward)) {
            event.setCancelled(true);
            deny(event.getPlayer(), ward, event.getBlock().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTakeLecternBook(PlayerTakeLecternBookEvent event) {
        Ward ward = wardAt(event.getLectern().getBlock());
        if (ward != null && !allowed(event.getPlayer(), ward)) {
            event.setCancelled(true);
            deny(event.getPlayer(), ward, event.getLectern().getLocation());
        }
    }

    // ------------------------------------------------------------------ containers & interactions

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block == null) {
            return;
        }
        Ward ward = wardAt(block);
        if (ward == null || allowed(event.getPlayer(), ward)) {
            return;
        }
        if (event.getAction() == Action.PHYSICAL) {
            Material m = block.getType();
            if (m == Material.FARMLAND || m == Material.TURTLE_EGG) {
                event.setCancelled(true);
            }
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (isProtectedInteract(block)) {
            event.setCancelled(true);
            deny(event.getPlayer(), ward, block.getLocation());
        }
    }

    private static boolean isProtectedInteract(Block block) {
        if (block.getState() instanceof Container) {
            return true;
        }
        Material m = block.getType();
        if (PROTECTED_INTERACT.contains(m) || Tag.FLOWER_POTS.isTagged(m) || Tag.CAMPFIRES.isTagged(m)
                || Tag.SHULKER_BOXES.isTagged(m)) {
            return true;
        }
        String name = m.name();
        return name.equals("CHISELED_BOOKSHELF") || name.equals("CRAFTER") || name.endsWith("_SHELF");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHopperMove(InventoryMoveItemEvent event) {
        InventoryHolder src = event.getSource().getHolder();
        InventoryHolder dst = event.getDestination().getHolder();
        Location srcLoc = event.getSource().getLocation();
        if (srcLoc == null) {
            return;
        }
        Ward srcWard = wardAt(srcLoc);
        if (srcWard == null) {
            return;
        }
        Location dstLoc = event.getDestination().getLocation();
        Ward dstWard = dstLoc != null ? wardAt(dstLoc) : null;
        if (dstWard != srcWard) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------ entities inside ward

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreakByEntity(HangingBreakByEntityEvent event) {
        Ward ward = wardAt(event.getEntity().getLocation());
        if (ward == null) {
            return;
        }
        Player p = resolvePlayer(event.getRemover());
        if (p == null) {
            event.setCancelled(true);
        } else if (!allowed(p, ward)) {
            event.setCancelled(true);
            deny(p, ward, event.getEntity().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakEvent event) {
        if (event.getCause() == HangingBreakEvent.RemoveCause.EXPLOSION
                || event.getCause() == HangingBreakEvent.RemoveCause.ENTITY) {
            if (wardAt(event.getEntity().getLocation()) != null) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmorStandManipulate(PlayerArmorStandManipulateEvent event) {
        Ward ward = wardAt(event.getRightClicked().getLocation());
        if (ward != null && !allowed(event.getPlayer(), ward)) {
            event.setCancelled(true);
            deny(event.getPlayer(), ward, event.getRightClicked().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        handleEntityInteract(event.getPlayer(), event.getRightClicked(), event::setCancelled);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractAtEntity(PlayerInteractAtEntityEvent event) {
        handleEntityInteract(event.getPlayer(), event.getRightClicked(), event::setCancelled);
    }

    private void handleEntityInteract(Player player, Entity entity, java.util.function.Consumer<Boolean> cancel) {
        // Visitors may look at and trade with villagers; they cannot loot/manipulate frames, stands, or storage vehicles.
        if (entity instanceof Villager || entity instanceof WanderingTrader) {
            return;
        }
        if (!(entity instanceof ItemFrame || entity instanceof ArmorStand || entity instanceof LeashHitch
                || entity instanceof StorageMinecart || entity instanceof HopperMinecart
                || isChestBoat(entity) || entity instanceof Allay || entity instanceof Tameable)) {
            return;
        }
        Ward ward = wardAt(entity.getLocation());
        if (ward != null && !allowed(player, ward)) {
            cancel.accept(true);
            deny(player, ward, entity.getLocation());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        Entity victim = event.getEntity();
        if (!(victim instanceof Hanging || victim instanceof ArmorStand
                || victim instanceof Villager || victim instanceof WanderingTrader
                || victim instanceof Tameable || victim instanceof Animals || victim instanceof Allay)) {
            return;
        }
        Ward ward = wardAt(victim.getLocation());
        if (ward == null) {
            return;
        }
        Player attacker = resolvePlayer(event.getDamager());
        if (attacker == null) {
            event.setCancelled(true);
        } else if (!allowed(attacker, ward)) {
            event.setCancelled(true);
            deny(attacker, ward, victim.getLocation());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVehicleDestroy(VehicleDestroyEvent event) {
        Entity vehicle = event.getVehicle();
        if (!(vehicle instanceof StorageMinecart || vehicle instanceof HopperMinecart || isChestBoat(vehicle))) {
            return;
        }
        Ward ward = wardAt(vehicle.getLocation());
        if (ward == null) {
            return;
        }
        Player attacker = resolvePlayer(event.getAttacker());
        if (attacker == null) {
            event.setCancelled(true);
        } else if (!allowed(attacker, ward)) {
            event.setCancelled(true);
            deny(attacker, ward, vehicle.getLocation());
        }
    }

    private static boolean isChestBoat(Entity entity) {
        return entity.getType().name().endsWith("_CHEST_BOAT") || entity.getType().name().endsWith("_CHEST_RAFT");
    }
}


package com.server.greatbuildings.engine;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Places carpet cushions ({@link BlockDisplay}) on benches, chairs, couches, and thrones in GreatBuildings
 * structures, and seats players on invisible marker armor stands when they right-click a cushioned seat.
 */
public final class SeatManager implements Listener {

    private static final double SEAT_Y = 0.5;

    private final JavaPlugin plugin;
    private final NamespacedKey cushionKey;
    private final NamespacedKey seatKey;

    public SeatManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.cushionKey = new NamespacedKey(plugin, "gb_cushion");
        this.seatKey = new NamespacedKey(plugin, "gb_seat");
    }

    /** Places a cushion of the given carpet material on the bottom-half stair seat at (x, y, z). */
    public void placeCushion(World world, int x, int y, int z, Material carpet) {
        if (!(world.getBlockAt(x, y, z).getBlockData() instanceof Stairs stairs)
                || stairs.getHalf() != Bisected.Half.BOTTOM) {
            return;
        }
        Location center = new Location(world, x + 0.5, y + SEAT_Y, z + 0.5);
        for (Entity existing : world.getNearbyEntities(center, 0.3, 0.3, 0.3,
                e -> e instanceof BlockDisplay && isCushion(e))) {
            existing.remove();
        }
        float minX = 1 / 16f, maxX = 15 / 16f, minZ = 1 / 16f, maxZ = 15 / 16f;
        switch (stairs.getFacing()) {
            case NORTH -> minZ = 0.5f;
            case SOUTH -> maxZ = 0.5f;
            case WEST -> minX = 0.5f;
            case EAST -> maxX = 0.5f;
            default -> {
            }
        }
        float fx = minX, fz = minZ, sx = maxX - minX, sz = maxZ - minZ;
        world.spawn(center, BlockDisplay.class, display -> {
            display.setBlock(carpet.createBlockData());
            display.setTransformation(new Transformation(new Vector3f(fx - 0.5f, 0.002f, fz - 0.5f),
                    new AxisAngle4f(), new Vector3f(sx, 1f, sz), new AxisAngle4f()));
            display.setPersistent(true);
            display.getPersistentDataContainer().set(cushionKey, PersistentDataType.BYTE, (byte) 1);
        });
    }

    /** Removes all cushions inside {@code box} (used before decorating or on /gb undo). */
    public void removeCushions(World world, BoundingBox box) {
        for (Entity entity : world.getNearbyEntities(box, e -> e instanceof BlockDisplay && isCushion(e))) {
            entity.remove();
        }
    }

    private boolean isCushion(Entity entity) {
        return entity.getPersistentDataContainer().has(cushionKey, PersistentDataType.BYTE);
    }

    private boolean isSeat(Entity entity) {
        return entity.getPersistentDataContainer().has(seatKey, PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        Player player = event.getPlayer();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND || block == null
                || !Tag.STAIRS.isTagged(block.getType()) || player.isSneaking() || player.isInsideVehicle()
                || !(block.getBlockData() instanceof Stairs stairs) || stairs.getHalf() != Bisected.Half.BOTTOM) {
            return;
        }
        if (!hasCushion(block)) {
            return;
        }
        event.setCancelled(true);
        sit(player, block, stairs);
    }

    private boolean hasCushion(Block chair) {
        Location center = chair.getLocation().add(0.5, SEAT_Y, 0.5);
        return !chair.getWorld().getNearbyEntities(center, 0.3, 0.3, 0.3,
                e -> e instanceof BlockDisplay && isCushion(e)).isEmpty();
    }

    private void sit(Player rider, Block chair, Stairs stairs) {
        World world = chair.getWorld();
        Location center = chair.getLocation().add(0.5, SEAT_Y, 0.5);
        for (Entity seat : world.getNearbyEntities(center, 0.3, 0.3, 0.3,
                e -> e instanceof ArmorStand && isSeat(e))) {
            if (!seat.getPassengers().isEmpty()) {
                return;
            }
            seat.remove();
        }
        center.setYaw(yaw(stairs.getFacing().getOppositeFace()));
        ArmorStand seat = world.spawn(center, ArmorStand.class, stand -> {
            stand.setInvisible(true);
            stand.setMarker(true);
            stand.setGravity(false);
            stand.setInvulnerable(true);
            stand.setSilent(true);
            stand.setPersistent(false);
            stand.getPersistentDataContainer().set(seatKey, PersistentDataType.BYTE, (byte) 1);
        });
        if (!seat.addPassenger(rider)) {
            seat.remove();
        }
    }

    @EventHandler
    public void onDismount(EntityDismountEvent event) {
        Entity seat = event.getDismounted();
        if (seat instanceof ArmorStand && isSeat(seat)) {
            Bukkit.getScheduler().runTask(plugin, seat::remove);
        }
    }

    /** Ejects seated players and removes temporary seat entities across all worlds. */
    public void removeSeats() {
        for (World world : Bukkit.getWorlds()) {
            for (ArmorStand stand : world.getEntitiesByClass(ArmorStand.class)) {
                if (isSeat(stand)) {
                    stand.eject();
                    stand.remove();
                }
            }
        }
    }

    private static float yaw(BlockFace face) {
        return switch (face) {
            case SOUTH -> 0f;
            case WEST -> 90f;
            case NORTH -> 180f;
            case EAST -> -90f;
            default -> 0f;
        };
    }
}


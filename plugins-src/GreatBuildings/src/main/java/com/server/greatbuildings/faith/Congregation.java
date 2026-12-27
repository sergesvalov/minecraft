package com.server.greatbuildings.faith;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;

import java.util.List;

/** The people of one sacred building: a priest walking his route, and merchants if it has them. */
final class Congregation {

    private static final double PRIEST_STEP = 0.11;
    private static final int STOP_TICKS = 240;

    private final FaithManager faith;
    private final World world;
    private final Cult.Site site;
    private final Cult cult;
    private final Villager[] merchants;
    private LivingEntity priest;
    private long nextGreeting;
    private int target = 1, direction = 1, wait;

    Congregation(FaithManager faith, World world, Cult.Site site) {
        this.faith = faith;
        this.world = world;
        this.site = site;
        this.cult = site.cult();
        this.merchants = new Villager[cult.stalls().size()];
    }

    /** Every 5 seconds: brings in whoever is missing where chunks are active, and turns merchants to customers. */
    void gather(Treasury treasury, boolean defiled) {
        if (cult.sacred() && !defiled && active(at(cult.chest()))) {
            treasury.tend(world, site);
        }
        if (cult.sacred() && !alive(priest) && routeActive()) {
            Location start = at(cult.route().getFirst());
            target = 1;
            direction = 1;
            wait = STOP_TICKS;
            priest = cult == Cult.APOLLO ? spawnKeeper(start) : spawnPriest(start);
        }
        for (int i = 0; i < merchants.length; i++) {
            if (alive(merchants[i])) {
                greet(merchants[i]);
                continue;
            }
            Location spot = at(cult.stalls().get(i));
            if (active(spot) && standable(spot)) {
                Location middle = at(cult.center());
                spot.setYaw(Guidance.yaw(middle.getX() - spot.getX(), middle.getZ() - spot.getZ()));
                merchants[i] = Goods.spawnMerchant(faith, world, spot, cult == Cult.SHOP ? Goods.SHOP : i);
            }
        }
    }

    private Villager spawnPriest(Location start) {
        return world.spawn(start, Villager.class, v -> {
            faith.prepare(v, cult.path("priest.name"), NamedTextColor.LIGHT_PURPLE);
            v.setAI(false);
            v.setProfession(Villager.Profession.CLERIC);
            v.setVillagerType(Villager.Type.DESERT);
            v.setRecipes(List.of());
        });
    }

    /** The keeper of the statue: a human in a white tunic with a golden wreath. */
    private Mannequin spawnKeeper(Location start) {
        return world.spawn(start, Mannequin.class, m -> {
            faith.prepare(m, cult.path("priest.name"), NamedTextColor.GOLD);
            m.setImmovable(true);
            m.setDescription(null);
            var equipment = m.getEquipment();
            equipment.setHelmet(new ItemStack(Material.GOLDEN_HELMET));
            equipment.setChestplate(tunic(Material.LEATHER_CHESTPLATE, Color.WHITE));
            equipment.setLeggings(tunic(Material.LEATHER_LEGGINGS, Color.WHITE));
            equipment.setBoots(tunic(Material.LEATHER_BOOTS, Color.fromRGB(0xB8860B)));
            equipment.setItemInMainHand(new ItemStack(Material.BOW));
        });
    }

    private static ItemStack tunic(Material material, Color color) {
        ItemStack item = new ItemStack(material);
        item.editMeta(LeatherArmorMeta.class, meta -> meta.setColor(color));
        return item;
    }

    /** The priest, or null while he is away. */
    Entity priest() {
        return alive(priest) ? priest : null;
    }

    boolean isPriest(Entity entity) {
        return entity.equals(priest);
    }

    Cult.Site site() {
        return site;
    }

    World world() {
        return world;
    }

    private void greet(Villager merchant) {
        Player nearest = null;
        for (Player p : merchant.getLocation().getNearbyPlayers(8)) {
            if (nearest == null || p.getLocation().distanceSquared(merchant.getLocation())
                    < nearest.getLocation().distanceSquared(merchant.getLocation())) {
                nearest = p;
            }
        }
        if (nearest != null) {
            if (cult == Cult.SHOP && System.currentTimeMillis() >= nextGreeting) {
                nextGreeting = System.currentTimeMillis() + 90_000L;
                faith.speak(merchant, cult.path("merchant.lines"), 8);
            }
            merchant.setRotation(Guidance.yaw(nearest.getX() - merchant.getX(), nearest.getZ() - merchant.getZ()), 0);
        }
    }

    /** Every tick: moves the priest along his route. His AI is off, so he never strays or opens anything. */
    void tick() {
        if (!alive(priest)) {
            return;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        Location now = priest.getLocation();
        Location to = at(cult.route().get(target));
        double dx = to.getX() - now.getX(), dy = to.getY() - now.getY(), dz = to.getZ() - now.getZ();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance <= PRIEST_STEP) {
            to.setYaw(now.getYaw());
            priest.teleport(to);
            arrive();
            return;
        }
        double k = PRIEST_STEP / distance;
        Location next = now.clone().add(dx * k, dy * k, dz * k);
        if (!active(next)) {
            return;
        }
        next.setYaw(Guidance.yaw(dx, dz));
        next.setPitch(0);
        priest.teleport(next);
    }

    private void arrive() {
        int stop = target;
        if (target == cult.route().size() - 1) {
            direction = -1;
        } else if (target == 0) {
            direction = 1;
        }
        target += direction;
        if (!cult.stops().contains(stop)) {
            return;
        }
        wait = STOP_TICKS;
        Location altar = at(cult.altar());
        Location here = priest.getLocation();
        if (cult.altarStops().contains(stop)) {
            priest.setRotation(Guidance.yaw(altar.getX() - here.getX(), altar.getZ() - here.getZ()), -10);
            world.spawnParticle(Particle.END_ROD, altar, 40, 1.2, 1.2, 1.2, 0.02);
            world.playSound(here, Sound.BLOCK_BELL_USE, SoundCategory.NEUTRAL, 1.5f, 0.8f);
            faith.speak(priest, cult.path("priest.altar-lines"), 24);
        } else {
            faith.speak(priest, cult.path("priest.lines"), 16);
        }
    }

    void leave() {
        if (priest != null) {
            priest.remove();
        }
        for (Villager merchant : merchants) {
            if (merchant != null) {
                merchant.remove();
            }
        }
    }

    private Location at(Cult.Spot s) {
        return new Location(world, site.x(s) + 0.5, site.y(s), site.z(s) + 0.5);
    }

    private boolean routeActive() {
        return cult.route().stream().map(this::at).allMatch(this::active)
                && standable(at(cult.route().getFirst()));
    }

    private boolean active(Location l) {
        int cx = l.getBlockX() >> 4, cz = l.getBlockZ() >> 4;
        return world.isChunkLoaded(cx, cz)
                && world.getChunkAt(cx, cz).getLoadLevel() == Chunk.LoadLevel.ENTITY_TICKING;
    }

    private static boolean standable(Location l) {
        Block feet = l.getBlock();
        return feet.isPassable() && !feet.isLiquid() && feet.getRelative(0, 1, 0).isPassable()
                && feet.getRelative(0, -1, 0).getType().isSolid();
    }

    private static boolean alive(Entity v) {
        return v != null && v.isValid();
    }
}

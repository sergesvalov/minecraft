package com.server.greatbuildings.faith;

import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.List;

/** The people of one temple: a priest walking between the court, the altar and the porch, and merchants. */
final class Congregation {

    private static final double PRIEST_STEP = 0.11;
    private static final int STOP_TICKS = 240;

    private final FaithManager faith;
    private final World world;
    private final TempleSite site;
    private final Villager[] merchants = new Villager[TempleSite.STALLS.size()];
    private Villager priest;
    private int target = 1, direction = 1, wait;

    Congregation(FaithManager faith, World world, TempleSite site) {
        this.faith = faith;
        this.world = world;
        this.site = site;
    }

    /** Every 5 seconds: brings in whoever is missing where chunks are active, and turns merchants to customers. */
    void gather() {
        if (!alive(priest) && routeActive()) {
            Location start = at(TempleSite.PRIEST_ROUTE.getFirst());
            target = 1;
            direction = 1;
            wait = STOP_TICKS;
            priest = world.spawn(start, Villager.class, v -> {
                faith.prepare(v, "faith.priest.name", "Священник", NamedTextColor.LIGHT_PURPLE);
                v.setAI(false);
                v.setProfession(Villager.Profession.CLERIC);
                v.setVillagerType(Villager.Type.DESERT);
                v.setRecipes(List.of());
            });
        }
        for (int i = 0; i < merchants.length; i++) {
            if (alive(merchants[i])) {
                greet(merchants[i]);
                continue;
            }
            Location spot = at(TempleSite.STALLS.get(i));
            if (active(spot) && standable(spot)) {
                Location middle = at(TempleSite.COURT_CENTER);
                spot.setYaw(Guidance.yaw(middle.getX() - spot.getX(), middle.getZ() - spot.getZ()));
                merchants[i] = Goods.spawnMerchant(faith, world, spot, i);
            }
        }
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
        Location to = at(TempleSite.PRIEST_ROUTE.get(target));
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
        if (target == TempleSite.PRIEST_ROUTE.size() - 1) {
            direction = -1;
        } else if (target == 0) {
            direction = 1;
        }
        target += direction;
        if (!TempleSite.PRIEST_STOPS.contains(stop)) {
            return;
        }
        wait = STOP_TICKS;
        Location altar = at(TempleSite.ALTAR);
        Location here = priest.getLocation();
        if (stop == 4) {
            priest.setRotation(Guidance.yaw(altar.getX() - here.getX(), altar.getZ() - here.getZ()), -10);
            world.spawnParticle(Particle.END_ROD, altar.clone().add(0, 2, 0), 40, 1.5, 1.5, 1.5, 0.02);
            world.playSound(here, Sound.BLOCK_BELL_USE, SoundCategory.NEUTRAL, 1.5f, 0.8f);
            faith.speak(priest, "faith.priest.altar-lines", 24);
        } else {
            faith.speak(priest, "faith.priest.lines", 16);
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

    private Location at(TempleSite.Spot s) {
        return new Location(world, site.x(s) + 0.5, site.y(s), site.z(s) + 0.5);
    }

    private boolean routeActive() {
        return TempleSite.PRIEST_ROUTE.stream().map(this::at).allMatch(this::active)
                && standable(at(TempleSite.PRIEST_ROUTE.getFirst()));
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

    private static boolean alive(Villager v) {
        return v != null && v.isValid();
    }
}

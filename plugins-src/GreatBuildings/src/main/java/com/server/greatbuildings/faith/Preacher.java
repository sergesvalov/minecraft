package com.server.greatbuildings.faith;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.entity.WanderingTrader;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A preacher wandering the world. He strolls and talks to players nearby; asked by a player, he names the way to
 * the temple and leads there, waiting for those who fall behind. When his time is nearly up he walks to the temple.
 */
final class Preacher {

    private static final double STROLL_SPEED = 0.5, LEAD_SPEED = 0.7;
    private static final double WAIT_DISTANCE = 12, LOST_DISTANCE = 48;
    private static final int STEP = 12;
    /** Ticks of this class run twice a second. */
    private static final int STUCK_TICKS = 6, GIVE_UP = 8;

    private final FaithManager faith;
    private final Cult cult;
    private final WanderingTrader body;
    private int lifeLeft;
    private int nextMove = 4, nextWords = 10;
    private UUID follower;
    private Location lastPosition;
    private int still, detours;

    Preacher(FaithManager faith, Cult cult, WanderingTrader body) {
        this.faith = faith;
        this.cult = cult;
        this.body = body;
        this.lifeLeft = Math.max(1, faith.plugin().getConfig().getInt("faith.preachers.stay-minutes", 15)) * 120;
        this.lastPosition = body.getLocation();
    }

    Cult cult() {
        return cult;
    }

    WanderingTrader body() {
        return body;
    }

    /** Runs every half a second; false when the preacher is gone. */
    boolean tick() {
        if (!body.isValid()) {
            return false;
        }
        Location temple = faith.nearestTemple(cult, body.getLocation());
        if (temple == null || --lifeLeft <= 0) {
            body.remove();
            return false;
        }
        if (follower != null) {
            lead(temple);
            return true;
        }
        if (--nextWords <= 0) {
            nextWords = ThreadLocalRandom.current().nextInt(80, 160);
            faith.speak(body, cult.path("preachers.lines"), 12);
        }
        boolean pilgrimage = lifeLeft < faith.plugin().getConfig().getInt("faith.preachers.pilgrimage-minutes", 7) * 120;
        if (pilgrimage && FaithManager.horizontalDistance(body.getLocation(), temple) > Guidance.ARRIVED) {
            walkTowards(temple, STROLL_SPEED);
        } else if (--nextMove <= 0) {
            nextMove = ThreadLocalRandom.current().nextInt(8, 20);
            var random = ThreadLocalRandom.current();
            Location to = FaithManager.surface(body.getWorld(), body.getX() + random.nextInt(-9, 10),
                    body.getZ() + random.nextInt(-9, 10));
            if (to != null && Math.abs(to.getY() - body.getY()) < 5) {
                body.getPathfinder().moveTo(to, STROLL_SPEED);
            }
        }
        return true;
    }

    void guide(Player player) {
        Location temple = faith.nearestTemple(cult, body.getLocation());
        if (temple == null) {
            return;
        }
        faith.tell(player, body, Guidance.directions(faith.line(cult.path("preachers.place")), temple.getX() - player.getX(), temple.getZ() - player.getZ()));
        if (FaithManager.horizontalDistance(body.getLocation(), temple) <= Guidance.ARRIVED
                || player.getUniqueId().equals(follower)) {
            return;
        }
        if (follower != null) {
            faith.tell(player, body, "Я уже веду путника. Иди с нами!");
            return;
        }
        follower = player.getUniqueId();
        detours = 0;
        still = 0;
        faith.tell(player, body, "Ступай за мной, я покажу дорогу. Отстанешь — подожду.");
    }

    private void lead(Location temple) {
        lifeLeft++; // the way may be long: time stops while he leads someone
        Player player = Bukkit.getPlayer(follower);
        if (player == null || !player.getWorld().equals(body.getWorld())
                || player.getLocation().distance(body.getLocation()) > LOST_DISTANCE) {
            follower = null;
            return;
        }
        if (FaithManager.horizontalDistance(body.getLocation(), temple) <= Guidance.ARRIVED) {
            faith.tell(player, body, faith.line(cult.path("preachers.arrived")));
            follower = null;
            return;
        }
        showTrail(player, temple);
        if (player.getLocation().distance(body.getLocation()) > WAIT_DISTANCE) {
            body.getPathfinder().stopPathfinding();
            still = 0;
            return;
        }
        if (!walkTowards(temple, LEAD_SPEED)) {
            faith.tell(player, body, "Дальше мне не пройти. "
                    + Guidance.directions(faith.line(cult.path("preachers.place")), temple.getX() - player.getX(), temple.getZ() - player.getZ())
                    + " Иди за огоньками.");
            follower = null;
        }
    }

    /** Sparks from the player towards the temple, seen only by that player. */
    private void showTrail(Player player, Location temple) {
        double[] end = Guidance.next(player.getX(), player.getZ(), temple.getX(), temple.getZ(), 1, 0);
        double dx = end[0] - player.getX(), dz = end[1] - player.getZ();
        for (int i = 2; i <= 6; i++) {
            player.spawnParticle(Particle.END_ROD, player.getX() + dx * i, player.getY() + 1.2, player.getZ() + dz * i,
                    1, 0, 0, 0, 0);
        }
    }

    /** Keeps walking to the temple in short legs, turning aside when stuck. False when there is no way on. */
    private boolean walkTowards(Location temple, double speed) {
        Location now = body.getLocation();
        still = now.distanceSquared(lastPosition) < 0.04 ? still + 1 : 0;
        if (still == 0 && now.distanceSquared(lastPosition) > 0.25 && body.getPathfinder().hasPath()) {
            detours = Math.max(0, detours - (ThreadLocalRandom.current().nextInt(12) == 0 ? 1 : 0));
        }
        lastPosition = now;
        if (body.getPathfinder().hasPath() && still < STUCK_TICKS) {
            return true;
        }
        if (still >= STUCK_TICKS) {
            still = 0;
            if (++detours > GIVE_UP) {
                detours = 0;
                return false;
            }
        }
        double side = (detours % 2 == 0 ? 1 : -1) * ((detours + 1) / 2) * Math.toRadians(35);
        for (double extra : new double[]{0, 0.4, -0.4, 0.9, -0.9}) {
            double[] n = Guidance.next(now.getX(), now.getZ(), temple.getX(), temple.getZ(), STEP, side + extra);
            Location to = FaithManager.surface(body.getWorld(), n[0], n[1]);
            if (to != null && body.getPathfinder().moveTo(to, speed)) {
                return true;
            }
        }
        return true;
    }
}

package com.server.greatbuildings.faith;

import com.server.greatbuildings.engine.Placement;

/** Pure maths and wording for showing the way to the temple. */
final class Guidance {

    static final double ARRIVED = 24;

    private Guidance() {
    }

    static String directions(String place, double dx, double dz) {
        double distance = Math.hypot(dx, dz);
        if (distance < 64) {
            return place + " совсем рядом — подними глаза!";
        }
        long rounded = Math.max(100, Math.round(distance / 100.0) * 100);
        return place + " " + Placement.compassDirection(dx, dz) + ", примерно в " + rounded + " блоках отсюда.";
    }

    /** Next point at most {@code step} blocks towards the goal, turned by {@code turn} radians to get around obstacles. */
    static double[] next(double x, double z, double goalX, double goalZ, double step, double turn) {
        double dx = goalX - x, dz = goalZ - z;
        double distance = Math.hypot(dx, dz);
        if (distance <= step) {
            return new double[]{goalX, goalZ};
        }
        double angle = Math.atan2(dz, dx) + turn;
        return new double[]{x + Math.cos(angle) * step, z + Math.sin(angle) * step};
    }

    static float yaw(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }
}

package net.xuwu.aetherreforged.entity.sunspirit;

import net.minecraft.world.phys.Vec3;

/** Shared geometry and clocks for the two altar attacks. Ages are relative to each construct's spawn. */
public final class SolarAltar {
    public static final int ALTAR_SPAWN = 5;
    public static final int TRAVEL = 40;
    public static final int WALL_SPAWN = 65;
    public static final int WALL_LIFE = 420;
    public static final int WALL_FADE = 20;
    public static final int HOLD_AFTER_WALL = 8;
    public static final int RETRACT = WALL_SPAWN + WALL_LIFE + HOLD_AFTER_WALL;
    public static final int CARD_END = RETRACT + TRAVEL;

    public static final float CROSS_REACH = 48;
    public static final float CROSS_HEIGHT = 1.6F;
    public static final float CROSS_RADIUS = 0.85F;
    public static final float BLUE_REACH = 29;
    public static final float BLUE_HEIGHT = 6.5F;
    public static final float BLUE_RADIUS = 0.95F;
    public static final float[] BLUE_PANEL_CENTERS = {-27, -21, -15, -9, -3, 3, 9, 15, 21, 27};
    public static final float BLUE_PANEL_HALF_SPAN = 1.85F;

    private SolarAltar() {}

    public static float wallFraction(int age) {
        return Math.clamp(Math.min(age, WALL_LIFE - age) / (float) WALL_FADE, 0.0F, 1.0F);
    }

    public static float wallYaw(int age) {
        return -2.0F * Math.clamp(age - 29, 0, 381);
    }

    public static boolean touchesWall(Vec3 relative, Vec3 direction, float reach, float height, float radius) {
        return relative.y >= 0 && relative.y <= height
                && Math.abs(relative.dot(direction)) <= reach
                && Math.abs(relative.x * direction.z - relative.z * direction.x) <= radius;
    }

    /** BossRush 24-barrier gapped laser fence: active panels at +/-3, 9, 15, 21, 27 with safe gaps at +/-6, 12, 18, 24. */
    public static boolean touchesGappedBarrier(Vec3 relative, Vec3 direction, float height, float radius) {
        if (relative.y < 0 || relative.y > height) return false;
        if (Math.abs(relative.x * direction.z - relative.z * direction.x) > radius) return false;
        double along = relative.dot(direction);
        for (float center : BLUE_PANEL_CENTERS) {
            if (Math.abs(along - center) <= BLUE_PANEL_HALF_SPAN) {
                return true;
            }
        }
        return false;
    }

    /** BossRush 18-predic_ray 6-tier ground lead using true per-tick horizontal displacement (dx, dz). */
    public static Vec3 predictGroundPoint(double x, double z, double dx, double dz, double groundY) {
        double scaledDx = dx * 100.0;
        double scaledDz = dz * 100.0;
        double vector = scaledDx * scaledDx + scaledDz * scaledDz;
        double lead;
        if (vector <= 10.0) {
            lead = 0.0;
        } else if (vector <= 100.0) {
            lead = 1.295;
        } else if (vector <= 600.0) {
            lead = 3.6;
        } else if (vector <= 2000.0) {
            lead = 5.0;
        } else if (vector <= 5000.0) {
            lead = 11.0;
        } else {
            lead = 14.0;
        }
        double horiz = Math.hypot(dx, dz);
        if (lead <= 0.0 || horiz < 1.0E-5) {
            return new Vec3(x, groundY, z);
        }
        return new Vec3(x + (dx / horiz) * lead, groundY, z + (dz / horiz) * lead);
    }

    /** BossRush 15-fireray outward spiral step (^1 ^ ^-1 facing center): moves 1 block tangentially + 1 block outward. */
    public static Vec3 advanceOutwardSpiral(double anchorX, double anchorZ, double x, double y, double z) {
        double dx = x - anchorX;
        double dz = z - anchorZ;
        double dist = Math.hypot(dx, dz);
        if (dist < 1.0E-4) {
            return new Vec3(x + 1.0, y, z);
        }
        double rx = dx / dist;
        double rz = dz / dist;
        // Local +X (left when facing center (-rx, -rz)) is (rz, -rx)
        double tx = rz;
        double tz = -rx;
        return new Vec3(x + rx + tx, y, z + rz + tz);
    }
}

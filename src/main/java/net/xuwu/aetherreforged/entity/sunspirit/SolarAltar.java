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
    public static final float CROSS_HEIGHT = 4;
    public static final float CROSS_RADIUS = 1.2F;
    public static final float BLUE_REACH = 27;
    public static final float BLUE_HEIGHT = 6.5F;
    public static final float BLUE_RADIUS = 1.25F;

    private SolarAltar() {}

    public static float wallFraction(int age) {
        return net.minecraft.util.Mth.clamp(Math.min(age, WALL_LIFE - age) / (float) WALL_FADE, 0.0F, 1.0F);
    }

    public static float wallYaw(int age) {
        return -2.0F * net.minecraft.util.Mth.clamp(age - 29, 0, 381);
    }

    public static boolean touchesWall(Vec3 relative, Vec3 direction, float reach, float height, float radius) {
        return relative.y >= 0 && relative.y <= height
                && Math.abs(relative.dot(direction)) <= reach
                && Math.abs(relative.x * direction.z - relative.z * direction.x) <= radius;
    }
}

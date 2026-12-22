package net.xuwu.aetherreforged.combat;

import net.minecraft.world.phys.Vec3;

/** A single clock for sequential recharge. The first charge keeps its progress when the next is spent. */
public final class DashMeter {
    private DashMeter() {}

    public static final int DURATION = 8;
    // Sum is exactly 100. A quick push, then ease out rather than sliding for an extra block.
    private static final int[] CURVE = {18, 22, 19, 15, 11, 8, 5, 2};

    public static double fraction(int tick) {
        return CURVE[tick] * .01;
    }

    public static int charges(int max, int cooldown, int debt) {
        return Math.max(0, max - (debt + cooldown - 1) / cooldown);
    }

    public static Vec3 displacement(int left, int forward, float yaw, double distance) {
        if (left == 0 && forward == 0) forward = 1;
        return new Vec3(left, 0, forward).normalize().yRot((float) Math.toRadians(-yaw)).scale(distance);
    }
}

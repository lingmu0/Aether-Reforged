package net.xuwu.aetherreforged.entity.valkyrie;

import net.minecraft.world.phys.AABB;

/** The expanding pillar and the downward cut use the same dimensions on both sides. */
public final class ExcaliburGeometry {
    public static final float HILT_HEIGHT = 3.6F;
    public static final float PILLAR_HEIGHT = 42;
    public static final int REACH = 26;
    public static final int CUT_HEIGHT = 20;
    public static final float HALF_WIDTH = 4.5F;
    public static final int IMPACT_TICK = 2;

    private ExcaliburGeometry() {}

    public record Pillar(float growth, float height) {
        public float radiusAt(float y) {
            float fraction = net.minecraft.util.Mth.clamp(y / PILLAR_HEIGHT, 0, 1);
            return .17F + growth * (.98F + 12.85F * (float) Math.pow(fraction, .64));
        }
    }

    public static Pillar pillar(float progress) {
        float p = net.minecraft.util.Mth.clamp(progress, 0, 1);
        float growth = p * (2 - p);
        return new Pillar(growth, 2.4F + (PILLAR_HEIGHT - 2.4F) * growth);
    }

    // The template bounds stop at the first ceiling layer. Upper temple pieces are placed separately.
    public static boolean insideTemple(AABB room, double x, double y, double z) {
        return x >= room.minX && x < room.maxX && z >= room.minZ && z < room.maxZ
                && y >= room.minY && y < room.maxY + PILLAR_HEIGHT;
    }

    public static boolean insideCut(double dx, double dz, double forwardX, double forwardZ) {
        double along = dx * forwardX + dz * forwardZ;
        double lateral = dx * forwardZ - dz * forwardX;
        return along >= -0.5 && along <= REACH + 0.5 && Math.abs(lateral) <= HALF_WIDTH;
    }
}

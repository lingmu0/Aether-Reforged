package net.xuwu.aetherreforged.worldgen.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Pure-Java coordinate constants and rotation transforms for the expanded Silver Acropolis.
 */
public final class SilverAcropolisLayout {
    // Full exterior Basilica piece footprint relative to rearOrigin
    public static final int LOCAL_MIN_X = -7;
    public static final int LOCAL_MAX_X = 38;
    public static final int LOCAL_MIN_Y = -5;
    public static final int LOCAL_MAX_Y = 42;
    public static final int LOCAL_MIN_Z = -13;
    public static final int LOCAL_MAX_Z = 30;

    // Sealed boss arena shell (walls, flat floor slab, coffered skylight ceiling)
    public static final int ARENA_MIN_X = -3;
    public static final int ARENA_MAX_X = 34;
    public static final int ARENA_FLOOR_SLAB_Y = 4;
    public static final int ARENA_WALK_Y = 5;
    public static final int ARENA_CEILING_Y = 26;
    public static final int ARENA_MIN_Z = -10;
    public static final int ARENA_MAX_Z = 30;

    // Elevated Royal Throne walking surface (3 blocks higher than the flat combat floor)
    public static final int THRONE_WALK_Y = 8;

    // Symmetrical 6 Valkyrie Guard pillars & flat arena landings
    public static final int[] GUARD_PILLAR_X = {3, 28};
    public static final int[] GUARD_PILLAR_Z = {23, 14, 5};
    public static final int GUARD_PERCH_Y = 9;
    public static final int[] GUARD_LANDING_X = {8, 23};
    public static final int[] GUARD_LANDING_Z = {22, 14, 6};

    private SilverAcropolisLayout() {}

    public static BlockPos toWorld(BlockPos rearOrigin, Rotation rotation, int lx, int ly, int lz) {
        return rearOrigin.offset(new BlockPos(lx, ly, lz).rotate(rotation));
    }

    public static BlockPos toLocal(BlockPos rearOrigin, Rotation rotation, BlockPos worldPos) {
        return worldPos.subtract(rearOrigin).rotate(inverseRotation(rotation));
    }

    public static Rotation inverseRotation(Rotation rotation) {
        return switch (rotation) {
            case NONE -> Rotation.NONE;
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case CLOCKWISE_180 -> Rotation.CLOCKWISE_180;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
        };
    }

    public static BoundingBox worldBox(BlockPos rearOrigin, Rotation rotation,
                                       int x0, int y0, int z0, int x1, int y1, int z1) {
        BlockPos a = toWorld(rearOrigin, rotation, x0, y0, z0);
        BlockPos b = toWorld(rearOrigin, rotation, x1, y1, z1);
        return BoundingBox.fromCorners(a, b);
    }

    public static BoundingBox arenaBoundingBox(BlockPos rearOrigin, Rotation rotation) {
        return worldBox(rearOrigin, rotation,
                ARENA_MIN_X, ARENA_FLOOR_SLAB_Y, ARENA_MIN_Z,
                ARENA_MAX_X, ARENA_CEILING_Y, ARENA_MAX_Z);
    }
}

package net.xuwu.aetherreforged.worldgen.lunar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.xuwu.aetherreforged.worldgen.structure.DiamondCityPlan;
import java.util.List;

/** Coordinates relative to the city, never to the currently loaded chunk. */
public record StarCircuit(int mirrors, int defeated, boolean poolStarted, long guideUntil, long openedAt, boolean forgePowered) {
    public static final BlockPos RIFT = new BlockPos(DiamondCityPlan.RIFT_X, DiamondCityPlan.RIFT_Y, DiamondCityPlan.RIFT_Z);
    public static final BlockPos POOL = new BlockPos(0, 14, 64);
    public static final BlockPos WEST = new BlockPos(-56, 18, -10), EAST = new BlockPos(56, 18, -10);
    public static final BlockPos DOME = new BlockPos(DaylightDomeManager.DOME_OFFSET_X,
            DaylightDomeManager.DOME_OFFSET_Y, DaylightDomeManager.DOME_OFFSET_Z);
    public static final List<BlockPos> ANCHORS = List.of(RIFT.below(3), new BlockPos(-56,-7,-10),
            new BlockPos(56,-7,-10), new BlockPos(0,-7,-16), new BlockPos(0,-7,-64));
    public static final List<BlockPos> MIRRORS = List.of(new BlockPos(-56,13,-17), new BlockPos(-66,13,-17),
            new BlockPos(-66,-5,-17), new BlockPos(-66,-5,-12));
    public static final List<BlockPos> FURNACES = List.of(new BlockPos(53,-5,-17), new BlockPos(59,-5,-17),
            new BlockPos(53,-5,-3), new BlockPos(59,-5,-3));
    public static final List<BlockPos> NODES = List.of(WEST, EAST, POOL);
    public static final StarCircuit SEALED = new StarCircuit(0b10_11_10_01, 0, false, 0, 0, false);
    public static final StarCircuit LEGACY_OPEN = new StarCircuit(0, 1023, true, 0, -1, true);
    public static final int PATROL = 3, SENTINEL = 4, FIRST = 0b111000, SECOND = 0b1111000000;
    // Each mirror rotates its exit around the incoming axis.
    private static final Direction[][] EXITS = {
            {Direction.WEST, Direction.NORTH, Direction.EAST, Direction.SOUTH},
            {Direction.DOWN, Direction.SOUTH, Direction.UP, Direction.NORTH},
            {Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST},
            {Direction.UP, Direction.EAST, Direction.DOWN, Direction.WEST}
    };
    public Direction exit(int i) { return EXITS[i][(mirrors >> (2*i)) & 3]; }
    public int linked() {
        int i = 0;
        while (i < MIRRORS.size() && exit(i) == EXITS[i][0]) i++;
        return i;
    }
    public boolean cleared(int mask) { return (defeated & mask) == mask; }
    public boolean needsPower() { return cleared(SENTINEL) && !forgePowered; }

    public StarCircuit checkFurnaces(BlockPos origin, java.util.function.Predicate<BlockPos> burning) {
        if (!needsPower()) return this;
        for (BlockPos furnace : FURNACES) {
            if (!burning.test(origin.offset(furnace))) return this;
        }
        return new StarCircuit(mirrors, defeated, poolStarted, guideUntil, openedAt, true);
    }

    public int active() {
        return (cleared(PATROL) && linked() == 4 ? 1 : 0) | (cleared(SENTINEL) && forgePowered ? 2 : 0)
                | (poolStarted && cleared(FIRST | SECOND) ? 4 : 0);
    }
    public boolean open() { return active() == 7; }
    public int poolWave() { return !poolStarted || cleared(FIRST | SECOND) ? 0 : cleared(FIRST) ? 2 : 1; }
    public StarCircuit turn(int i) {
        if (!cleared(PATROL) || (active() & 1) != 0) return this;
        int step = 1 << (2*i), mask = 3 * step;
        return new StarCircuit((mirrors & ~mask) | ((mirrors + step) & mask), defeated, poolStarted, guideUntil, openedAt, forgePowered);
    }
    public StarCircuit defeated(int slot) {
        return new StarCircuit(mirrors, defeated | (1 << slot), poolStarted, guideUntil, openedAt, forgePowered);
    }
    public StarCircuit startPool() { return new StarCircuit(mirrors, defeated, true, guideUntil, openedAt, forgePowered); }
    public StarCircuit guide(long until) { return new StarCircuit(mirrors, defeated, poolStarted, until, openedAt, forgePowered); }
    public StarCircuit unlock(long now) { return new StarCircuit(mirrors, defeated, poolStarted, 0, now, forgePowered); }
}

package net.xuwu.aetherreforged.worldgen.structure;

import net.minecraft.util.RandomSource;

/**
 * Pure-Java altitude selection helpers for Gold (Solar Citadel) and Silver (Silver Acropolis) dungeons.
 * Guarantees elevated floating sky placement while strictly clamping inside dimension build height limits.
 */
public final class DungeonAltitude {
    // Gold Dungeon (Solar Citadel) vertical bounds relative to origin: [-20 .. +28]
    public static final int GOLD_MIN_ORIGIN_Y = 118;
    public static final int GOLD_MAX_ORIGIN_Y = 174;
    public static final int GOLD_BOTTOM_MARGIN = 24;
    public static final int GOLD_TOP_MARGIN = 32;
    public static final int GOLD_ABOVE_TERRAIN = 24;

    // Silver Dungeon (Silver Acropolis) vertical bounds relative to origin: [-8 .. +42]
    public static final int SILVER_BOTTOM_MARGIN = 14;
    public static final int SILVER_TOP_MARGIN = 48;

    private DungeonAltitude() {}

    public static int pickGoldY(int terrainY, int minBuildY, int maxBuildY, RandomSource random) {
        int safeMin = Math.max(minBuildY + GOLD_BOTTOM_MARGIN, GOLD_MIN_ORIGIN_Y);
        int safeMax = Math.min(maxBuildY - GOLD_TOP_MARGIN, GOLD_MAX_ORIGIN_Y);
        if (safeMax <= safeMin) {
            return Math.min(maxBuildY - GOLD_TOP_MARGIN, Math.max(minBuildY + GOLD_BOTTOM_MARGIN, safeMax));
        }
        int floor = Math.max(safeMin, terrainY + GOLD_ABOVE_TERRAIN);
        if (floor >= safeMax) {
            return safeMax;
        }
        return floor + random.nextInt(safeMax - floor + 1);
    }

    public static int pickSilverY(int terrainY, int minBuildY, int maxBuildY,
                                    int minY, int maxY, int belowTerrain, int aboveTerrain, int rangeY,
                                    RandomSource random) {
        int safeMin = Math.max(minBuildY + SILVER_BOTTOM_MARGIN, minY);
        int safeMax = Math.min(maxBuildY - SILVER_TOP_MARGIN, maxY);
        if (safeMax <= safeMin) {
            return Math.min(maxBuildY - SILVER_TOP_MARGIN, Math.max(minBuildY + SILVER_BOTTOM_MARGIN, safeMax));
        }

        int terrainBase = terrainY - belowTerrain;
        int y;
        if (random.nextInt(5) < 3) {
            int floor = Math.max(safeMin, terrainBase + aboveTerrain);
            if (floor >= safeMax) {
                y = safeMax;
            } else {
                y = floor + random.nextInt(safeMax - floor + 1);
            }
        } else {
            int span = Math.max(1, Math.min(rangeY, safeMax - safeMin + 1));
            y = Math.max(terrainBase, safeMin + random.nextInt(span));
        }
        return Math.max(safeMin, Math.min(safeMax, y));
    }

    public static boolean isOpenSkyHeight(int minBuildY, int height) {
        return height <= minBuildY + 4;
    }

    public static boolean isOpenSkyFootprint(int minBuildY, int[] sampledHeights) {
        for (int h : sampledHeights) {
            if (!isOpenSkyHeight(minBuildY, h)) {
                return false;
            }
        }
        return true;
    }

    // Diamond Dungeon (Floating Acropolis City) vertical bounds relative to origin: [-24 .. +64], dome apex +70
    public static final int DIAMOND_BOTTOM_MARGIN = 34;
    public static final int DIAMOND_TOP_MARGIN = 72;

    public static int pickDiamondY(int minBuildY, int maxBuildY, RandomSource random) {
        int low = Math.max(minBuildY + DIAMOND_BOTTOM_MARGIN, 130);
        int high = Math.min(maxBuildY - DIAMOND_TOP_MARGIN, 168);
        if (high <= low) {
            return Math.min(maxBuildY - DIAMOND_TOP_MARGIN, Math.max(minBuildY + DIAMOND_BOTTOM_MARGIN, 140));
        }
        return low + random.nextInt(high - low + 1);
    }
}

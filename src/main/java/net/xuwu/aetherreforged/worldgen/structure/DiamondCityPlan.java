package net.xuwu.aetherreforged.worldgen.structure;

import net.xuwu.aetherreforged.worldgen.lunar.StarCircuit;
import static net.xuwu.aetherreforged.worldgen.structure.DiamondCityPlan.Tile.*;

/**
 * A shared, immutable-after-construction blueprint. Coordinates refer to the surface block of
 * each floor (the player's feet are one block higher). The approach runs from -Z toward +Z.
 * Generate once, then each worldgen worker reads just the columns intersecting its piece.
 */
public final class DiamondCityPlan {
    public static final int MIN_X = -92, MAX_X = 92, MIN_Y = -26, MAX_Y = 66, MIN_Z = -96, MAX_Z = 94;
    public static final int RIFT_X = 0, RIFT_Y = 30, RIFT_Z = 64;
    private static final int WIDTH = MAX_X - MIN_X + 1, HEIGHT = MAX_Y - MIN_Y + 1;
    private static final int LOWER = -6, GALLERY = 12, TEMPLE = 28;
    private static final int[] SIDES = {-1, 1};

    public enum Tile {
        SKIP, AIR, STONE, LIGHT, SHAFT, CAP, SLAB, GLASS, GOLD, WALL, NORTH, SOUTH,
        BOOKS, DESK, BENCH, CUTTER, FORGE, WORKSHOP, CHEST_E, CHEST_W, ANCHOR,
        RIFT_BASE, RIFT_MIDDLE, RIFT_TOP, STAR_MIRROR, POOL_ALTAR, TRAPPED_STONE, TRAPPED_LIGHT
    }

    private static final Tile[] TILES = Tile.values();
    private final byte[] map = new byte[WIDTH * HEIGHT * (MAX_Z - MIN_Z + 1)];
    // Signed local Y fits in a byte. Empty columns have first > last.
    private final byte[] first = new byte[map.length / HEIGHT];
    private final byte[] last = new byte[map.length / HEIGHT];
    public static final DiamondCityPlan INSTANCE = new DiamondCityPlan();

    public int firstY(int x, int z) {
        return first[(z - MIN_Z) * WIDTH + x - MIN_X];
    }

    public int lastY(int x, int z) {
        return last[(z - MIN_Z) * WIDTH + x - MIN_X];
    }

    private DiamondCityPlan() {
        java.util.Arrays.fill(first, (byte) (MAX_Y + 1));
        java.util.Arrays.fill(last, (byte) (MIN_Y - 1));
        foundation(0, LOWER, -5, 34, 19);
        foundation(0, LOWER, -54, 22, 9);
        foundation(0, GALLERY, RIFT_Z, 24, 23);
        for (int s : SIDES) foundation(s * 56, LOWER, -10, 16, 9);

        atrium();
        gate();
        for (int s : SIDES) {
            wing(s);
            viaduct(s);
        }
        sanctuary();
        highCloister();
        gateFacade();

        for (var p : StarCircuit.ANCHORS) put(p.getX(), p.getY(), p.getZ(), ANCHOR);
        for (var p : StarCircuit.MIRRORS) {
            if (p.getY() < 0) box(p.getX(), 11, p.getZ(), p.getX(), 12, p.getZ(), GLASS);
            put(p.getX(), p.getY(), p.getZ(), STAR_MIRROR);
        }
        put(StarCircuit.POOL.getX(), StarCircuit.POOL.getY(), StarCircuit.POOL.getZ(), POOL_ALTAR);
        put(RIFT_X, RIFT_Y, RIFT_Z, RIFT_BASE);
        put(RIFT_X, RIFT_Y + 1, RIFT_Z, RIFT_MIDDLE);
        put(RIFT_X, RIFT_Y + 2, RIFT_Z, RIFT_TOP);
        traps();
    }

    private void traps() {
        // Cockatrices guard the gate, lower nave, wing approaches and treasury aisles.
        trap(0, LOWER, -33, TRAPPED_STONE);
        trap(0, LOWER, 20, TRAPPED_STONE);
        for (int s : SIDES) {
            trap(s, LOWER, -57, TRAPPED_STONE);
            trap(s * 11, LOWER, -24, TRAPPED_STONE);
            trap(s * 22, LOWER, -9, TRAPPED_STONE);
            trap(s * 36, LOWER, -10, TRAPPED_STONE);
            trap(s * 2, GALLERY, -49, TRAPPED_STONE);
            trap(s * 56, GALLERY, -21, TRAPPED_STONE);
            trap(s * 9, GALLERY, 40, TRAPPED_STONE);
        }
        // Keep Zephyrs above open terraces and bridges, clear of the domes and trial arenas.
        trap(0, GALLERY, -35, TRAPPED_LIGHT);
        trap(0, GALLERY, 22, TRAPPED_LIGHT);
        for (int s : SIDES) {
            trap(s * 36, GALLERY, -12, TRAPPED_LIGHT);
            trap(s * 13, TEMPLE, 32, TRAPPED_LIGHT);
        }
    }

    private void trap(int x, int y, int z, Tile tile) {
        boolean flying = tile == TRAPPED_LIGHT;
        if (at(x, y, z) != (flying ? LIGHT : STONE)) {
            throw new IllegalStateException("Trap does not match pavement at " + x + "," + y + "," + z);
        }
        put(x, y, z, tile);
        if (flying) for (int h = y + 1; h <= y + 3; h++)
            if (at(x, h, z) == SKIP) put(x, h, z, AIR);
        // Reserve air even where the generator would normally leave terrain untouched.
        // A Zephyr can appear three blocks to either side, with a further three for its body.
        int radius = flying ? 6 : 3;
        for (int a = x - radius; a <= x + radius; a++)
            for (int b = z - radius; b <= z + radius; b++)
                for (int h = y + (flying ? 4 : 1); h <= y + (flying ? 10 : 3); h++)
                    if (at(a, h, b) == SKIP) put(a, h, b, AIR);
    }

    private static int index(int x, int y, int z) {
        return ((z - MIN_Z) * WIDTH + x - MIN_X) * HEIGHT + y - MIN_Y;
    }

    public Tile at(int x, int y, int z) {
        return TILES[map[index(x, y, z)]];
    }

    private void put(int x, int y, int z, Tile tile) {
        if (x < MIN_X || x > MAX_X || y < MIN_Y || y > MAX_Y || z < MIN_Z || z > MAX_Z) {
            throw new IllegalArgumentException("Outside diamond city at " + x + "," + y + "," + z);
        }
        int column = (z - MIN_Z) * WIDTH + x - MIN_X;
        map[column * HEIGHT + y - MIN_Y] = (byte) tile.ordinal();
        // Deliberate AIR writes are part of the plan, including above staircases.
        if (y < first[column]) first[column] = (byte) y;
        if (y > last[column]) last[column] = (byte) y;
    }

    private void box(int x0, int y0, int z0, int x1, int y1, int z1, Tile tile) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
                for (int y = y0; y <= y1; y++) put(x, y, z, tile);
    }

    private static int oct(int x, int z) {
        int a = Math.abs(x), b = Math.abs(z);
        return Math.max(Math.max(a, b), (5 * (a + b) + 6) / 7);
    }

    private void ring(int cx, int y, int cz, int inner, int outer, Tile tile) {
        for (int x = -outer; x <= outer; x++) {
            for (int z = -outer; z <= outer; z++) {
                int r = oct(x, z);
                if (r >= inner && r <= outer) put(cx + x, y, cz + z, tile);
            }
        }
    }

    // A stepped inverted plinth. The axial ribs continue below the terraces to the pendant.
    private void foundation(int cx, int y, int cz, int radius, int depth) {
        for (int i = 1; i <= depth; i++) {
            int r = Math.max(1, radius * (depth - i) / depth);
            if (i <= 3) r = radius - i + 1;
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    int d = oct(x, z);
                    if (d > r) continue;
                    boolean rib = x == 0 || z == 0 || Math.abs(x) == Math.abs(z);
                    Tile t = rib && d + 2 >= r ? CAP : i == 2 || i == 6 ? SHAFT : STONE;
                    if (rib && i % 4 == 0 && d == r) t = LIGHT;
                    put(cx + x, y - i, cz + z, i == depth ? GLASS : t);
                }
            }
        }
    }

    // A compass rose in the paving. Repeated in miniature on the side landings.
    private void pavement(int cx, int y, int cz, int inner, int radius, int clear) {
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                int r = oct(x, z);
                if (r < inner || r > radius) continue;
                int u = Math.abs(x), v = Math.abs(z);
                boolean axis = u == 0 || v == 0 || u == v;
                Tile t = r == radius || r == inner || r % 9 == 5 ? CAP : STONE;
                if (axis && r % 3 == 0) t = LIGHT;
                if (u + v == radius - 3 || (axis && r % 9 == 5)) t = GOLD;
                put(cx + x, y - 1, cz + z, STONE);
                put(cx + x, y, cz + z, t);
                for (int i = 1; i <= clear; i++) put(cx + x, y + i, cz + z, AIR);
            }
        }
    }

    private void pier(int x, int base, int z, int top) {
        box(x, base + 1, z, x, top, z, SHAFT);
        for (int y : new int[]{base + 1, top}) {
            box(x - 1, y, z - 1, x + 1, y, z + 1, CAP);
            int band = y == top ? y - 1 : y + 1;
            box(x - 1, band, z, x + 1, band, z, STONE);
            box(x, band, z - 1, x, band, z + 1, STONE);
        }
        put(x, top - 2, z, GOLD);
        put(x, base + 3, z, LIGHT);
    }

    // Stepped archivolt, usable either across a nave or along a side arcade.
    private void arch(int x, int top, int z, int span, boolean alongZ) {
        for (int i = -span; i <= span; i++) {
            int a = x + (alongZ ? 0 : i), b = z + (alongZ ? i : 0);
            int edge = span - Math.abs(i);
            int drop = Math.max(0, span / (edge + 1) - 1);
            box(a, top - drop, b, a, top, b, STONE);
            put(a, top - drop, b, i == 0 ? LIGHT : CAP);
        }
    }

    private void parapet(int x, int y, int z, int step) {
        put(x, y + 1, z, step % 6 == 0 ? LIGHT : SLAB);
        if (step % 6 == 0) put(x, y + 2, z, SLAB);
    }

    // A flight rises one block per tread. Only clear the stairwell, preserving the floor above
    // the foot of a flight where there is sufficient headroom.
    private void stairs(int x, int y, int z, int dz, int rise, int halfWidth) {
        for (int i = 1; i <= rise; i++) {
            int h = y + i, atZ = z + dz * i;
            for (int d = -halfWidth - 1; d <= halfWidth + 1; d++) {
                int a = x + d;
                box(a, h + 1, atZ, a, h + 5, atZ, AIR);
                box(a, Math.max(y, h - 2), atZ, a, h - 1, atZ, STONE);
                if (Math.abs(d) > halfWidth) {
                    put(a, h, atZ, i % 4 == 0 ? LIGHT : CAP);
                    put(a, h + 1, atZ, SLAB);
                } else {
                    put(a, h, atZ, dz > 0 ? SOUTH : NORTH);
                }
            }
        }
    }

    private void finial(int x, int y, int z, int height) {
        for (int i = 0; i <= height; i++) {
            int r = (height - i) * 3 / height;
            ring(x, y + i, z, 0, r, i == 1 || i == height - 2 ? GOLD : i == height ? GLASS : SHAFT);
            if (r > 0) {
                for (int s : SIDES) {
                    put(x + s * r, y + i, z, LIGHT);
                    put(x, y + i, z + s * r, LIGHT);
                }
            }
        }
    }


    private void atrium() {
        pavement(0, LOWER, -5, 0, 34, 16);
        pavement(0, GALLERY, -5, 13, 35, 9);
        ring(0, 10, -5, 13, 35, SHAFT);
        ring(0, 9, -5, 13, 14, CAP);
        ring(0, 9, -5, 33, 34, CAP);
        ring(0, LOWER, -5, 0, 7, GLASS);
        ring(0, LOWER - 1, -5, 1, 6, LIGHT);
        ring(0, LOWER, -5, 8, 8, GOLD);
        ring(0, GALLERY + 1, -5, 13, 13, SLAB);
        for (int s : SIDES) {
            for (int t : SIDES) {
                // A second skin of recessed glass between the corner towers and the nave.
                for (int i = 16; i <= 28; i++) {
                    int j = 44 - i, v = Math.abs(i % 6 - 3);
                    for (int h = -5; h <= 9; h++) {
                        boolean pane = v <= 1 && h >= -2 && h <= 7 - v;
                        Tile block = pane ? GLASS : h == -4 || h == 8 || v == 3 ? SHAFT : STONE;
                        box(s * i, h, -5 + t * j, s * i, h, -5 + t * (j + 1), block);
                    }
                }
            }
            // Three bays on each face, with a second colonnade around the light well.
            for (int i : new int[]{-15, -5, 5, 15}) {
                pier(i, LOWER, -5 + s * 32, 9);
                pier(s * 32, LOWER, -5 + i, 9);
            }
            for (int i : new int[]{-10, 0, 10}) {
                arch(i, 9, -5 + s * 32, 5, false);
                arch(s * 32, 9, -5 + i, 5, true);
            }
            for (int i : new int[]{-10, 0, 10}) {
                pier(s * 14, LOWER, -5 + i, 9);
                pier(i, LOWER, -5 + s * 14, 9);
                put(s * 13, GALLERY + 1, -5 + i, LIGHT);
                put(i, GALLERY + 1, -5 + s * 13, LIGHT);
            }
            for (int i : new int[]{-5, 5}) {
                arch(i, 9, -5 + s * 14, 5, false);
                arch(s * 14, 9, -5 + i, 5, true);
            }
            for (int i = -13; i <= 13; i++) {
                if (Math.abs(i) > 5) {
                    parapet(i, GALLERY, -5 + s * 35, i);
                    parapet(s * 35, GALLERY, -5 + i, i);
                }
            }
            for (int t : SIDES) {
                int x = s * 23, z = -5 + t * 23;
                // Diagonal buttresses link the four lantern towers to the lower plinth.
                for (int h = -9; h <= 11; h++) {
                    int r = Math.min(5, 1 + (h + 9) / 2);
                    ring(x, h, z, 0, r, h == 9 || h == -4 ? CAP : STONE);
                    if (h >= -2 && h <= 8) {
                        put(x + s * r, h, z, h % 4 == 0 ? LIGHT : SHAFT);
                        put(x, h, z + t * r, h % 4 == 0 ? LIGHT : SHAFT);
                    }
                }
                lanternTower(x, z, t < 0 ? 49 : 57);
                // Bracketed ribs visible from the lower nave.
                for (int i = 9; i <= 18; i++) {
                    int u = s * i, v = -5 + t * i;
                    box(u, 8, v, u + s, 9, v + t, i % 4 == 0 ? LIGHT : CAP);
                }
            }
            stairs(s * 20, LOWER, 16, -1, GALLERY - LOWER, 3);
            for (int i = 0; i <= 11; i++) {
                // Remove the low overhang over the lower half of the stairwell.
                box(s * 20 - 3, Math.max(9, 11 - i), i, s * 20 + 3, 13, i, AIR);
                parapet(s * 16, GALLERY, i, i);
                parapet(s * 24, GALLERY, i, i);
            }
        }
        suspendedJewel();
    }

    private void lanternTower(int x, int z, int tip) {
        ring(x, GALLERY, z, 0, 5, CAP);
        ring(x, GALLERY, z, 0, 4, STONE);
        for (int s : SIDES) {
            for (int t : SIDES) pier(x + 3 * s, GALLERY, z + 3 * t, 23);
            arch(x, 23, z + s * 3, 3, false);
            arch(x + s * 3, 23, z, 3, true);
        }
        ring(x, 24, z, 0, 5, CAP);
        ring(x, 25, z, 0, 4, STONE);
        ring(x, 26, z, 0, 5, CAP);
        for (int y = 29; y <= tip - 8; y++) {
            ring(x, y, z, 0, 3, y % 9 == 0 ? CAP : STONE);
            for (int s : SIDES) {
                put(x + 3 * s, y, z, y % 9 == 0 ? GOLD : GLASS);
                put(x, y, z + 3 * s, y % 9 == 0 ? GOLD : GLASS);
            }
            for (int s : SIDES) {
                for (int t : SIDES) put(x + 2 * s, y, z + 2 * t, SHAFT);
            }
        }
        ring(x, tip - 7, z, 0, 4, CAP);
        finial(x, tip - 6, z, 6);
        // One cache beneath the lantern in each of the four corner towers.
        ring(x, 13, z, 0, 1, CAP);
        put(x, 14, z, x < 0 ? CHEST_E : CHEST_W);
        put(x, 23, z, GOLD);
        box(x, 19, z, x, 22, z, GLASS);
    }

    private void suspendedJewel() {
        // An eight-faceted crystal, with a long lower point visible through the open annulus.
        for (int h = -3; h <= 26; h++) {
            int r = h <= 17 ? (h + 3) * 8 / 20 : (26 - h) * 8 / 9;
            ring(0, h, -5, 0, r, GLASS);
            if (r > 1) ring(0, h, -5, 0, r / 2, LIGHT);
            for (int s : SIDES) {
                put(s * r, h, -5, CAP);
                put(0, h, -5 + s * r, CAP);
            }
        }
        ring(0, 17, -5, 8, 9, GOLD);
        ring(0, 18, -5, 9, 9, LIGHT);
        // Two perpendicular arches and a tilted ecliptic band; no entity renderer needed.
        for (int i = 0; i < 360; i++) {
            double a = Math.toRadians(i);
            int x = (int) Math.round(16 * Math.cos(a));
            int z = (int) Math.round(16 * Math.sin(a));
            put(x, 23 + z / 3, -5 + z, GOLD);
            if (z < 0) continue;
            for (int s : SIDES) {
                int d = (int) Math.round(x * 0.75);
                box(d, 13 + z, -5 + s * d, d + 1, 14 + z, -5 + s * d + 1, CAP);
                put(d, 15 + z, -5 + s * d, LIGHT);
            }
        }
        finial(0, 31, -5, 7);
    }


    private void gate() {
        // Projecting landing with a tapered underside and a luminous guide to the entrance.
        for (int z = -80; z <= -37; z++) {
            int width = Math.min(23, 7 + (z + 80));
            box(-width, LOWER - 2, z, width, LOWER, z, STONE);
            for (int s : SIDES) {
                put(s * width, LOWER - 1, z, CAP);
                parapet(s * width, LOWER, z, z);
                put(s * 4, LOWER, z, z % 4 == 0 ? LIGHT : SHAFT);
                if (z < -65 && z % 5 == 0) {
                    box(s * 6, -5, z, s * 6, -3, z, SHAFT);
                    put(s * 6, -2, z, GLASS);
                }
            }
            put(0, LOWER, z, z % 5 == 0 ? GOLD : CAP);
        }
        // Twin stair towers support an upper terrace. The void between their roofs frames
        // the suspended jewel from the first landing.
        for (int z = -65; z <= -39; z++) {
            int width = z <= -43 ? 22 : 10;
            box(-width, 10, z, width, 12, z, STONE);
            for (int s : SIDES) {
                put(s * width, 11, z, CAP);
                parapet(s * width, 12, z, z);
                put(s * 5, 12, z, z % 4 == 0 ? LIGHT : CAP);
            }
        }
        for (int s : SIDES) {
            for (int z : new int[]{-64, -54, -44}) {
                pier(s * 9, LOWER, z, 9);
                pier(s * 21, LOWER, z, 9);
                arch(s * 15, 9, z, 6, false);
                if (z < -44) {
                    arch(s * 21, 9, z + 5, 5, true);
                    arch(s * 9, 9, z + 5, 5, true);
                }
            }
            for (int z = -63; z <= -45; z++) {
                box(s * 22, -5, z, s * 22, 9, z, STONE);
                int inset = Math.abs((z + 64) % 10 - 5);
                if (inset <= 2) box(s * 22, -2, z, s * 22, 7 - inset, z, GLASS);
            }
            for (int z : new int[]{-64, -44}) {
                for (int x : new int[]{9, 21}) {
                    if (z == -64 || x == 21) finial(s * x, 13, z, z == -64 ? 11 : 8);
                }
            }
            for (int i = 0; i < 8; i++) {
                int x = s * (10 + i);
                box(x, 6 + i / 2, -66, x, 12 + i / 2, -65, SHAFT);
                put(x, 9 + i / 2, -66, i % 3 == 0 ? GOLD : CAP);
            }
            stairs(s * 15, LOWER, -64, 1, 18, 2);
            put(s * 20, -5, -61, s < 0 ? CHEST_E : CHEST_W);
            put(s * 15, 13, -59, s < 0 ? CHEST_E : CHEST_W);
        }
        for (int z : new int[]{-64, -54, -44}) {
            arch(0, 9, z, 9, false);
            for (int x = -8; x <= 8; x++) {
                int y = 10 + (8 - Math.abs(x)) / 2;
                box(x, 10, z - 1, x, y, z - 1, CAP);
                put(x, y + 1, z - 1, SLAB);
            }
            // A suspended lamp at the centre of each coffer.
            box(0, 6, z, 0, 8, z, GLASS);
            put(0, 5, z, GOLD);
        }
        for (int x = -22; x <= 22; x++) parapet(x, GALLERY, -65, x);
    }

    private void viaduct(int side) {
        // The two storeys have independent access. Cut through the wing's inner wall
        // and stop at its threshold so that the library furnishings remain intact.
        for (int y : new int[]{LOWER, GALLERY}) {
            for (int i = 30; i <= 42; i++) {
                int x = side * i;
                box(x, y - 2, -14, x, y, -6, STONE);
                box(x, y + 1, -13, x, y + 6, -7, AIR);
                for (int s : SIDES) {
                    int z = -10 + s * 4;
                    put(x, y - 1, z, CAP);
                    parapet(x, y, z, i);
                    put(x, y, -10 + s * 2, i % 4 == 0 ? LIGHT : SHAFT);
                }
            }
        }
        for (int z : new int[]{-14, -6}) {
            arch(36 * side, 9, z, 6, false);
            arch(36 * side, -9, z, 6, false);
        }
    }

    private void wing(int side) {
        int cx = side * 56;
        pavement(cx, LOWER, -10, 0, 16, 16);
        pavement(cx, GALLERY, -10, 0, 16, 8);
        // Faceted curtain wall, tall lancets, a belt course at the reading gallery.
        for (int x = -15; x <= 15; x++) {
            for (int z = -15; z <= 15; z++) {
                if (oct(x, z) != 15) continue;
                int u = Math.min(Math.abs(x), Math.abs(z));
                for (int y = -5; y <= 10; y++) {
                    boolean window = u % 5 <= 2 && y >= -2 && y <= 8 - Math.abs(u % 5 - 1);
                    put(cx + x, y, z - 10, y == 3 || y == 9 ? CAP : window ? GLASS : STONE);
                }
            }
        }
        for (int s : SIDES) {
            for (int i : new int[]{-6, 0, 6}) {
                pier(cx + i, LOWER, -10 + s * 15, 10);
                pier(cx + s * 15, LOWER, -10 + i, 10);
            }
            // Both flights share a real intermediate landing on the transverse balcony.
            int x = cx + s * 7;
            box(x - 2, 3, -17, x + 2, 3, -9, CAP);
            for (int i : new int[]{-3, 3}) pier(x + i, LOWER, -10, 2);
            stairs(x, LOWER, 2, -1, 9, 1);
            stairs(x, 3, -10, -1, 9, 1);
        }
        box(cx - 5, 3, -10, cx + 5, 3, -7, SHAFT);
        for (int i = -5; i <= 5; i++) {
            parapet(cx + i, 3, -10, i);
            parapet(cx + i, 3, -7, i);
        }
        if (side < 0) archive(cx);
        else workshop(cx);
        put(cx, 4, -8, side < 0 ? CHEST_E : CHEST_W);
        put(cx, -5, -22, side < 0 ? CHEST_E : CHEST_W);
        put(cx + side * 11, 13, -10, side < 0 ? CHEST_E : CHEST_W);
        // A domed belvedere, open on all sides to look down into the bridges.
        for (int s : SIDES) {
            for (int d : new int[]{-5, 5}) {
                pier(cx + d, GALLERY, -10 + s * 12, 22);
                pier(cx + s * 12, GALLERY, -10 + d, 22);
            }
            arch(cx, 22, -10 + s * 12, 5, false);
            arch(cx + s * 12, 22, -10, 5, true);
            for (int t : SIDES) {
                pier(cx + s * 11, GALLERY, -10 + t * 8, 22);
                finial(cx + s * 11, 24, -10 + t * 8, 6);
            }
        }
        ring(cx, 23, -10, 10, 14, CAP);
        dome(cx, 24, -10, 12, 10);
        finial(cx, 35, -10, 6);
        ring(cx, 13, -10, 0, 3, SLAB);
        ring(cx, 13, -10, 0, 2, CAP);
        for (int i = 0; i < 4; i++) ring(cx, 14 + i, -10, 0, 1, i == 3 ? GOLD : SHAFT);
        ring(cx, 18, -10, 0, 2, GLASS);
        ring(cx, 19, -10, 0, 1, GLASS);
    }


    private void archive(int cx) {
        for (int s : SIDES) {
            // Stacks with staggered ends leave an aisle along both sides of the reading room.
            for (int z : new int[]{-20, -16, -4, 0}) {
                box(cx + 3 * s, -5, z, cx + 5 * s, -2, z, BOOKS);
                box(cx + 3 * s, -1, z, cx + 5 * s, -1, z, SLAB);
                put(cx + 3 * s, -2, z, LIGHT);
            }
            box(cx + s * 2, -5, -12, cx + s * 2, -5, -7, BENCH);
            box(cx + s * 4, -5, -11, cx + s * 4, -5, -8, SLAB);
            put(cx + s * 2, -4, -9, DESK);
            for (int z : new int[]{-14, -5}) {
                box(cx + s * 4, 6, z, cx + s * 4, 10, z, SHAFT);
                ring(cx + s * 4, 5, z, 0, 1, GLASS);
            }
        }
    }

    private void workshop(int cx) {
        for (int s : SIDES) {
            // Paired hearths, inset crystal conduits and workbenches.
            for (int z : new int[]{-17, -3}) {
                int x = cx + 4 * s;
                box(x - 1, -5, z - 1, x + 1, -3, z + 1, STONE);
                box(x, -2, z, x, 10, z, SHAFT);
                box(x - 1, -2, z, x + 1, -2, z, CAP);
                put(x - s, -5, z, FORGE);
                put(x - s, -4, z, GOLD);
                put(x, -3, z + 1, LIGHT);
            }
            box(cx + 3 * s, -5, -11, cx + 3 * s, -5, -8, BENCH);
            put(cx + 3 * s, -4, -10, CUTTER);
            put(cx + 3 * s, -5, -8, WORKSHOP);
            box(cx + s, LOWER, -18, cx + s, LOWER, -2, GLASS);
        }
    }

    private void dome(int cx, int y, int cz, int radius, int height) {
        // Overlap successive octagons to seal the crown even where the profile flattens.
        int previous = radius;
        for (int i = 0; i <= height; i++) {
            double t = (double) i / height;
            int r = (int) Math.round(radius * Math.sqrt(1 - t * t));
            for (int x = -previous; x <= previous; x++) {
                for (int z = -previous; z <= previous; z++) {
                    int d = oct(x, z);
                    if (d < r || d > previous) continue;
                    boolean rib = x == 0 || z == 0 || Math.abs(x) == Math.abs(z);
                    put(cx + x, y + i, cz + z, rib ? GOLD : i <= 1 ? SHAFT : GLASS);
                    if (rib && d == r) put(cx + x, y + i + 1, cz + z, CAP);
                }
            }
            previous = r;
        }
    }

    private void sanctuary() {
        // A vaulted treasury under the sanctuary. The central ceremonial flight passes
        // over its entrance, while the two rear stairs return to the sanctuary ambulatory.
        pavement(0, GALLERY, RIFT_Z, 0, 24, 15);
        pavement(0, TEMPLE, RIFT_Z, 0, 24, 16);
        for (int y : new int[]{GALLERY, TEMPLE}) {
            for (int z = y == GALLERY ? 27 : 45; z <= 50; z++) {
                int width = y == GALLERY ? 17 : 10;
                box(-width, y - 2, z, width, y, z, STONE);
                for (int s : SIDES) {
                    put(s * width, y - 1, z, CAP);
                    parapet(s * width, y, z, z);
                    put(s * 8, y, z, z % 5 == 0 ? LIGHT : SHAFT);
                }
            }
        }
        // Glazed vaults behind the stairs. Keep both entrances open beside the main flight.
        for (int x = -22; x <= 22; x++) {
            for (int z = -22; z <= 22; z++) {
                if (oct(x, z) != 22) continue;
                int u = Math.min(Math.abs(x), Math.abs(z));
                boolean door = z <= -18 && Math.abs(x) <= 14;
                int window = Math.abs(u % 7 - 3);
                for (int y = 13; y <= 26; y++) {
                    if (door && y < 21) continue;
                    boolean pane = window <= 2 && y >= 16 && y <= 24 - window;
                    Tile t = y == 14 || y == 25 ? CAP : pane ? GLASS : STONE;
                    put(x, y, RIFT_Z + z, t);
                }
            }
        }
        for (int s : SIDES) {
            for (int x : new int[]{5, 13}) {
                pier(s * x, -1, 40, 9);
                ring(s * x, -2, 40, 0, 2, CAP);
                ring(s * x, -3, 40, 0, 1, GLASS);
                pier(s * x, GALLERY, 48, 26);
            }
            for (int z : new int[]{28, 40}) pier(s * 15, 0, z, 9);
            arch(s * 15, 9, 34, 6, true);
            for (int z : new int[]{54, 64, 74}) {
                pier(s * 8, GALLERY, z, 26);
                pier(s * 21, GALLERY, z, 26);
                if (z < 74) {
                    arch(s * 8, 26, z + 5, 5, true);
                    arch(s * 21, 26, z + 5, 5, true);
                }
            }
            for (int z : new int[]{56, 62, 68, 74}) {
                int x = s * 19;
                box(x - 1, 13, z - 1, x + 1, 13, z + 1, CAP);
                put(x, 14, z, z == 68 ? (s < 0 ? CHEST_E : CHEST_W) : GLASS);
            }
            // Recessed, glass-bottomed pools, with a narrow central path to the rear reliquary.
            box(s * 2, 12, 55, s * 6, 12, 75, GLASS);
            for (int z = 55; z <= 75; z += 4) put(s * 4, 11, z, LIGHT);
            for (int z : new int[]{56, 72}) {
                box(s * 4, 22, z, s * 4, 26, z, SHAFT);
                ring(s * 4, 21, z, 0, 1, GLASS);
                put(s * 4, 20, z, GOLD);
            }
            stairs(s * 13, GALLERY, 58, 1, TEMPLE - GALLERY, 2);
        }
        ring(0, 13, RIFT_Z, 0, 2, SLAB);
        ring(0, 13, RIFT_Z, 0, 1, CAP);
        put(0, 14, RIFT_Z, GLASS);
        put(0, 13, 83, CHEST_E);
        stairs(0, GALLERY, 30, 1, TEMPLE - GALLERY, 6);
        basilica();
    }

    private void basilica() {
        for (int s : SIDES) {
            for (int i : new int[]{-9, 0, 9}) {
                outerPier(s * 20, TEMPLE, RIFT_Z + i, 41);
                if (i != 0) outerPier(i, TEMPLE, RIFT_Z + s * 20, 41);
            }
            arch(0, 41, RIFT_Z + s * 20, 9, false);
            for (int t : SIDES) {
                arch(s * 20, 41, RIFT_Z + 5 * t, 5, true);
                outerPier(s * 14, TEMPLE, RIFT_Z + 14 * t, 41);
                finial(s * 14, 43, RIFT_Z + 14 * t, t > 0 ? 3 : 8);
            }
            // Carved side screens frame the altar, leaving open arches onto the balcony.
            for (int z = -8; z <= 8; z++) {
                int d = Math.abs(Math.abs(z) - 5);
                int h = 39 - d;
                box(s * 20, 29, RIFT_Z + z, s * 20, 41, RIFT_Z + z, STONE);
                if (d <= 2) box(s * 20, 31, RIFT_Z + z, s * 20, h, RIFT_Z + z, GLASS);
                put(s * 20, h + 1, RIFT_Z + z, GOLD);
                if (d == 3) box(s * 21, 29, RIFT_Z + z, s * 21, 41, RIFT_Z + z, SHAFT);
            }
            // Tall, inset lancets at the back. The lateral passages lead out of the stairwells.
            for (int x = 0; x <= 8; x++) {
                int height = 39 - Math.abs(4 - x);
                box(s * x, 29, 84, s * x, 41, 84, STONE);
                if (x > 0 && x < 8) box(s * x, 31, 84, s * x, height, 84, GLASS);
                put(s * x, height + 1, 84, GOLD);
            }
            for (int z : new int[]{54, 59, 69, 74}) {
                box(s * 5, 29, z, s * 8, 29, z, SLAB);
                box(s * 5, 30, z + 1, s * 8, 30, z + 1, SLAB);
                box(s * 5, 29, z + 1, s * 8, 29, z + 1, STONE);
            }
            for (int z = 48; z <= 79; z++) {
                put(s * 3, TEMPLE, z, z % 4 == 0 ? LIGHT : GOLD);
                if (z % 8 == 0) {
                    box(s * 4, 29, z, s * 4, 30, z, WALL);
                    put(s * 4, 31, z, GLASS);
                }
            }
        }
        ring(0, 42, RIFT_Z - 2, 15, 22, CAP);
        ring(0, 43, RIFT_Z - 2, 14, 20, STONE);
        ring(0, 44, RIFT_Z, 14, 18, SHAFT);
        dome(0, 44, RIFT_Z, 15, 5);
        finial(0, 50, RIFT_Z, 3);
        ring(0, 29, RIFT_Z, 0, 3, SLAB);
        ring(0, 29, RIFT_Z, 0, 2, STONE);
        put(0, 29, RIFT_Z, LIGHT);
    }

    private void highCloister() {
        // The third storey is an open balcony all the way around the orrery. Two high
        // viaducts join its rear corners to the temple, above the treasury approaches.
        pavement(0, TEMPLE, -5, 18, 27, 0);
        ring(0, 26, -5, 18, 27, SHAFT);
        ring(0, 25, -5, 18, 18, CAP);
        ring(0, 25, -5, 27, 27, CAP);
        ring(0, 29, -5, 18, 18, SLAB);
        ring(0, 29, -5, 27, 27, SLAB);
        for (int s : SIDES) {
            for (int t : SIDES) {
                int x = s * 23, z = -5 + t * 23;
                ring(x, 27, z, 0, 6, SHAFT);
                ring(x, 28, z, 0, 6, CAP);
                // The floor runs through the tower, with a walkable apron outside it.
                ring(x, 29, z, 4, 6, AIR);
                ring(x, 29, z, 6, 6, SLAB);
                outerPier(s * 8, GALLERY, z, 25);
                outerPier(x, GALLERY, -5 + t * 8, 25);
                arch(s * 15, 25, z, 6, false);
                arch(x, 25, -5 + t * 15, 6, true);
                outerPier(15 * s, TEMPLE, -5 + 15 * t, 43);
                ring(15 * s, 44, -5 + 15 * t, 0, 3, CAP);
                finial(15 * s, 45, -5 + 15 * t, 5);
            }
            arch(0, 25, -5 + 23 * s, 8, false);
            arch(23 * s, 25, -5, 8, true);
            for (int z = 15; z <= 49; z++) {
                int x = s * 15;
                box(x - 3, 26, z, x + 3, 28, z, STONE);
                box(x - 2, 29, z, x + 2, 32, z, AIR);
                for (int t : SIDES) {
                    put(x + t * 3, 27, z, CAP);
                    if (z > 17 && z < 46) parapet(x + t * 3, TEMPLE, z, z);
                    put(x + t * 2, 28, z, z % 4 == 0 ? LIGHT : SHAFT);
                }
            }
            for (int z : new int[]{26, 39}) outerPier(s * 15, 12, z, 25);
            for (int x : new int[]{13, 17}) arch(s * x, 25, 33, 7, true);
            stairs(12 * s, GALLERY, -35, 1, TEMPLE - GALLERY, 2);
        }
        // Paired diagonal ribs meet in a lantern high above the floating jewel.
        for (int i = -15; i <= 15; i++) {
            int h = 44 + (int) Math.round(Math.sqrt(225 - i * i) * 0.75);
            int low = 44 + (int) Math.round(Math.sqrt(225 - Math.pow(Math.min(15, Math.abs(i) + 1), 2)) * 0.75);
            for (int s : SIDES) {
                int z = -5 + s * i;
                box(i - 1, low, z - 1, i + 1, h, z + 1, SHAFT);
                box(i, h + 1, z - 1, i, h + 1, z + 1, CAP);
                put(i, h + 2, z, Math.abs(i) % 4 == 0 ? GOLD : LIGHT);
            }
        }
        ring(0, 56, -5, 0, 5, CAP);
        ring(0, 57, -5, 0, 4, STONE);
        finial(0, 58, -5, 8);
        box(0, 48, -5, 0, 55, -5, SHAFT);
        for (int y = 40; y <= 49; y++) {
            int r = y < 46 ? (y - 40) / 2 : 49 - y;
            ring(0, y, -5, 0, r, y == 46 ? GOLD : GLASS);
        }
    }

    private void outerPier(int x, int y, int z, int top) {
        pier(x, y, z, top);
        for (int h = y + 1; h <= top; h++) {
            Tile t = h == top || h == y + 1 ? CAP : h == y + 3 || h == top - 2 ? STONE : SHAFT;
            box(x - 1, h, z, x + 1, h, z, t);
            box(x, h, z - 1, x, h, z + 1, t);
        }
    }

    private void gateFacade() {
        for (int s : SIDES) {
            outerPier(s * 9, LOWER, -65, 10);
            outerPier(s * 21, LOWER, -64, 10);
            for (int z : new int[]{-63, -54, -45}) outerPier(23 * s, LOWER, z, 11);
            for (int z : new int[]{-59, -49}) arch(s * 23, 10, z, 5, true);
        }
        // Stepped tympanum with a luminous diamond picked out in ochre.
        for (int x = -10; x <= 10; x++) {
            int top = 20 - Math.abs(x) * 3 / 4;
            int base = 7 - Math.max(0, Math.abs(x) - 5);
            box(x, base, -67, x, top, -66, STONE);
            box(x, top, -68, x, top, -65, CAP);
            put(x, top + 1, -67, SLAB);
            put(x, base, -67, CAP);
            put(x, base + 1, -67, GOLD);
            for (int y = 9; y < top; y++) {
                int d = Math.abs(x) + Math.abs(y - 13);
                if (d <= 4) put(x, y, -68, d == 4 ? GOLD : d == 3 ? SHAFT : GLASS);
            }
        }
    }

}

package net.xuwu.aetherreforged;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.xuwu.aetherreforged.worldgen.structure.AercloudDistribution;
import java.util.Set;
import net.xuwu.aetherreforged.worldgen.lunar.DaylightDomeManager;
import net.xuwu.aetherreforged.worldgen.lunar.StarCircuit;
import net.xuwu.aetherreforged.worldgen.lunar.StarTrials;
import net.xuwu.aetherreforged.worldgen.structure.DiamondCityPlan.Tile;

import static net.xuwu.aetherreforged.worldgen.structure.DiamondCityPlan.*;
import static net.xuwu.aetherreforged.worldgen.structure.DiamondCityPlan.Tile.*;

/** Verify the same voxel map used for chunk placement without starting a Minecraft client. */
final class DiamondCityPlanTest {
    private static final int[][] DIR = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private record Cell(int x, int y, int z) {}

    private static boolean clear(Tile tile) {
        return tile == AIR || tile == SKIP;
    }

    private static boolean standable(int x, int y, int z) {
        if (x < MIN_X || x > MAX_X || z < MIN_Z || z > MAX_Z || y < MIN_Y || y + 2 > MAX_Y) return false;
        return switch (INSTANCE.at(x, y, z)) {
            case STONE, LIGHT, TRAPPED_STONE, TRAPPED_LIGHT, SHAFT, CAP, GLASS, GOLD, NORTH, SOUTH ->
                clear(INSTANCE.at(x, y + 1, z)) && clear(INSTANCE.at(x, y + 2, z));
            default -> false;
        };
    }

    private static boolean rises(Tile t, int dz) {
        return (t == NORTH && dz == -1) || (t == SOUTH && dz == 1);
    }

    // Permit level ground and correctly oriented stair treads only. No jumps, flight or drops.
    private static Set<Cell> walkFrom(Cell start, boolean highRouteOnly) {
        Set<Cell> seen = new HashSet<>();
        ArrayDeque<Cell> work = new ArrayDeque<>();
        require(standable(start.x, start.y, start.z), "Invalid landing", start);
        seen.add(start);
        work.add(start);
        while (!work.isEmpty()) {
            Cell from = work.remove();
            for (int[] d : DIR) {
                int x = from.x + d[0], z = from.z + d[1];
                for (int y = from.y - 1; y <= from.y + 1; y++) {
                    if (!standable(x, y, z)) continue;
                    // Block the ceremonial and rear stairs to check the independent high bridges.
                    if (highRouteOnly && z > 29 && y > 12 && y < 28) continue;
                    if (y > from.y && !rises(INSTANCE.at(x, y, z), d[1])) continue;
                    if (y < from.y && !rises(INSTANCE.at(from.x, from.y, from.z), -d[1])) continue;
                    Cell next = new Cell(x, y, z);
                    if (seen.add(next)) work.add(next);
                }
            }
        }
        return seen;
    }

    private static void require(boolean valid, String message, Cell at) {
        if (!valid) throw new AssertionError(message + " " + at);
    }

    private static void checkTrap(Set<Cell> seen, Cell at, boolean flying) {
        require(seen.contains(at), "Trap cannot be reached on foot", at);
        require(!flying || at.y >= 12, "Zephyr below the open terraces", at);
        for (int h = 1; h <= 3; h++)
            require(INSTANCE.at(at.x, at.y + h, at.z) == AIR, "Trap has an obstructed sightline", at);
        // Cover all four offset directions and the fallback. The 4.5-wide Zephyr spawns
        // five blocks up, with half a block of flight clearance on every face.
        int radius = flying ? 6 : 3;
        for (int x = at.x - radius; x <= at.x + radius; x++) {
            for (int z = at.z - radius; z <= at.z + radius; z++) {
                if (!flying) {
                    Tile floor = INSTANCE.at(x, at.y, z);
                    require(standable(x, at.y, z) && floor != NORTH && floor != SOUTH,
                            "Cockatrice lacks solid footing", new Cell(x, at.y, z));
                }
                for (int h = flying ? 4 : 1; h <= (flying ? 10 : 3); h++) {
                    int y = at.y + h;
                    // SKIP leaves underlying terrain in place. Spawn space must be explicit air.
                    require(INSTANCE.at(x, y, z) == AIR, "Obstructed trap spawn", new Cell(x, y, z));
                }
            }
        }
    }

    private static void checkTrials(Set<Cell> seen) {
        for (var p : StarTrials.SPAWNS) {
            Cell at = new Cell(p.getX(),p.getY()-1,p.getZ());
            require(seen.contains(at) && clear(INSTANCE.at(at.x,at.y+3,at.z)), "Guard obstructed", at);
        }
        for (var p : StarCircuit.MIRRORS) {
            Cell at = new Cell(p.getX(),p.getY(),p.getZ());
            boolean near = false;
            for (int[] dir : DIR) near |= seen.contains(new Cell(at.x+dir[0],at.y-1,at.z+dir[1]));
            require(near && INSTANCE.at(at.x,at.y,at.z) == STAR_MIRROR, "Inaccessible mirror", at);
        }
        require(INSTANCE.at(0,14,64)==POOL_ALTAR && seen.contains(new Cell(0,12,61)), "Pool altar", null);
        for (int z : new int[]{-17,-12}) for (int y=-4; y<=18; y++) {
            Tile tile = INSTANCE.at(-66,y,z);
            require(clear(tile) || tile == GLASS || tile == STAR_MIRROR, "Blocked vertical light shaft", new Cell(-66,y,z));
        }
        for (int x=-65;x<-56;x++) {
            require(clear(INSTANCE.at(x,13,-17)), "Blocked dome-to-gallery ray", new Cell(x,13,-17));
        }
        for (int z=-16;z<-12;z++)
            require(clear(INSTANCE.at(-66,-5,z)), "Blocked lower ray", new Cell(-66,-5,z));
        for (int y=14;y<31;y++)
            require(clear(INSTANCE.at(-56,y,-17)), "Blocked sky source", new Cell(-56,y,-17));
        StarCircuit state = StarCircuit.SEALED;
        require(state.turn(0).equals(state) && !state.open() && state.poolWave()==0, "Premature activation", null);
        state = state.startPool().defeated(3).defeated(4);
        require(state.poolWave()==1 && state.active()==0, "Missing first wave", null);
        state = state.defeated(5).defeated(6).defeated(7).defeated(8);
        require(state.poolWave()==2 && state.active()==0, "Premature second wave clear", null);
        state = state.defeated(9).defeated(2).defeated(1).defeated(0);
        require(state.active()==4 && state.needsPower(), "Sentinel bypassed furnace puzzle", null);
        require(new HashSet<>(StarCircuit.FURNACES).size()==4, "Expected four separate blast furnaces", null);
        for (BlockPos f : StarCircuit.FURNACES) {
            require(INSTANCE.at(f.getX(), f.getY(), f.getZ()) == FORGE, "Missing furnace", new Cell(f.getX(), f.getY(), f.getZ()));
        }
        state = state.checkFurnaces(BlockPos.ZERO, p -> true);
        require(state.active()==6 && !state.open(), "East and pool alone unlocked rift", null);
        for (int i=0; i<4; i++) {
            for (int j=0; j<4 && state.linked()==i; j++) state=state.turn(i);
            require(state.linked()==i+1, "Broken reflection "+i, null);
            var end = i==3 ? StarCircuit.MIRRORS.get(i).above(23) : StarCircuit.MIRRORS.get(i+1);
            var p = StarCircuit.MIRRORS.get(i);
            for (int n=0; n<32 && !p.equals(end); n++) p=p.relative(state.exit(i));
            require(p.equals(end), "Mirror points away from next station", null);
        }
        require(state.open() && state.turn(1).open(), "Solved lock regressed", null);
    }

    private static JsonObject json(Path assets, String path) throws IOException {
        return JsonParser.parseString(Files.readString(assets.resolve(path + ".json"))).getAsJsonObject();
    }

    private static void checkTrapAssets(Path assets, String stone) throws IOException {
        String trap = "trapped_" + stone;
        String model = "aether_reforged:block/" + trap;
        var variants = json(assets, "blockstates/" + trap).getAsJsonObject("variants");
        var block = json(assets, "models/block/" + trap);
        var item = json(assets, "models/item/" + trap);
        require(model.equals(variants.getAsJsonObject("").get("model").getAsString())
                        && model.equals(item.get("parent").getAsString())
                        && "minecraft:block/cube_all".equals(block.get("parent").getAsString())
                        && model.equals(block.getAsJsonObject("textures").get("all").getAsString()),
                "Disconnected trap model " + trap, null);
        for (var locale : new String[]{"zh_cn", "en_us"}) {
            var lang = json(assets, "lang/" + locale);
            var key = "block.aether_reforged.";
            String text = lang.get(key + trap).getAsString();
            require(!text.isBlank() && !text.equals(lang.get(key + stone).getAsString()),
                    "Missing distinct trap name " + locale + " " + trap, null);
        }
        try (var plain = Files.newInputStream(assets.resolve("textures/block/" + stone + ".png"));
             var dim = Files.newInputStream(assets.resolve("textures/block/" + trap + ".png"))) {
            var original = ImageIO.read(plain);
            var variant = ImageIO.read(dim);
            require(variant != null && variant.getWidth() == 16 && variant.getHeight() == 16,
                    "Invalid trap texture " + trap, null);
            int before = 0, after = 0;
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                int a = original.getRGB(x, y), b = variant.getRGB(x, y);
                require((a >>> 24) == (b >>> 24), "Trap opacity changed " + trap, null);
                for (int shift = 0; shift <= 16; shift += 8) {
                    before += (a >>> shift) & 255;
                    after += (b >>> shift) & 255;
                }
            }
            require(after > before * .80 && after < before * .98, "Trap should be subtly darker " + trap, null);
        }
    }

    private static void checkAercloudDistribution() {
        Set<BlockPos> points = new LinkedHashSet<>();
        var expected = new LinkedHashMap<ChunkPos, Set<BlockPos>>();
        var actual = new LinkedHashMap<ChunkPos, Set<BlockPos>>();
        for (int x = -34; x <= 34; x++) {
            for (int z = -31; z <= 32; z++) {
                BlockPos pos = new BlockPos(x, 80 + (x * z & 3), z);
                if ((x + z) % 5 == 0) continue;
                points.add(pos);
                expected.computeIfAbsent(new ChunkPos(pos), key -> new HashSet<>());
                actual.computeIfAbsent(new ChunkPos(pos), key -> new HashSet<>());
            }
        }
        expected.forEach((chunk, bucket) -> {
            var copy = new LinkedHashSet<>(points);
            copy.removeIf(pos -> !new ChunkPos(pos).equals(chunk));
            bucket.addAll(copy);
        });
        AercloudDistribution.distribute(actual, points);
        if (!List.copyOf(expected.keySet()).equals(List.copyOf(actual.keySet()))) {
            throw new AssertionError("Cloud piece order changed");
        }
        expected.forEach((chunk, bucket) -> {
            if (!List.copyOf(bucket).equals(List.copyOf(actual.get(chunk)))) {
                throw new AssertionError("Cloud block order changed in " + chunk);
            }
        });
        System.out.println("Cloud partition visits " + points.size() + " / " + (points.size() * actual.size()));
    }

    static void verify() throws IOException {
        checkAercloudDistribution();
        try (var jar = FileSystems.newFileSystem(Path.of(System.getProperty("reforged.testJar")))) {
            var assets = jar.getPath("/assets/aether_reforged");
            checkTrapAssets(assets, "astral_diamond_stone");
            checkTrapAssets(assets, "light_astral_diamond_stone");
        }
        Cell entrance = new Cell(0, -6, -78);
        Cell altar = new Cell(RIFT_X, RIFT_Y - 2, RIFT_Z - 4);
        Set<Cell> seen = walkFrom(entrance, false);
        require(walkFrom(entrance, true).contains(altar), "High route does not reach altar", altar);
        for (Cell c : new Cell[]{new Cell(0, -6, -23), new Cell(0, 12, -50), new Cell(0, 12, 21),
                new Cell(-22, 28, -5), new Cell(22, 28, -5), new Cell(0, 28, -28),
                new Cell(15, 28, 34), new Cell(-15, 28, 34), new Cell(0, 12, 58), new Cell(0, 28, 51), altar}) {
            require(seen.contains(c), "Unreachable landmark", c);
        }
        checkTrials(seen);
        net.xuwu.aetherreforged.worldgen.lunar.StarTrialsTest.verify();
        int visited = 0;
        int anchors = 0, chests = 0, stairs = 0, cockatrices = 0, zephyrs = 0;
        for (int z = MIN_Z; z <= MAX_Z; z++) {
            for (int x = MIN_X; x <= MAX_X; x++) {
                int first = INSTANCE.firstY(x, z), last = INSTANCE.lastY(x, z);
                visited += Math.max(0, last - first + 1);
                for (int y = MIN_Y; y <= MAX_Y; y++) {
                    Tile tile = INSTANCE.at(x, y, z);
                    if (tile != SKIP && (y < first || y > last)) {
                        throw new AssertionError("Placement skipped " + tile + " at " + new Cell(x, y, z));
                    }
                    if (clear(tile)) continue;
                    // The outermost corner of each block must lie inside the daytime shield.
                    double dx = Math.abs(x - DaylightDomeManager.DOME_OFFSET_X) + 0.5;
                    double dz = Math.abs(z - DaylightDomeManager.DOME_OFFSET_Z) + 0.5;
                    int dy = y - DaylightDomeManager.DOME_OFFSET_Y;
                    if (!DaylightDomeManager.isInsideDome(dx, dy >= 0 ? dy + 1 : dy, dz)) {
                        throw new AssertionError("Block outside dome " + new Cell(x, y, z));
                    }
                    if (tile == TRAPPED_STONE || tile == TRAPPED_LIGHT) {
                        checkTrap(seen, new Cell(x, y, z), tile == TRAPPED_LIGHT);
                        if (tile == TRAPPED_LIGHT) zephyrs++;
                        else cockatrices++;
                    }
                    if (tile == ANCHOR) {
                        anchors++;
                        require(!clear(INSTANCE.at(x, y + 1, z)), "Exposed dome anchor", new Cell(x, y, z));
                    }
                    if (tile == NORTH || tile == SOUTH) {
                        stairs++;
                        Cell tread = new Cell(x, y, z);
                        require(seen.contains(tread) && clear(INSTANCE.at(x, y + 3, z)), "Blocked stair", tread);
                    }
                    if (tile != CHEST_E && tile != CHEST_W) continue;
                    chests++;
                    Cell chest = new Cell(x, y, z);
                    require(clear(INSTANCE.at(x, y + 1, z)), "Chest lid obstructed", chest);
                    int dir = tile == CHEST_E ? 1 : -1;
                    boolean accessible = seen.contains(new Cell(x + dir, y - 1, z))
                            || (seen.contains(new Cell(x + 2 * dir, y - 2, z)) && clear(INSTANCE.at(x + dir, y, z)));
                    require(accessible, "No access in front of chest", chest);
                }
            }
        }
        int volume = (MAX_Y - MIN_Y + 1) * (MAX_X - MIN_X + 1) * (MAX_Z - MIN_Z + 1);
        if (visited >= volume) throw new AssertionError("No empty volume skipped");
        System.out.println("Diamond placement cells " + visited + " / " + volume);
        require(cockatrices == 16 && zephyrs == 6,
                "Unexpected trap layout. Cockatrices " + cockatrices + ", Zephyrs " + zephyrs, null);
        System.out.println("Acropolis traps verified: " + cockatrices + " Cockatrices, " + zephyrs + " Zephyrs");
        // Gate, atrium, four wing staircases, high cloister, ceremonial and rear flights.
        int expectedStairs = 2 * 18 * 5 + 2 * 18 * 7 + 4 * 18 * 3 + 2 * 16 * 5 + 16 * 13 + 2 * 16 * 5;
        require(anchors == 5 && chests == 17 && stairs == expectedStairs, "Layout incomplete. Anchors " + anchors
                + ", loot chests " + chests + ", stair blocks " + stairs, null);
        require(INSTANCE.at(RIFT_X, RIFT_Y, RIFT_Z) == RIFT_BASE
                && INSTANCE.at(RIFT_X, RIFT_Y + 1, RIFT_Z) == RIFT_MIDDLE
                && INSTANCE.at(RIFT_X, RIFT_Y + 2, RIFT_Z) == RIFT_TOP, "Rift incomplete", null);
    }
}

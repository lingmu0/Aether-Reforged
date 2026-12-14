package net.xuwu.aetherreforged.worldgen.structure;

import com.aetherteam.aether.block.AetherBlocks;
import com.aetherteam.aether.entity.AetherEntityTypes;
import com.aetherteam.aether.entity.monster.dungeon.Sentry;
import com.aetherteam.aether.loot.AetherLoot;
import com.aetherteam.aether.world.structure.BronzeDungeonStructure;
import com.aetherteam.aether.world.structurepiece.bronzedungeon.BronzeDungeonPiece;
import com.aetherteam.aether.world.structurepiece.bronzedungeon.BronzeDungeonRoom;
import com.aetherteam.aether.world.structurepiece.bronzedungeon.BronzeDungeonSurfaceRuins;
import com.aetherteam.aether.world.structurepiece.bronzedungeon.BronzeProcessorSettings;
import com.aetherteam.aether.world.structurepiece.bronzedungeon.BronzeTunnel;
import com.aetherteam.nitrogen.entity.BossRoomTracker;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.entity.slider.LittleSliderEntity;
import net.xuwu.aetherreforged.entity.slider.RemasteredSliderEntity;
import net.xuwu.aetherreforged.entity.slider.SliderWallMuralEntity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Remastered Bronze Dungeon ("Bronze Sanctum") replacing aether:bronze_dungeon:
 * - Expands vanilla Bronze Dungeon rooms (chest_room, lobby, square_tunnel, entrance, end_corridor, surface ruins)
 *   into a sprawling TWO-STORY 3D LABYRINTH connected by carved-stone spiral stairwells.
 * - Replaces ONLY the Boss Room with the 1:1 BossRush Legendary Slider Arena (44x29x44) with flush
 *   Locked Carved Stone ceiling, 35 phase-reactive spiral wall murals, and unobstructed East Treasure Vault.
 * - Keeps ONLY the cliffside entrance mouth exposed to open sky while organically encasing every underground
 *   room, corridor, lower level, and the entire Boss Room inside natural Aether Holystone / Grass island terrain!
 */
public class BronzeSanctumStructure extends Structure {
    public static final MapCodec<BronzeSanctumStructure> CODEC = RecordCodecBuilder.mapCodec(builder -> builder.group(
            settingsCodec(builder),
            Codec.INT.fieldOf("maxrooms").forGetter(s -> s.maxRooms),
            Codec.INT.fieldOf("aboveBottom").forGetter(s -> s.aboveBottom),
            Codec.INT.fieldOf("belowTop").forGetter(s -> s.belowTop),
            BronzeProcessorSettings.CODEC.fieldOf("processor_settings").forGetter(s -> s.processors)
    ).apply(builder, BronzeSanctumStructure::new));

    public static final ResourceLocation ARENA_TEMPLATE =
            ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "bronze_sanctum_arena");

    private final int maxRooms;
    private final int aboveBottom;
    private final int belowTop;
    private final BronzeProcessorSettings processors;
    private final BronzeDungeonStructure vanillaDelegate;

    public BronzeSanctumStructure(StructureSettings settings, int maxRooms, int aboveBottom, int belowTop,
                                  BronzeProcessorSettings processors) {
        super(settings);
        this.maxRooms = maxRooms;
        this.aboveBottom = aboveBottom;
        this.belowTop = belowTop;
        this.processors = processors;
        this.vanillaDelegate = new BronzeDungeonStructure(settings, maxRooms, aboveBottom, belowTop, processors);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        Optional<GenerationStub> vanillaStub = this.vanillaDelegate.findGenerationPoint(context);
        if (vanillaStub.isEmpty()) {
            return Optional.empty();
        }
        BlockPos startPos = vanillaStub.get().position();
        return Optional.of(new GenerationStub(startPos, builder -> generateTwoStoryLabyrinth(builder, context, startPos)));
    }

    private void generateTwoStoryLabyrinth(StructurePiecesBuilder outBuilder, GenerationContext context, BlockPos startPos) {
        RandomSource rng = context.random();
        StructureTemplateManager manager = context.structureTemplateManager();

        // Pick cardinal direction that reaches an open island cliffside quickest so the entrance is clearly exposed!
        Direction doorDir = chooseBestCliffDirection(context, startPos, rng);
        Rotation arenaRot = rotationForDoorDirection(doorDir);

        // Anchor BossRush Arena comfortably inside the island body so natural meadows stay mostly undisturbed
        // while the upper-floor cliffside entrance still opens cleanly onto an island cliff face.
        int anchorY = computeAnchorY(startPos);
        BlockPos templatePos = new BlockPos(startPos.getX(), anchorY, startPos.getZ());

        // --- 1. Build 2-Story 3x3 Grid Labyrinth Topology (gx in 0..2 outward along -tx, gz in -1..+1) ---
        // Lower floor (f=0, ty=10..17): Boss Antechamber at (0,0) + 6..7 rooms + branching loops
        // Upper floor (f=1, ty=20..31): Exposed Cliff Entrance at (2, entryGz) + 6..7 rooms + branching loops
        // 2 Carved-Stone Spiral Stairwells linking f=0 <-> f=1 on gx >= 1
        boolean[][] lowerActive = new boolean[3][3];
        boolean[][] upperActive = new boolean[3][3];
        int entryGzIdx = rng.nextInt(3); // 0->gz=-1, 1->gz=0, 2->gz=+1

        // Always activate key anchors + 2 distinct stairwells on gx in {1, 2}
        lowerActive[0][1] = true; // (gx=0, gz=0) connects straight into Boss Room!
        upperActive[2][entryGzIdx] = true; // (gx=2, entryGz) connects straight to Exposed Cliffside Entrance!

        List<int[]> stairCandidates = new ArrayList<>();
        for (int gx = 1; gx <= 2; gx++) {
            for (int gz = 0; gz < 3; gz++) {
                if (!(gx == 2 && gz == entryGzIdx)) {
                    stairCandidates.add(new int[]{gx, gz});
                }
            }
        }
        Collections.shuffle(stairCandidates, new java.util.Random(rng.nextLong()));
        int[] stairA = stairCandidates.get(0);
        int[] stairB = stairCandidates.get(1);
        Set<Integer> stairKeys = Set.of(stairA[0] * 3 + stairA[1], stairB[0] * 3 + stairB[1]);

        for (int[] st : List.of(stairA, stairB)) {
            lowerActive[st[0]][st[1]] = true;
            upperActive[st[0]][st[1]] = true;
        }

        // Fill 7..8 rooms per floor (ensure connected graph by activating intermediate cells if needed)
        populateConnectedFloor(lowerActive, 7 + rng.nextInt(2), rng);
        populateConnectedFloor(upperActive, 7 + rng.nextInt(2), rng);

        // Build spanning-tree + 2 loop edges per floor so maze has real branching paths & dead ends!
        List<int[]> lowerEdges = buildMazeEdges(lowerActive, 0, 1, 2, rng);
        List<int[]> upperEdges = buildMazeEdges(upperActive, 2, entryGzIdx, 2, rng);

        // --- 2. Extend Exposed Cliffside Entrance Tunnel from Upper Entry Room (gx=2, entryGz) outward along -tx ---
        int entryTx0 = cellTx0(2); // -48
        int entryTz0 = cellTz0(entryGzIdx);
        int tunnelY = 20;
        int corridorSegments = 2;
        int maxSegments = 20;
        for (int seg = 2; seg <= maxSegments; seg++) {
            int checkTx = entryTx0 - seg * 5 - 1;
            BlockPos mouthWorld = toWorldBlock(templatePos, arenaRot, checkTx, tunnelY + 2, entryTz0 + 5);
            if (isOpenAirColumn(context, mouthWorld.getX(), mouthWorld.getZ(), mouthWorld.getY(), mouthWorld.getY() + 4)) {
                corridorSegments = Math.min(maxSegments, seg + 1); // jut cleanly out of cliff face!
                break;
            }
            corridorSegments = seg;
        }
        int exposedMouthTx = entryTx0 - corridorSegments * 5; // outermost X of entrance corridor

        // --- 3. Collect Pieces & Underground Boxes to Encase in Natural Aether Island Terrain ---
        List<StructurePiece> roomPieces = new ArrayList<>();
        List<StructurePiece> tunnelPieces = new ArrayList<>();
        List<BoundingBox> boxesToCover = new ArrayList<>();
        List<BlockPos> normalGuardSpots = new ArrayList<>();
        List<BlockPos> eliteGuardSpots = new ArrayList<>();

        // Boss Room + Armor Jacket + East Treasure Vault box (100% covered in natural Holystone / Aether Grass!)
        BoundingBox bossAndVaultBox = computeWorldBox(templatePos, arenaRot, -1, -1, -1, 51, 29, 44);
        boxesToCover.add(bossAndVaultBox);

        Rotation tunnelRotZ = arenaRot;
        Rotation tunnelRotX = arenaRot.getRotated(Rotation.CLOCKWISE_90);

        // Add Lower & Upper Floor Rooms + Spiral Stairwells + Little Slider Guardian Positions
        for (int gx = 0; gx < 3; gx++) {
            for (int gzi = 0; gzi < 3; gzi++) {
                int key = gx * 3 + gzi;
                int tx0 = cellTx0(gx);
                int tz0 = cellTz0(gzi);

                if (stairKeys.contains(key)) {
                    // 12x18x12 Carved-Stone Spiral Stairwell linking Lower (ty=10) & Upper (ty=20)
                    StairwellPiece stair = new StairwellPiece(templatePos, arenaRot, tx0, 10, tz0);
                    roomPieces.add(stair);
                    boxesToCover.add(stair.getBoundingBox());
                    continue;
                }

                if (lowerActive[gx][gzi]) {
                    BoundingBox wb = computeWorldBox(templatePos, arenaRot, tx0, 10, tz0, tx0 + 11, 17, tz0 + 11);
                    Rotation rRot = Rotation.values()[rng.nextInt(4)];
                    BronzeDungeonPiece room = placeVanillaPieceAtMinCorner(
                            manager, "chest_room", rRot, this.processors.roomSettings(), false,
                            new BlockPos(wb.minX(), wb.minY(), wb.minZ()));
                    roomPieces.add(room);
                    boxesToCover.add(room.getBoundingBox());

                    // Boss Antechamber (gx=0, gz=0) guarded by 2 elite crimson Little Sliders; other lower rooms get 1-2 guardians!
                    if (gx == 0 && gzi == 1) {
                        eliteGuardSpots.add(toWorldBlock(templatePos, arenaRot, tx0 + 4, 11, tz0 + 4));
                        eliteGuardSpots.add(toWorldBlock(templatePos, arenaRot, tx0 + 7, 11, tz0 + 7));
                    } else {
                        normalGuardSpots.add(toWorldBlock(templatePos, arenaRot, tx0 + 4, 11, tz0 + 4));
                        if (rng.nextFloat() < 0.65F) {
                            normalGuardSpots.add(toWorldBlock(templatePos, arenaRot, tx0 + 7, 11, tz0 + 7));
                        }
                    }
                }

                if (upperActive[gx][gzi]) {
                    // Mix vaulted 12x12x12 lobbies & 12x8x12 chest_rooms on Upper Floor for grand vertical variety!
                    boolean isLobby = (gx == 2 && gzi == entryGzIdx) || rng.nextFloat() < 0.42F;
                    String roomName = isLobby ? "lobby" : "chest_room";
                    int topTy = isLobby ? 31 : 27;
                    BoundingBox wb = computeWorldBox(templatePos, arenaRot, tx0, 20, tz0, tx0 + 11, topTy, tz0 + 11);
                    Rotation rRot = Rotation.values()[rng.nextInt(4)];
                    BronzeDungeonPiece room = placeVanillaPieceAtMinCorner(
                            manager, roomName, rRot, this.processors.roomSettings(), false,
                            new BlockPos(wb.minX(), wb.minY(), wb.minZ()));
                    roomPieces.add(room);
                    boxesToCover.add(room.getBoundingBox());

                    // Populate upper floor rooms with patrolling Little Slider minions!
                    normalGuardSpots.add(toWorldBlock(templatePos, arenaRot, tx0 + 4, 21, tz0 + 7));
                    if (isLobby || rng.nextFloat() < 0.55F) {
                        normalGuardSpots.add(toWorldBlock(templatePos, arenaRot, tx0 + 7, 21, tz0 + 4));
                    }
                }
            }
        }

        // Boss Room <-> Lower Entry Hub (0,0) connecting square_tunnel (tx=-5..0, ty=10..15, tz=19..24)
        {
            BoundingBox tb = computeWorldBox(templatePos, arenaRot, -5, 10, 19, 0, 15, 24);
            BronzeDungeonPiece bossTunnel = placeVanillaPieceAtMinCorner(
                    manager, "square_tunnel", tunnelRotX, this.processors.roomSettings(), true,
                    new BlockPos(tb.minX(), tb.minY(), tb.minZ()));
            tunnelPieces.add(bossTunnel);
            boxesToCover.add(bossTunnel.getBoundingBox());
        }

        // Lower Floor connecting tunnels (punching 4x4 passages cleanly through adjacent 12x12 walls!)
        addFloorTunnels(lowerEdges, 10, templatePos, arenaRot, tunnelRotX, tunnelRotZ, manager, tunnelPieces, boxesToCover);
        // Upper Floor connecting tunnels
        addFloorTunnels(upperEdges, 20, templatePos, arenaRot, tunnelRotX, tunnelRotZ, manager, tunnelPieces, boxesToCover);

        // Exposed Cliffside Entrance: `entrance` (6x8x1) at entryTx0 + `end_corridor` (6x8x5) segments outward!
        {
            BoundingBox eb = computeWorldBox(templatePos, arenaRot, entryTx0, 20, entryTz0 + 3, entryTx0, 27, entryTz0 + 8);
            BronzeDungeonPiece entPiece = placeVanillaPieceAtMinCorner(
                    manager, "entrance", tunnelRotX, this.processors.roomSettings(), false,
                    new BlockPos(eb.minX(), eb.minY(), eb.minZ()));
            tunnelPieces.add(entPiece);
            boxesToCover.add(entPiece.getBoundingBox());

            for (int seg = 0; seg < corridorSegments; seg++) {
                int segMaxX = entryTx0 - 1 - seg * 5;
                int segMinX = segMaxX - 4;
                BoundingBox cb = computeWorldBox(templatePos, arenaRot, segMinX, 20, entryTz0 + 3, segMaxX, 27, entryTz0 + 8);
                BronzeDungeonPiece corr = placeVanillaPieceAtMinCorner(
                        manager, "end_corridor", tunnelRotX, this.processors.tunnelSettings(), true,
                        new BlockPos(cb.minX(), cb.minY(), cb.minZ()));
                tunnelPieces.add(corr);
                // Cover buried segments in terrain, leaving the outermost exposed mouth strictly uncovered!
                if (seg < corridorSegments - 1) {
                    boxesToCover.add(corr.getBoundingBox());
                }
            }
        }

        // Exposed entrance clearance box: keeps the outermost 6 blocks of entrance + 10 blocks outside 100% OPEN AIR (y>=20)!
        BoundingBox exposedClearBox = computeWorldBox(
                templatePos, arenaRot,
                exposedMouthTx - 10, 20, entryTz0 + 1,
                exposedMouthTx + 6, 34, entryTz0 + 10);

        // Surface ruins framing the exposed entrance mouth!
        BoundingBox ruinsBox = computeWorldBox(
                templatePos, arenaRot,
                exposedMouthTx - 3, 20, entryTz0 + 2,
                exposedMouthTx + 4, 28, entryTz0 + 9);
        BronzeDungeonSurfaceRuins surfaceRuins = new BronzeDungeonSurfaceRuins(ruinsBox);

        // --- 4. Assemble StructurePiecesBuilder in STRICT CARVING ORDER ---
        // (1) TerrainShellPiece FIRST -> builds organic Holystone/Grass island + Aether flora covering everything EXCEPT exposed mouth!
        // (2) Maze rooms & Stairwells SECOND -> carve interiors out of island rock
        // (3) Tunnels & Entrance Corridor THIRD -> punch 4x4 doorways between rooms & out the cliffside
        // (4) GuardiansPiece FOURTH -> populates carved maze rooms with patrolling Little Slider minions!
        // (5) Surface Ruins FIFTH -> weathered Aether stone ruins framing the exposed entrance
        // (6) 1:1 BossRush Slider Arena LAST -> guarantees untouched Boss Hall, 35 murals & Treasure Vault!
        outBuilder.addPiece(new TerrainShellPiece(boxesToCover, exposedClearBox, rng.nextLong()));
        roomPieces.forEach(outBuilder::addPiece);
        tunnelPieces.forEach(outBuilder::addPiece);
        if (!normalGuardSpots.isEmpty() || !eliteGuardSpots.isEmpty()) {
            outBuilder.addPiece(new GuardiansPiece(normalGuardSpots, eliteGuardSpots));
        }
        outBuilder.addPiece(surfaceRuins);
        outBuilder.addPiece(new Piece(templatePos, arenaRot));
    }

    private static int cellTx0(int gx) {
        return -16 - gx * 16;
    }

    private static int cellTz0(int gzIdx) {
        return 16 + (gzIdx - 1) * 16; // gzIdx 0->0, 1->16, 2->32
    }

    private void addFloorTunnels(List<int[]> edges, int ty0, BlockPos templatePos, Rotation arenaRot,
                                 Rotation tunnelRotX, Rotation tunnelRotZ, StructureTemplateManager manager,
                                 List<StructurePiece> tunnelPieces, List<BoundingBox> boxesToCover) {
        for (int[] e : edges) {
            int gx1 = e[0], gz1 = e[1], gx2 = e[2], gz2 = e[3];
            BoundingBox tb;
            Rotation tRot;
            if (gx1 != gx2) {
                // Connected along X (gxMin <-> gxMin+1); overlap walls at tx0(gxMin) and tx0(gxMin)-5
                int gxMin = Math.min(gx1, gx2);
                int txMax = cellTx0(gxMin);
                int txMin = txMax - 5;
                int tz0 = cellTz0(gz1);
                tb = computeWorldBox(templatePos, arenaRot, txMin, ty0, tz0 + 3, txMax, ty0 + 5, tz0 + 8);
                tRot = tunnelRotX;
            } else {
                // Connected along Z (gzMin <-> gzMin+1); overlap walls at tz0(gzMin)+11 and tz0(gzMin)+16
                int gzMin = Math.min(gz1, gz2);
                int tzMin = cellTz0(gzMin) + 11;
                int tzMax = tzMin + 5;
                int tx0 = cellTx0(gx1);
                tb = computeWorldBox(templatePos, arenaRot, tx0 + 3, ty0, tzMin, tx0 + 8, ty0 + 5, tzMax);
                tRot = tunnelRotZ;
            }
            BronzeDungeonPiece tunnel = placeVanillaPieceAtMinCorner(
                    manager, "square_tunnel", tRot, this.processors.roomSettings(), true,
                    new BlockPos(tb.minX(), tb.minY(), tb.minZ()));
            tunnelPieces.add(tunnel);
            boxesToCover.add(tunnel.getBoundingBox());
        }
    }

    private static void populateConnectedFloor(boolean[][] grid, int targetCount, RandomSource rng) {
        // Connect all currently active seed cells via shortest Manhattan corridors first
        List<int[]> seeds = new ArrayList<>();
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                if (grid[x][z]) seeds.add(new int[]{x, z});
            }
        }
        for (int i = 1; i < seeds.size(); i++) {
            int cx = seeds.get(0)[0], cz = seeds.get(0)[1];
            int tx = seeds.get(i)[0], tz = seeds.get(i)[1];
            while (cx != tx) {
                cx += Integer.compare(tx, cx);
                grid[cx][cz] = true;
            }
            while (cz != tz) {
                cz += Integer.compare(tz, cz);
                grid[cx][cz] = true;
            }
        }
        // Grow additional maze branches adjacent to existing active rooms up to targetCount
        int count = countActive(grid);
        int safety = 40;
        while (count < targetCount && safety-- > 0) {
            List<int[]> frontier = new ArrayList<>();
            for (int x = 0; x < 3; x++) {
                for (int z = 0; z < 3; z++) {
                    if (!grid[x][z] && hasActiveNeighbor(grid, x, z)) {
                        frontier.add(new int[]{x, z});
                    }
                }
            }
            if (frontier.isEmpty()) break;
            int[] pick = frontier.get(rng.nextInt(frontier.size()));
            grid[pick[0]][pick[1]] = true;
            count++;
        }
    }

    private static int countActive(boolean[][] g) {
        int c = 0;
        for (boolean[] row : g) for (boolean b : row) if (b) c++;
        return c;
    }

    private static boolean hasActiveNeighbor(boolean[][] g, int x, int z) {
        return (x > 0 && g[x - 1][z]) || (x < 2 && g[x + 1][z])
                || (z > 0 && g[x][z - 1]) || (z < 2 && g[x][z + 1]);
    }

    private static List<int[]> buildMazeEdges(boolean[][] active, int startX, int startZ, int extraLoops, RandomSource rng) {
        List<int[]> edges = new ArrayList<>();
        boolean[][] visited = new boolean[3][3];
        Set<String> edgeKeys = new HashSet<>();
        Deque<int[]> stack = new ArrayDeque<>();
        visited[startX][startZ] = true;
        stack.push(new int[]{startX, startZ});
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

        while (!stack.isEmpty()) {
            int[] cur = stack.peek();
            List<int[]> nexts = new ArrayList<>();
            for (int[] d : dirs) {
                int nx = cur[0] + d[0], nz = cur[1] + d[1];
                if (nx >= 0 && nx < 3 && nz >= 0 && nz < 3 && active[nx][nz] && !visited[nx][nz]) {
                    nexts.add(new int[]{nx, nz});
                }
            }
            if (nexts.isEmpty()) {
                stack.pop();
            } else {
                int[] nxt = nexts.get(rng.nextInt(nexts.size()));
                visited[nxt[0]][nxt[1]] = true;
                String ek = edgeKey(cur[0], cur[1], nxt[0], nxt[1]);
                if (edgeKeys.add(ek)) {
                    edges.add(new int[]{cur[0], cur[1], nxt[0], nxt[1]});
                }
                stack.push(nxt);
            }
        }

        // Add optional loop passages so the labyrinth has cyclic routes & choices
        List<int[]> candidates = new ArrayList<>();
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                if (!active[x][z]) continue;
                if (x + 1 < 3 && active[x + 1][z] && !edgeKeys.contains(edgeKey(x, z, x + 1, z))) {
                    candidates.add(new int[]{x, z, x + 1, z});
                }
                if (z + 1 < 3 && active[x][z + 1] && !edgeKeys.contains(edgeKey(x, z, x, z + 1))) {
                    candidates.add(new int[]{x, z, x, z + 1});
                }
            }
        }
        Collections.shuffle(candidates, new java.util.Random(rng.nextLong()));
        for (int i = 0; i < Math.min(extraLoops, candidates.size()); i++) {
            edges.add(candidates.get(i));
        }
        return edges;
    }

    private static String edgeKey(int x1, int z1, int x2, int z2) {
        if (x1 < x2 || (x1 == x2 && z1 < z2)) return x1 + "," + z1 + "-" + x2 + "," + z2;
        return x2 + "," + z2 + "-" + x1 + "," + z1;
    }

    private static int computeAnchorY(BlockPos startPos) {
        return Math.max(20, startPos.getY() - 12);
    }

    private static Direction chooseBestCliffDirection(GenerationContext ctx, BlockPos startPos, RandomSource rng) {
        Direction[] dirs = {Direction.WEST, Direction.NORTH, Direction.EAST, Direction.SOUTH};
        Direction bestDir = dirs[rng.nextInt(dirs.length)];
        int bestDist = Integer.MAX_VALUE;
        int checkY = computeAnchorY(startPos) + 22;
        for (Direction d : dirs) {
            for (int dist = 48; dist <= 110; dist += 8) {
                int wx = startPos.getX() + d.getStepX() * dist;
                int wz = startPos.getZ() + d.getStepZ() * dist;
                if (isOpenAirColumn(ctx, wx, wz, checkY, checkY + 4)) {
                    if (dist < bestDist) {
                        bestDist = dist;
                        bestDir = d;
                    }
                    break;
                }
            }
        }
        return bestDir;
    }

    private static boolean isOpenAirColumn(GenerationContext ctx, int wx, int wz, int yMin, int yMax) {
        NoiseColumn col = ctx.chunkGenerator().getBaseColumn(wx, wz, ctx.heightAccessor(), ctx.randomState());
        for (int y = yMin; y <= yMax; y++) {
            if (!col.getBlock(y).isAir()) {
                return false;
            }
        }
        return true;
    }

    private static BronzeDungeonPiece placeVanillaPieceAtMinCorner(
            StructureTemplateManager manager, String name, Rotation rot,
            Holder<StructureProcessorList> processors, boolean isTunnel, BlockPos desiredMinCorner) {
        BronzeDungeonPiece probe = isTunnel
                ? new BronzeTunnel(manager, name, BlockPos.ZERO, rot, processors)
                : new BronzeDungeonRoom(manager, name, BlockPos.ZERO, rot, processors);
        BoundingBox bb = probe.getBoundingBox();
        BlockPos origin = new BlockPos(
                desiredMinCorner.getX() - bb.minX(),
                desiredMinCorner.getY() - bb.minY(),
                desiredMinCorner.getZ() - bb.minZ());
        return isTunnel
                ? new BronzeTunnel(manager, name, origin, rot, processors)
                : new BronzeDungeonRoom(manager, name, origin, rot, processors);
    }

    private static Rotation rotationForDoorDirection(Direction doorDir) {
        return switch (doorDir) {
            case WEST -> Rotation.NONE;
            case NORTH -> Rotation.CLOCKWISE_90;
            case EAST -> Rotation.CLOCKWISE_180;
            case SOUTH -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    private static BlockPos toWorldBlock(BlockPos templatePos, Rotation rot, int tx, int ty, int tz) {
        return templatePos.offset(StructureTemplate.transform(new BlockPos(tx, ty, tz), Mirror.NONE, rot, BlockPos.ZERO));
    }

    private static Vec3 toWorldContinuous(BlockPos templatePos, Rotation rot, double lx, double ly, double lz) {
        return switch (rot) {
            case NONE -> new Vec3(templatePos.getX() + lx, templatePos.getY() + ly, templatePos.getZ() + lz);
            case CLOCKWISE_90 -> new Vec3(templatePos.getX() + 1.0 - lz, templatePos.getY() + ly, templatePos.getZ() + lx);
            case CLOCKWISE_180 -> new Vec3(templatePos.getX() + 1.0 - lx, templatePos.getY() + ly, templatePos.getZ() + 1.0 - lz);
            case COUNTERCLOCKWISE_90 -> new Vec3(templatePos.getX() + lz, templatePos.getY() + ly, templatePos.getZ() + 1.0 - lx);
        };
    }

    private static float rotationDegrees(Rotation rot) {
        return switch (rot) {
            case NONE -> 0.0F;
            case CLOCKWISE_90 -> 90.0F;
            case CLOCKWISE_180 -> 180.0F;
            case COUNTERCLOCKWISE_90 -> 270.0F;
        };
    }

    private static BoundingBox computeWorldBox(BlockPos templatePos, Rotation rot,
                                               int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        BlockPos a = toWorldBlock(templatePos, rot, minX, minY, minZ);
        BlockPos b = toWorldBlock(templatePos, rot, maxX, maxY, maxZ);
        return BoundingBox.fromCorners(new Vec3i(a.getX(), a.getY(), a.getZ()), new Vec3i(b.getX(), b.getY(), b.getZ()));
    }

    @Override
    public StructureType<?> type() {
        return ModRegistries.BRONZE_SANCTUM_STRUCTURE.get();
    }

    // =========================================================================
    // 1. ORGANIC AETHER ISLAND TERRAIN SHELL (Covers all underground rooms & Boss Room, leaves Entrance exposed!)
    // =========================================================================
    public static final class TerrainShellPiece extends StructurePiece {
        private final List<BoundingBox> coveredBoxes;
        private final BoundingBox exposedClearBox;
        private final long noiseSeed;

        public TerrainShellPiece(List<BoundingBox> coveredBoxes, BoundingBox exposedClearBox, long noiseSeed) {
            super(ModRegistries.BRONZE_TERRAIN_SHELL_PIECE.get(), 0, expandUnion(coveredBoxes));
            this.coveredBoxes = new ArrayList<>(coveredBoxes);
            this.exposedClearBox = exposedClearBox;
            this.noiseSeed = noiseSeed;
        }

        public TerrainShellPiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
            super(ModRegistries.BRONZE_TERRAIN_SHELL_PIECE.get(), tag);
            this.noiseSeed = tag.getLong("Seed");
            this.exposedClearBox = readBox(tag.getCompound("ClearBox"));
            this.coveredBoxes = new ArrayList<>();
            ListTag list = tag.getList("Covered", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                this.coveredBoxes.add(readBox(list.getCompound(i)));
            }
        }

        private static BoundingBox expandUnion(List<BoundingBox> boxes) {
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
            for (BoundingBox b : boxes) {
                minX = Math.min(minX, b.minX());
                minY = Math.min(minY, b.minY());
                minZ = Math.min(minZ, b.minZ());
                maxX = Math.max(maxX, b.maxX());
                maxY = Math.max(maxY, b.maxY());
                maxZ = Math.max(maxZ, b.maxZ());
            }
            return new BoundingBox(minX - 16, Math.max(4, minY - 18), minZ - 16, maxX + 16, maxY + 8, maxZ + 16);
        }

        private static CompoundTag writeBox(BoundingBox b) {
            CompoundTag t = new CompoundTag();
            t.putInt("x0", b.minX()); t.putInt("y0", b.minY()); t.putInt("z0", b.minZ());
            t.putInt("x1", b.maxX()); t.putInt("y1", b.maxY()); t.putInt("z1", b.maxZ());
            return t;
        }

        private static BoundingBox readBox(CompoundTag t) {
            return new BoundingBox(t.getInt("x0"), t.getInt("y0"), t.getInt("z0"),
                    t.getInt("x1"), t.getInt("y1"), t.getInt("z1"));
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
            tag.putLong("Seed", this.noiseSeed);
            tag.put("ClearBox", writeBox(this.exposedClearBox));
            ListTag list = new ListTag();
            for (BoundingBox b : this.coveredBoxes) {
                list.add(writeBox(b));
            }
            tag.put("Covered", list);
        }

        private static double smoothstep(double t) {
            double c = Math.max(0.0, Math.min(1.0, t));
            return c * c * (3.0 - 2.0 * c);
        }

        private static double lerp(double t, double a, double b) {
            return a + (b - a) * t;
        }

        private static double hash2D(int x, int z, long seed) {
            long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xBF58476D1CE4E5B9L);
            h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
            h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
            h ^= (h >>> 31);
            return ((h >>> 11) * (1.0 / (1L << 53))) * 2.0 - 1.0; // [-1, 1]
        }

        private static double valueNoise2D(double x, double z, long seed) {
            int x0 = (int) Math.floor(x);
            int z0 = (int) Math.floor(z);
            double fx = smoothstep(x - x0);
            double fz = smoothstep(z - z0);
            double n00 = hash2D(x0, z0, seed);
            double n10 = hash2D(x0 + 1, z0, seed);
            double n01 = hash2D(x0, z0 + 1, seed);
            double n11 = hash2D(x0 + 1, z0 + 1, seed);
            return lerp(fz, lerp(fx, n00, n10), lerp(fx, n01, n11));
        }

        private static double fbm2D(double x, double z, long seed) {
            double v = valueNoise2D(x, z, seed) * 0.60;
            v += valueNoise2D(x * 2.13 + 17.3, z * 2.13 - 11.7, seed ^ 0x517CC1B727220A95L) * 0.28;
            v += valueNoise2D(x * 4.27 - 5.1, z * 4.27 + 23.9, seed ^ 0x2545F4914F6CDD1DL) * 0.12;
            return v;
        }

        private static boolean isNaturalAetherGround(BlockState state) {
            return state.is(AetherBlocks.HOLYSTONE.get())
                    || state.is(AetherBlocks.MOSSY_HOLYSTONE.get())
                    || state.is(AetherBlocks.AETHER_DIRT.get())
                    || state.is(AetherBlocks.AETHER_GRASS_BLOCK.get())
                    || state.is(AetherBlocks.QUICKSOIL.get())
                    || state.is(AetherBlocks.ICESTONE.get())
                    || state.is(AetherBlocks.AMBROSIUM_ORE.get())
                    || state.is(AetherBlocks.ZANITE_ORE.get())
                    || state.is(AetherBlocks.GRAVITITE_ORE.get());
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                                RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            int x0 = Math.max(this.boundingBox.minX(), chunkBox.minX());
            int x1 = Math.min(this.boundingBox.maxX(), chunkBox.maxX());
            int z0 = Math.max(this.boundingBox.minZ(), chunkBox.minZ());
            int z1 = Math.min(this.boundingBox.maxZ(), chunkBox.maxZ());
            if (x0 > x1 || z0 > z1) return;

            BlockState holystone = AetherBlocks.HOLYSTONE.get().defaultBlockState();
            BlockState dirt = AetherBlocks.AETHER_DIRT.get().defaultBlockState();
            BlockState grass = AetherBlocks.AETHER_GRASS_BLOCK.get().defaultBlockState();
            BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
            int worldMinY = level.getMinBuildHeight() + 2;
            int worldMaxY = level.getMaxBuildHeight() - 2;
            int scanBot = Math.max(worldMinY, this.boundingBox.minY() - 8);
            int scanTop = Math.min(worldMaxY, this.boundingBox.maxY() + 24);
            List<BlockPos> newGrassTops = new ArrayList<>();
            LongOpenHashSet newlyPlacedHolystone = new LongOpenHashSet();
            // Even at maximum noise the apron extends less than 16 blocks from a room.
            List<BoundingBox> nearby = new ArrayList<>();
            for (BoundingBox b : coveredBoxes) {
                if (b.maxX() >= x0 - 16 && b.minX() <= x1 + 16
                        && b.maxZ() >= z0 - 16 && b.minZ() <= z1 + 16) nearby.add(b);
            }
            if (nearby.isEmpty()) return;
            BoundingBox[] column = new BoundingBox[nearby.size()];
            double[] distances = new double[nearby.size()];
            boolean allInsideChunk = x0 >= chunkPos.getMinBlockX() && x1 <= chunkPos.getMaxBlockX()
                    && z0 >= chunkPos.getMinBlockZ() && z1 <= chunkPos.getMaxBlockZ();
            ChunkAccess chunk = allInsideChunk ? level.getChunk(chunkPos.x, chunkPos.z) : null;

            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    // Multi-octave organic island contour & hill / underside stalactite noise
                    double skirtNoise = fbm2D(x * 0.045, z * 0.045, this.noiseSeed);
                    double hillNoise = fbm2D(x * 0.065 + 41.0, z * 0.065 - 19.0, this.noiseSeed ^ 0x13579BDF2468ACE0L);
                    double cragNoise = fbm2D(x * 0.13 - 27.0, z * 0.13 + 53.0, this.noiseSeed ^ 0xFEDCBA9876543210L);
                    double skirtRadius = 12.0 + skirtNoise * 3.5; // 8.5..15.5 blocks smooth transition apron
                    final double airtightMargin = 2.6;

                    int hits = 0;
                    int localMaxY = Integer.MIN_VALUE;
                    for (BoundingBox b : nearby) {
                        int dx = Math.max(0, Math.max(b.minX() - x, x - b.maxX()));
                        int dz = Math.max(0, Math.max(b.minZ() - z, z - b.maxZ()));
                        if (dx * dx + dz * dz >= skirtRadius * skirtRadius) continue;
                        column[hits] = b;
                        distances[hits++] = Math.hypot(dx, dz);
                        localMaxY = Math.max(localMaxY, b.maxY());
                    }
                    if (hits == 0) continue;

                    // Inspect existing natural Aether island column at (x, z) so we blend seamlessly into it!
                    // Ignore unrelated floating islands hovering far above the dungeon.
                    int natTopY = Integer.MIN_VALUE;
                    int natBotY = Integer.MAX_VALUE;
                    int surfaceY = chunk != null
                            ? chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x & 15, z & 15)
                            : level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                    int colScanTop = Math.min(scanTop, surfaceY);
                    for (int y = colScanTop; y >= scanBot; y--) {
                        mpos.set(x, y, z);
                        BlockState colState = chunk != null ? chunk.getBlockState(mpos) : level.getBlockState(mpos);
                        if (isNaturalAetherGround(colState)) {
                            if (natTopY == Integer.MIN_VALUE) natTopY = y;
                            natBotY = y;
                        }
                    }
                    boolean hasNatural = (natTopY != Integer.MIN_VALUE) && (natBotY <= localMaxY + 6);

                    // Compute smooth, jump-free vertical envelope [envBot, envTop] across every covered room/corridor
                    double envTop = Double.NEGATIVE_INFINITY;
                    double envBot = Double.POSITIVE_INFINITY;
                    boolean insideAirtight = false;

                    for (int j = 0; j < hits; j++) {
                        BoundingBox b = column[j];
                        double d = distances[j];
                        if (d <= airtightMargin) {
                            insideAirtight = true;
                        }
                        double u = Math.min(1.0, (skirtRadius - d) / Math.max(1.0, skirtRadius - airtightMargin));
                        double w = smoothstep(u);

                        // Gentle meadow dome over roof (guaranteed >= +2.2 blocks above room roof)
                        double coreTop = b.maxY() + 3.0 + hillNoise * 1.4;
                        // Authentic Aether inverted-dome / stalactite Holystone keel beneath room
                        double coreBot = b.minY() - (8.5 + Math.abs(cragNoise) * 5.0 + Math.max(0.0, skirtNoise) * 3.0);

                        double bTop;
                        double bBot;
                        if (hasNatural) {
                            // Blend smoothly into existing island surface & underside:
                            // - Never pile mounds on top if natural meadow is already higher than coreTop!
                            // - Slope smoothly down to natTopY across the 9..13-block skirt so there is zero step!
                            double targetTop = Math.max(natTopY, coreTop);
                            bTop = lerp(w, natTopY, targetTop);
                            double targetBot = Math.min(natBotY, coreBot);
                            bBot = lerp(Math.pow(w, 0.85), natBotY, targetBot);
                        } else {
                            // Extending out over open Aether void: broad flat-ish grassy plateau overhanging a tapering Holystone underside
                            double pinchY = b.maxY() - 2.5 + hillNoise * 1.2;
                            bTop = lerp(Math.pow(w, 0.42), pinchY, coreTop);
                            bBot = lerp(Math.pow(w, 0.82), pinchY, coreBot);
                        }

                        if (bTop > envTop) envTop = bTop;
                        if (bBot < envBot) envBot = bBot;
                    }

                    if (envTop == Double.NEGATIVE_INFINITY || envTop <= envBot + 0.35) continue;

                    // Soften cliffside slope cleanly around the exposed entrance clearing box so no blocky notch forms
                    int ecx = x < this.exposedClearBox.minX() ? this.exposedClearBox.minX() - x
                            : (x > this.exposedClearBox.maxX() ? x - this.exposedClearBox.maxX() : 0);
                    int ecz = z < this.exposedClearBox.minZ() ? this.exposedClearBox.minZ() - z
                            : (z > this.exposedClearBox.maxZ() ? z - this.exposedClearBox.maxZ() : 0);
                    double clearDist = Math.hypot(ecx, ecz);
                    if (!insideAirtight && clearDist > 0.0 && clearDist < 5.5) {
                        double tClear = smoothstep(clearDist / 5.5);
                        double entranceLip = this.exposedClearBox.minY() + 1.5;
                        envTop = lerp(tClear, Math.min(envTop, entranceLip), envTop);
                    }

                    int yTop = Math.min(worldMaxY, (int) Math.round(envTop));
                    int yBot = Math.max(worldMinY, (int) Math.round(envBot));
                    if (yTop < yBot) continue;

                    int dirtDepth = 2 + (int) Math.round((hillNoise + 1.0) * 0.85); // natural 2..4 block Aether Dirt subsoil
                    int highestPlaced = Integer.MIN_VALUE;

                    for (int y = yBot; y <= yTop; y++) {
                        // Never block the exposed cliffside entrance archway!
                        if (this.exposedClearBox.isInside(x, y, z)) continue;

                        // Subtle 3D cliff irregularity on outer floating-island rock edges (never breaches airtight jacket)
                        if (!insideAirtight && !hasNatural && y < yTop - 2 && y < yBot + 2) {
                            double edgeRock = valueNoise2D(x * 0.22 + y * 0.31, z * 0.22 - y * 0.27, this.noiseSeed ^ 0x7777L);
                            if (edgeRock < -0.25) continue;
                        }

                        mpos.set(x, y, z);
                        BlockState existing = chunk != null ? chunk.getBlockState(mpos) : level.getBlockState(mpos);
                        if (existing.isAir() || existing.canBeReplaced()) {
                            // Never leave exposed dirt on floating-island undersides: keep bottom >= 2 blocks pure Holystone!
                            BlockState place = (y >= yTop - dirtDepth && y > yBot + 1) ? dirt : holystone;
                            level.setBlock(mpos, place, Block.UPDATE_CLIENTS);
                            if (place == holystone) {
                                newlyPlacedHolystone.add(mpos.asLong());
                            }
                            if (y > highestPlaced) highestPlaced = y;
                        } else if (existing.is(AetherBlocks.AETHER_GRASS_BLOCK.get()) && y < yTop) {
                            // Convert old buried surface grass cleanly into Aether Dirt so no double-grass seam appears!
                            level.setBlock(mpos, dirt, Block.UPDATE_CLIENTS);
                        }
                    }

                    // Dress newly formed sky-exposed surface in natural Aether Grass + Dirt strata!
                    if (highestPlaced > Integer.MIN_VALUE) {
                        mpos.set(x, highestPlaced + 1, z);
                        BlockState above = chunk != null ? chunk.getBlockState(mpos) : level.getBlockState(mpos);
                        if (above.isAir() || above.canBeReplaced()) {
                            mpos.set(x, highestPlaced, z);
                            level.setBlock(mpos, grass, Block.UPDATE_CLIENTS);
                            // Collect open newly created grass surface away from entrance for Aether flora & trees!
                            if (clearDist >= 3.0) {
                                newGrassTops.add(new BlockPos(x, highestPlaced, z));
                            }
                            for (int d = 1; d <= dirtDepth; d++) {
                                int dy = highestPlaced - d;
                                if (dy <= yBot + 1) break;
                                mpos.set(x, dy, z);
                                BlockState sub = chunk != null ? chunk.getBlockState(mpos) : level.getBlockState(mpos);
                                if (sub.is(AetherBlocks.HOLYSTONE.get()) || sub.is(AetherBlocks.AETHER_GRASS_BLOCK.get())) {
                                    level.setBlock(mpos, dirt, Block.UPDATE_CLIENTS);
                                }
                            }
                        }
                    }
                }
            }

            // Dynamically run ALL biome UNDERGROUND_ORES PlacedFeatures (Aether + ANY other mods' BiomeModifiers/datapacks!)
            // filtered strictly to positions inside newlyPlacedHolystone so natural terrain NEVER double-generates ores!
            if (!newlyPlacedHolystone.isEmpty()) {
                populateBiomeUndergroundOres(level, generator, random, chunkPos,
                        (this.boundingBox.minY() + this.boundingBox.maxY()) / 2, newlyPlacedHolystone);
            }

            // Populate newly generated Aether meadow surface with authentic Skyroot/Golden Oak trees,
            // Berry Bushes, White & Purple Flowers, Short/Tall Grass, and occasional Holystone boulders!
            if (!newGrassTops.isEmpty()) {
                decorateSurfaceFlora(level, generator, random, newGrassTops, this.noiseSeed);
            }
        }

        private static void populateBiomeUndergroundOres(WorldGenLevel level, ChunkGenerator generator, RandomSource random,
                                                         ChunkPos chunkPos, int sampleY, LongOpenHashSet newlyPlacedHolystone) {
            // Collect all distinct UNDERGROUND_ORES PlacedFeatures across the chunk's biomes (automatically includes
            // both vanilla Aether ores AND ores injected by any other mods via NeoForge BiomeModifiers or datapacks!)
            int oreStepIdx = GenerationStep.Decoration.UNDERGROUND_ORES.ordinal();
            Set<PlacedFeature> oreFeatures = new LinkedHashSet<>();
            int minX = chunkPos.getMinBlockX();
            int minZ = chunkPos.getMinBlockZ();
            int[][] sampleOffsets = {{8, 8}, {1, 1}, {14, 1}, {1, 14}, {14, 14}};
            for (int[] off : sampleOffsets) {
                Biome biome = level.getBiome(new BlockPos(minX + off[0], sampleY, minZ + off[1])).value();
                List<HolderSet<PlacedFeature>> steps = biome.getGenerationSettings().features();
                if (oreStepIdx < steps.size()) {
                    for (Holder<PlacedFeature> holder : steps.get(oreStepIdx)) {
                        oreFeatures.add(holder.value());
                    }
                }
            }
            if (oreFeatures.isEmpty()) return;

            BlockPos chunkOrigin = new BlockPos(minX, level.getMinBuildHeight(), minZ);
            for (PlacedFeature placed : oreFeatures) {
                try {
                    PlacementContext ctx = new PlacementContext(level, generator, Optional.of(placed));
                    Stream<BlockPos> stream = Stream.of(chunkOrigin);
                    for (PlacementModifier modifier : placed.placement()) {
                        stream = stream.flatMap(p -> modifier.getPositions(ctx, random, p));
                    }
                    ConfiguredFeature<?, ?> configured = placed.feature().value();
                    stream.filter(p -> newlyPlacedHolystone.contains(p.asLong()))
                            .forEach(p -> configured.place(level, generator, random, p));
                } catch (Exception e) {
                    AetherReforged.LOGGER.warn("Skipped underground ore feature during Bronze Sanctum terrain shell: {}", e.getMessage());
                }
            }
        }

        private static void decorateSurfaceFlora(WorldGenLevel level, ChunkGenerator generator, RandomSource random,
                                                 List<BlockPos> grassTops, long seed) {
            Optional<Registry<ConfiguredFeature<?, ?>>> featureRegOpt =
                    level.registryAccess().registry(Registries.CONFIGURED_FEATURE);
            ConfiguredFeature<?, ?> skyrootTree = featureRegOpt
                    .flatMap(r -> r.getOptional(ResourceLocation.fromNamespaceAndPath("aether", "skyroot_tree")))
                    .orElse(null);
            ConfiguredFeature<?, ?> goldenOakTree = featureRegOpt
                    .flatMap(r -> r.getOptional(ResourceLocation.fromNamespaceAndPath("aether", "golden_oak_tree")))
                    .orElse(null);

            BlockState shortGrass = Blocks.SHORT_GRASS.defaultBlockState();
            BlockState whiteFlower = AetherBlocks.WHITE_FLOWER.get().defaultBlockState();
            BlockState purpleFlower = AetherBlocks.PURPLE_FLOWER.get().defaultBlockState();
            BlockState berryBush = AetherBlocks.BERRY_BUSH.get().defaultBlockState();
            BlockState mossyRock = AetherBlocks.MOSSY_HOLYSTONE.get().defaultBlockState();
            BlockState holyRock = AetherBlocks.HOLYSTONE.get().defaultBlockState();

            // 1. Place well-spaced Skyroot & Golden Oak trees on open sky-lit meadow patches
            List<BlockPos> placedTrees = new ArrayList<>();
            for (BlockPos ground : grassTops) {
                double treeNoise = fbm2D(ground.getX() * 0.08 + 73.0, ground.getZ() * 0.08 - 31.0, seed ^ 0xA1B2C3D4E5F60718L);
                float chance = treeNoise > 0.15 ? 0.024F : 0.009F;
                if (random.nextFloat() >= chance) continue;

                boolean tooClose = false;
                for (BlockPos prev : placedTrees) {
                    int dx = ground.getX() - prev.getX();
                    int dz = ground.getZ() - prev.getZ();
                    if (dx * dx + dz * dz < 25) { // >= 5 blocks spacing
                        tooClose = true;
                        break;
                    }
                }
                if (tooClose) continue;

                BlockPos saplingPos = ground.above();
                if (!level.getBlockState(ground).is(AetherBlocks.AETHER_GRASS_BLOCK.get())) continue;
                if (!level.getBlockState(saplingPos).isAir()
                        || !level.getBlockState(saplingPos.above(2)).isAir()
                        || !level.getBlockState(saplingPos.above(5)).isAir()) {
                    continue;
                }

                ConfiguredFeature<?, ?> chosenTree = (goldenOakTree != null && random.nextFloat() < 0.14F)
                        ? goldenOakTree : skyrootTree;
                if (chosenTree != null && chosenTree.place(level, generator, random, saplingPos)) {
                    placedTrees.add(ground);
                }
            }

            // 2. Scatter organic patches of Aether grass, tall grass, flowers, berry bushes, and mossy boulders
            for (BlockPos ground : grassTops) {
                if (!level.getBlockState(ground).is(AetherBlocks.AETHER_GRASS_BLOCK.get())) continue;
                BlockPos abovePos = ground.above();
                if (!level.getBlockState(abovePos).isAir()) continue;

                double meadowPatch = fbm2D(ground.getX() * 0.14 - 13.0, ground.getZ() * 0.14 + 29.0, seed ^ 0x3141592653589793L);
                double flowerPatch = fbm2D(ground.getX() * 0.18 + 61.0, ground.getZ() * 0.18 + 17.0, seed ^ 0x2718281828459045L);
                float roll = random.nextFloat();

                if (flowerPatch > 0.32 && roll < 0.14F) {
                    level.setBlock(abovePos, random.nextFloat() < 0.55F ? purpleFlower : whiteFlower, Block.UPDATE_CLIENTS);
                } else if (meadowPatch > 0.35 && roll < 0.065F) {
                    level.setBlock(abovePos, berryBush, Block.UPDATE_CLIENTS);
                } else if (roll < 0.005F && meadowPatch < -0.25) {
                    // Occasional weathered surface Holystone boulder
                    level.setBlock(abovePos, random.nextBoolean() ? mossyRock : holyRock, Block.UPDATE_CLIENTS);
                } else if (meadowPatch > -0.15 && roll < 0.24F) {
                    if (roll < 0.045F && level.getBlockState(abovePos.above()).isAir()) {
                        DoublePlantBlock.placeAt(level, Blocks.TALL_GRASS.defaultBlockState(), abovePos, Block.UPDATE_CLIENTS);
                    } else {
                        level.setBlock(abovePos, shortGrass, Block.UPDATE_CLIENTS);
                    }
                } else if (roll < 0.032F) {
                    level.setBlock(abovePos, random.nextBoolean() ? whiteFlower : purpleFlower, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    // =========================================================================
    // 2. CARVED-STONE SPIRAL STAIRWELL (12x18x12 — links Lower Floor ty=10 <-> Upper Floor ty=20!)
    // =========================================================================
    public static final class StairwellPiece extends StructurePiece {
        private final BlockPos templatePos;
        private final Rotation arenaRot;
        private final int localX0;
        private final int localY0;
        private final int localZ0;

        public StairwellPiece(BlockPos templatePos, Rotation arenaRot, int localX0, int localY0, int localZ0) {
            super(ModRegistries.BRONZE_STAIRWELL_PIECE.get(), 0,
                    computeWorldBox(templatePos, arenaRot, localX0, localY0, localZ0,
                            localX0 + 11, localY0 + 17, localZ0 + 11));
            this.templatePos = templatePos;
            this.arenaRot = arenaRot;
            this.localX0 = localX0;
            this.localY0 = localY0;
            this.localZ0 = localZ0;
        }

        public StairwellPiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
            super(ModRegistries.BRONZE_STAIRWELL_PIECE.get(), tag);
            this.templatePos = new BlockPos(tag.getInt("TX"), tag.getInt("TY"), tag.getInt("TZ"));
            this.arenaRot = parseRot(tag.getString("Rot"));
            this.localX0 = tag.getInt("LX");
            this.localY0 = tag.getInt("LY");
            this.localZ0 = tag.getInt("LZ");
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
            tag.putInt("TX", this.templatePos.getX());
            tag.putInt("TY", this.templatePos.getY());
            tag.putInt("TZ", this.templatePos.getZ());
            tag.putString("Rot", this.arenaRot.name());
            tag.putInt("LX", this.localX0);
            tag.putInt("LY", this.localY0);
            tag.putInt("LZ", this.localZ0);
        }

        private void setCell(WorldGenLevel level, BoundingBox box, int cx, int cy, int cz, BlockState state) {
            BlockPos wp = toWorldBlock(this.templatePos, this.arenaRot, this.localX0 + cx, this.localY0 + cy, this.localZ0 + cz);
            DungeonBuildHelper.setBlock(level, box, wp, state.rotate(this.arenaRot));
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                                RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
            BlockState air = Blocks.AIR.defaultBlockState();
            BlockState carved = AetherBlocks.CARVED_STONE.get().defaultBlockState();
            BlockState sentry = AetherBlocks.SENTRY_STONE.get().defaultBlockState();
            BlockState wall = AetherBlocks.CARVED_WALL.get().defaultBlockState();

            // 1. Solid 12x18x12 shell with hollow 10x16x10 interior (tunnels added later punch 4x4 doors cleanly!)
            for (int y = 0; y <= 17; y++) {
                for (int z = 0; z <= 11; z++) {
                    for (int x = 0; x <= 11; x++) {
                        boolean shell = (x == 0 || x == 11 || z == 0 || z == 11 || y == 0 || y == 17);
                        if (shell) {
                            boolean accent = (y == 4 || y == 14) && ((x + z) % 3 == 0);
                            setCell(level, box, x, y, z, accent ? sentry : carved);
                        } else {
                            setCell(level, box, x, y, z, air);
                        }
                    }
                }
            }

            // 2. Upper Floor perimeter gallery deck at y=10 (leaving central 6x6 stairwell well x=3..8, z=3..8 open!)
            for (int z = 1; z <= 10; z++) {
                for (int x = 1; x <= 10; x++) {
                    boolean inWell = (x >= 3 && x <= 8 && z >= 3 && z <= 8);
                    if (!inWell) {
                        setCell(level, box, x, 10, z, carved);
                        // Protective carved balustrade rim around stairwell well (leaving exit open at x=3..4, z=2!)
                        boolean onRim = (x == 2 || x == 9 || z == 2 || z == 9)
                                && (x >= 2 && x <= 9 && z >= 2 && z <= 9)
                                && !(x >= 3 && x <= 4 && z == 2);
                        if (onRim) {
                            setCell(level, box, x, 11, z, wall);
                        }
                    }
                }
            }

            // 3. Central 2x2 glowing Carved/Sentry Pillar (x=5..6, z=5..6, y=1..16)
            for (int y = 1; y <= 16; y++) {
                BlockState ps = (y % 4 == 0) ? sentry : carved;
                setCell(level, box, 5, y, 5, ps);
                setCell(level, box, 6, y, 5, ps);
                setCell(level, box, 5, y, 6, ps);
                setCell(level, box, 6, y, 6, ps);
            }

            // 4. Center-hugging 2-block-wide Clockwise Spiral Staircase (occupies ONLY x=3..8, z=3..8 -> NEVER blocks any doorway!)
            // Climbs 10 steps smoothly from Lower Floor (y=0) to Upper Floor landing (y=10) at (x=3..4, z=3) -> exits North (z=2)
            placeStep(level, box, 3, 4, 4, 4, 1, Direction.SOUTH); // step 1 (enter from z=3)
            placeStep(level, box, 3, 4, 5, 5, 2, Direction.SOUTH); // step 2
            placeStep(level, box, 3, 4, 6, 6, 3, Direction.SOUTH); // step 3
            fillLanding(level, box, 3, 4, 7, 8, 3, carved);        // SW corner landing (y=3)
            placeStep(level, box, 5, 5, 7, 8, 4, Direction.EAST);  // step 4
            placeStep(level, box, 6, 6, 7, 8, 5, Direction.EAST);  // step 5
            fillLanding(level, box, 7, 8, 7, 8, 5, carved);        // SE corner landing (y=5)
            placeStep(level, box, 7, 8, 6, 6, 6, Direction.NORTH); // step 6
            placeStep(level, box, 7, 8, 5, 5, 7, Direction.NORTH); // step 7
            fillLanding(level, box, 7, 8, 3, 4, 7, carved);        // NE corner landing (y=7)
            placeStep(level, box, 6, 6, 3, 4, 8, Direction.WEST);  // step 8
            placeStep(level, box, 5, 5, 3, 4, 9, Direction.WEST);  // step 9
            fillLanding(level, box, 3, 4, 3, 4, 10, carved);       // Top landing (y=10, connects directly to z=2 upper gallery!)
            // Small bridging step from y=9 -> y=10 at x=4, z=3..4
            placeStep(level, box, 4, 4, 3, 4, 10, Direction.WEST);

            // Spawn a guard Sentry on the lower floor gallery + a patrolling Little Slider on the upper gallery!
            BlockPos sentryPos = toWorldBlock(this.templatePos, this.arenaRot, this.localX0 + 9, this.localY0 + 1, this.localZ0 + 9);
            if (box.isInside(sentryPos)) {
                Sentry guard = AetherEntityTypes.SENTRY.get().create(level.getLevel());
                if (guard != null) {
                    guard.moveTo(sentryPos.getX() + 0.5, sentryPos.getY(), sentryPos.getZ() + 0.5, 0.0F, 0.0F);
                    DungeonBuildHelper.spawnEntityIfInChunk(level, box, sentryPos, guard);
                }
            }
            BlockPos upperGuardPos = toWorldBlock(this.templatePos, this.arenaRot, this.localX0 + 9, this.localY0 + 11, this.localZ0 + 2);
            if (box.isInside(upperGuardPos)) {
                spawnDungeonLittleSlider(level, box, upperGuardPos, false);
            }
        }

        private void placeStep(WorldGenLevel level, BoundingBox box, int x0, int x1, int z0, int z1, int y, Direction facing) {
            BlockState stair = AetherBlocks.CARVED_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, facing);
            BlockState support = AetherBlocks.CARVED_STONE.get().defaultBlockState();
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    setCell(level, box, x, y, z, stair);
                    if (y > 1) {
                        setCell(level, box, x, y - 1, z, support);
                    }
                }
            }
        }

        private void fillLanding(WorldGenLevel level, BoundingBox box, int x0, int x1, int z0, int z1, int y, BlockState state) {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    setCell(level, box, x, y, z, state);
                }
            }
        }
    }

    private static void spawnDungeonLittleSlider(WorldGenLevel level, BoundingBox box, BlockPos pos, boolean critical) {
        if (!box.isInside(pos)) return;
        // Find a safe open air tile at or adjacent to pos so minions never spawn stuck inside a chest or pillar
        BlockPos spawnPos = pos;
        if (!level.getBlockState(spawnPos).isAir() || !level.getBlockState(spawnPos.above()).isAir()) {
            BlockPos found = null;
            for (int dx = -1; dx <= 1 && found == null; dx++) {
                for (int dz = -1; dz <= 1 && found == null; dz++) {
                    BlockPos cand = pos.offset(dx, 0, dz);
                    if (box.isInside(cand) && level.getBlockState(cand).isAir()
                            && level.getBlockState(cand.above()).isAir()
                            && !level.getBlockState(cand.below()).isAir()) {
                        found = cand;
                    }
                }
            }
            if (found == null) return;
            spawnPos = found;
        }
        LittleSliderEntity minion = ModRegistries.LITTLE_SLIDER.get().create(level.getLevel());
        if (minion != null) {
            minion.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5, 0.0F, 0.0F);
            minion.setCritical(critical);
            minion.setPersistenceRequired();
            DungeonBuildHelper.spawnEntityIfInChunk(level, box, spawnPos, minion);
        }
    }

    // =========================================================================
    // 2B. DUNGEON LITTLE SLIDER GUARDIANS (Runs after rooms & tunnels carve interiors!)
    // =========================================================================
    public static final class GuardiansPiece extends StructurePiece {
        private final List<BlockPos> normalSpots;
        private final List<BlockPos> eliteSpots;

        public GuardiansPiece(List<BlockPos> normalSpots, List<BlockPos> eliteSpots) {
            super(ModRegistries.BRONZE_GUARDIANS_PIECE.get(), 0, computeSpotsBox(normalSpots, eliteSpots));
            this.normalSpots = new ArrayList<>(normalSpots);
            this.eliteSpots = new ArrayList<>(eliteSpots);
        }

        public GuardiansPiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
            super(ModRegistries.BRONZE_GUARDIANS_PIECE.get(), tag);
            this.normalSpots = readPosList(tag.getList("Normal", Tag.TAG_COMPOUND));
            this.eliteSpots = readPosList(tag.getList("Elite", Tag.TAG_COMPOUND));
        }

        private static BoundingBox computeSpotsBox(List<BlockPos> a, List<BlockPos> b) {
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
            for (List<BlockPos> list : List.of(a, b)) {
                for (BlockPos p : list) {
                    minX = Math.min(minX, p.getX());
                    minY = Math.min(minY, p.getY());
                    minZ = Math.min(minZ, p.getZ());
                    maxX = Math.max(maxX, p.getX());
                    maxY = Math.max(maxY, p.getY());
                    maxZ = Math.max(maxZ, p.getZ());
                }
            }
            if (minX == Integer.MAX_VALUE) {
                return new BoundingBox(0, 0, 0, 0, 0, 0);
            }
            return new BoundingBox(minX - 2, minY - 1, minZ - 2, maxX + 2, maxY + 3, maxZ + 2);
        }

        private static ListTag writePosList(List<BlockPos> spots) {
            ListTag list = new ListTag();
            for (BlockPos p : spots) {
                CompoundTag t = new CompoundTag();
                t.putInt("x", p.getX());
                t.putInt("y", p.getY());
                t.putInt("z", p.getZ());
                list.add(t);
            }
            return list;
        }

        private static List<BlockPos> readPosList(ListTag list) {
            List<BlockPos> out = new ArrayList<>(list.size());
            for (int i = 0; i < list.size(); i++) {
                CompoundTag t = list.getCompound(i);
                out.add(new BlockPos(t.getInt("x"), t.getInt("y"), t.getInt("z")));
            }
            return out;
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
            tag.put("Normal", writePosList(this.normalSpots));
            tag.put("Elite", writePosList(this.eliteSpots));
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                                RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
            for (BlockPos p : this.normalSpots) {
                spawnDungeonLittleSlider(level, box, p, false);
            }
            for (BlockPos p : this.eliteSpots) {
                spawnDungeonLittleSlider(level, box, p, true);
            }
        }
    }

    // =========================================================================
    // 3. EXACT 1:1 BOSSRUSH SLIDER ARENA + 35 WALL MURALS + UNOBSTRUCTED TREASURE VAULT
    // =========================================================================
    private record MuralSpec(double lx, double ly, double lz, float baseYaw, float spinDeg, float size) {}

    private static final List<MuralSpec> WALL_MURALS = List.of(
            // West wall (8 murals, facing +X -> baseYaw = 90)
            new MuralSpec(3.5, 14.5, 8.5, 90.0F, 270.0F, 3.0F),
            new MuralSpec(4.5, 15.0, 14.0, 90.0F, 0.0F, 4.0F),
            new MuralSpec(5.5, 22.5, 11.5, 90.0F, 90.0F, 5.0F),
            new MuralSpec(3.5, 20.5, 17.5, 90.0F, 270.0F, 3.0F),
            new MuralSpec(5.5, 16.5, 32.5, 90.0F, 0.0F, 5.0F),
            new MuralSpec(3.5, 23.5, 26.5, 90.0F, 270.0F, 3.0F),
            new MuralSpec(4.5, 24.0, 35.0, 90.0F, 0.0F, 4.0F),
            new MuralSpec(3.5, 18.5, 38.5, 90.0F, 90.0F, 3.0F),
            // North wall (9 murals, facing +Z -> baseYaw = 180)
            new MuralSpec(7.0, 15.0, 4.5, 180.0F, 0.0F, 4.0F),
            new MuralSpec(16.5, 13.5, 3.5, 180.0F, 90.0F, 3.0F),
            new MuralSpec(6.5, 23.5, 4.5, 180.0F, 0.0F, 5.0F),
            new MuralSpec(34.5, 16.5, 4.5, 180.0F, 270.0F, 5.0F),
            new MuralSpec(24.0, 15.0, 4.5, 180.0F, 0.0F, 4.0F),
            new MuralSpec(29.0, 24.0, 3.5, 180.0F, 0.0F, 4.0F),
            new MuralSpec(35.5, 23.5, 3.5, 180.0F, 270.0F, 3.0F),
            new MuralSpec(13.5, 19.5, 6.5, 180.0F, 90.0F, 5.0F),
            new MuralSpec(22.5, 21.5, 5.5, 180.0F, 90.0F, 5.0F),
            // East wall (9 murals, facing -X -> baseYaw = 270; reward doorway mural shifted +3 right to lz=27.0!)
            new MuralSpec(39.5, 15.0, 7.0, 270.0F, 0.0F, 4.0F),
            new MuralSpec(40.5, 13.5, 16.5, 270.0F, 90.0F, 3.0F),
            new MuralSpec(39.5, 23.5, 6.5, 270.0F, 0.0F, 5.0F),
            new MuralSpec(37.5, 19.5, 13.5, 270.0F, 180.0F, 5.0F),
            new MuralSpec(39.5, 16.5, 34.5, 270.0F, 270.0F, 5.0F),
            new MuralSpec(39.5, 15.0, 27.0, 270.0F, 0.0F, 4.0F),
            new MuralSpec(40.5, 24.0, 29.0, 270.0F, 0.0F, 4.0F),
            new MuralSpec(38.5, 21.5, 22.5, 270.0F, 90.0F, 5.0F),
            new MuralSpec(40.5, 23.5, 35.5, 270.0F, 270.0F, 3.0F),
            // South wall (9 murals, facing -Z -> baseYaw = 0)
            new MuralSpec(9.5, 16.5, 39.5, 0.0F, 270.0F, 5.0F),
            new MuralSpec(20.0, 15.0, 39.5, 0.0F, 0.0F, 4.0F),
            new MuralSpec(15.0, 24.0, 40.5, 0.0F, 0.0F, 4.0F),
            new MuralSpec(8.5, 23.5, 40.5, 0.0F, 270.0F, 3.0F),
            new MuralSpec(27.5, 13.5, 40.5, 0.0F, 90.0F, 3.0F),
            new MuralSpec(21.5, 21.5, 38.5, 0.0F, 90.0F, 5.0F),
            new MuralSpec(30.5, 19.5, 37.5, 0.0F, 180.0F, 5.0F),
            new MuralSpec(37.0, 15.0, 39.5, 0.0F, 0.0F, 4.0F),
            new MuralSpec(37.5, 23.5, 39.5, 0.0F, 0.0F, 5.0F)
    );

    private static Rotation parseRot(String name) {
        if (name == null || name.isEmpty()) return Rotation.NONE;
        try {
            return Rotation.valueOf(name);
        } catch (IllegalArgumentException ignored) {
            return Rotation.NONE;
        }
    }

    public static final class Piece extends StructurePiece {
        private final BlockPos templatePos;
        private final Rotation arenaRot;

        public boolean inRematchArea(BlockPos pos) {
            return computeWorldBox(templatePos, arenaRot, -1, -1, -1, 44, 29, 44).isInside(pos) || inVault(pos);
        }

        public boolean inVault(BlockPos pos) {
            return computeWorldBox(templatePos, arenaRot, 41, 10, 16, 51, 17, 27).isInside(pos);
        }

        public BlockPos rematchLanding() {
            return toWorldBlock(templatePos, arenaRot, 13, 10, 22);
        }

        public Piece(BlockPos templatePos, Rotation arenaRot) {
            super(ModRegistries.BRONZE_SANCTUM_PIECE.get(), 0,
                    computeWorldBox(templatePos, arenaRot, -1, -1, -1, 51, 29, 44));
            this.templatePos = templatePos;
            this.arenaRot = arenaRot;
        }

        public Piece(StructurePieceSerializationContext ctx, CompoundTag tag) {
            super(ModRegistries.BRONZE_SANCTUM_PIECE.get(), tag);
            this.templatePos = new BlockPos(tag.getInt("TX"), tag.getInt("TY"), tag.getInt("TZ"));
            this.arenaRot = parseRot(tag.getString("Rot"));
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
            tag.putInt("TX", this.templatePos.getX());
            tag.putInt("TY", this.templatePos.getY());
            tag.putInt("TZ", this.templatePos.getZ());
            tag.putString("Rot", this.arenaRot.name());
        }

        private void setLocal(WorldGenLevel level, BoundingBox box, int tx, int ty, int tz, BlockState state) {
            DungeonBuildHelper.setBlock(level, box, toWorldBlock(this.templatePos, this.arenaRot, tx, ty, tz), state);
        }

        private void fillLocal(WorldGenLevel level, BoundingBox box,
                               int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    for (int x = x0; x <= x1; x++) {
                        setLocal(level, box, x, y, z, state);
                    }
                }
            }
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                                RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
            BlockState air = Blocks.AIR.defaultBlockState();
            BlockState lockedCarved = AetherBlocks.LOCKED_CARVED_STONE.get().defaultBlockState();
            BlockState lockedSentry = AetherBlocks.LOCKED_SENTRY_STONE.get().defaultBlockState();
            BlockState bossDoor = DungeonBuildHelper.invisibleDoorway(AetherBlocks.BOSS_DOORWAY_CARVED_STONE.get().defaultBlockState());
            BlockState treasureDoor = DungeonBuildHelper.sealedDoorway(AetherBlocks.TREASURE_DOORWAY_CARVED_STONE.get().defaultBlockState());

            // 1. Place the 1:1 BossRush Slider Main Arena (44x29x44) with flush Carved Stone ceiling
            Optional<StructureTemplate> templateOpt = level.getLevel().getStructureManager().get(ARENA_TEMPLATE);
            if (templateOpt.isPresent()) {
                StructurePlaceSettings settings = new StructurePlaceSettings()
                        .setRotation(this.arenaRot)
                        .setMirror(Mirror.NONE)
                        .setBoundingBox(box)
                        .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING);
                templateOpt.get().placeInWorld(level, this.templatePos, this.templatePos, settings, random, Block.UPDATE_CLIENTS);
            }

            // 1B. Airtight Unbreakable Outer Armor Jacket around the entire Boss Room (-1..44, -1..29, -1..44)
            // Prevents survival players from digging through the Holystone island or dark alcoves into the Boss Room
            // while keeping the interior BossRush murals/alcoves untouched!
            fillLocal(level, box, -1, -1, -1, 44, -1, 44, lockedCarved); // Bottom plate
            fillLocal(level, box, -1, 29, -1, 44, 29, 44, lockedCarved); // Top ceiling cap
            fillLocal(level, box, -1, 0, -1, 44, 28, -1, lockedCarved);  // North armor wall
            fillLocal(level, box, -1, 0, 44, 44, 28, 44, lockedCarved);  // South armor wall
            fillLocal(level, box, -1, 0, 0, -1, 28, 43, lockedCarved);   // West armor wall (official doorway carved below)
            fillLocal(level, box, 44, 0, 0, 44, 28, 43, lockedCarved);   // East armor wall (vault carved below)

            // Seal the 3-block exterior doorway collar flush onto the incoming Lower Hub square_tunnel
            // Entrance stays OPEN (air + invisible bossDoor) until the Slider awakens!
            fillLocal(level, box, -1, 10, 17, 1, 16, 19, lockedCarved);
            fillLocal(level, box, -1, 10, 24, 1, 16, 26, lockedCarved);
            fillLocal(level, box, -1, 15, 20, 0, 16, 23, lockedCarved);
            fillLocal(level, box, -1, 11, 20, 1, 14, 23, air);
            fillLocal(level, box, 2, 11, 20, 2, 15, 23, bossDoor);
            fillLocal(level, box, 2, 16, 21, 2, 16, 22, bossDoor);

            // 2. Exterior Sealed Bronze Treasure Vault behind opposite (local East) wall (tx=42..51)
            fillLocal(level, box, 42, 10, 16, 51, 17, 27, lockedCarved);
            fillLocal(level, box, 43, 11, 17, 50, 16, 26, air);
            fillLocal(level, box, 41, 11, 20, 42, 14, 23, treasureDoor);
            fillLocal(level, box, 46, 11, 20, 48, 11, 23, lockedSentry);
            DungeonBuildHelper.placeTreasureChest(level, box, toWorldBlock(this.templatePos, this.arenaRot, 47, 12, 21),
                    "bronze", AetherLoot.BRONZE_DUNGEON_REWARD, random);

            // 3. Exact BossRush Boss Spawn Anchor & Arena Room Bounds (covers outer armor jacket + vault so death unlocks all!)
            Vec3 bossSpawnVec = toWorldContinuous(this.templatePos, this.arenaRot, 22.0, 10.0, 22.0);
            BoundingBox fullArenaBox = computeWorldBox(this.templatePos, this.arenaRot, -1, -1, -1, 51, 29, 44);
            AABB arenaBounds = new AABB(
                    fullArenaBox.minX(), fullArenaBox.minY(), fullArenaBox.minZ(),
                    fullArenaBox.maxX() + 1, fullArenaBox.maxY() + 1, fullArenaBox.maxZ() + 1);

            // 4. The murals spawn unlit, including when their chunks generate before the Slider's chunk.
            float rotDeg = rotationDegrees(this.arenaRot);
            for (MuralSpec m : WALL_MURALS) {
                Vec3 wPos = toWorldContinuous(this.templatePos, this.arenaRot, m.lx(), m.ly(), m.lz());
                BlockPos anchor = BlockPos.containing(wPos);
                if (box.isInside(anchor)) {
                    SliderWallMuralEntity mural = SliderWallMuralEntity.create(
                            level.getLevel(), wPos.x, wPos.y, wPos.z,
                            (m.baseYaw() + rotDeg) % 360.0F, m.spinDeg(), m.size());
                    level.addFreshEntity(mural);
                }
            }

            // 5. Spawn Dormant Remastered Slider facing straight toward the incoming tunnel doorway
            BlockPos bossAnchor = BlockPos.containing(bossSpawnVec);
            if (box.isInside(bossAnchor)) {
                RemasteredSliderEntity slider = ModRegistries.REMASTERED_SLIDER.get().create(level.getLevel());
                if (slider != null) {
                    slider.moveTo(bossSpawnVec.x, bossSpawnVec.y, bossSpawnVec.z, rotDeg, 0.0F);
                    slider.setVisualYaw(rotDeg);
                    slider.setDungeon(new BossRoomTracker<>(slider, bossSpawnVec, arenaBounds, new ArrayList<>()));
                    slider.finalizeSpawn(level, level.getCurrentDifficultyAt(bossAnchor), MobSpawnType.STRUCTURE, null);
                    DungeonBuildHelper.spawnEntityIfInChunk(level, box, bossAnchor, slider);
                }
            }
        }
    }
}

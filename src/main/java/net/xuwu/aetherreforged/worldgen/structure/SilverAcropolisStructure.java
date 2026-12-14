package net.xuwu.aetherreforged.worldgen.structure;

import com.aetherteam.aether.block.AetherBlockStateProperties;
import com.aetherteam.aether.block.AetherBlocks;
import com.aetherteam.aether.entity.AetherEntityTypes;
import com.aetherteam.aether.entity.monster.dungeon.Valkyrie;
import com.aetherteam.aether.item.AetherItems;
import com.aetherteam.aether.loot.AetherLoot;
import com.aetherteam.aether.world.structure.SilverDungeonStructure;
import com.aetherteam.aether.world.structurepiece.LargeAercloudChunk;
import com.aetherteam.aether.world.structurepiece.silverdungeon.SilverDungeonBuilder;
import com.aetherteam.aether.world.structurepiece.silverdungeon.SilverProcessorSettings;
import com.aetherteam.aether.world.structurepiece.silverdungeon.SilverTemplePiece;
import com.aetherteam.nitrogen.entity.BossRoomTracker;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.entity.valkyrie.RemasteredValkyrieQueenEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Remastered Silver Dungeon ("Silver Acropolis") replacing aether:silver_dungeon.
 * Generates at an elevated sky altitude strictly clamped inside the dimension height limit,
 * preserves Aether's classic 3x3x3 front labyrinth rooms, upgrades the temple exterior into a
 * grand Parthenon-Basilica with a Celestial Glass Cupola, and replaces the boss chamber with an
 * expanded 36x39 completely flat battle hall crowned by a 3-tier elevated Valkyrie Queen throne.
 */
public class SilverAcropolisStructure extends Structure {
    public static final MapCodec<SilverAcropolisStructure> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            settingsCodec(instance),
            Codec.INT.fieldOf("maxY").forGetter(structure -> structure.maxY),
            Codec.INT.fieldOf("belowTerrain").forGetter(structure -> structure.belowTerrain),
            Codec.INT.fieldOf("aboveTerrain").forGetter(structure -> structure.aboveTerrain),
            Codec.INT.fieldOf("minY").forGetter(structure -> structure.minY),
            Codec.INT.fieldOf("rangeY").forGetter(structure -> structure.rangeY),
            SilverProcessorSettings.CODEC.fieldOf("processor_settings").forGetter(structure -> structure.processors)
    ).apply(instance, SilverAcropolisStructure::new));

    private final int maxY;
    private final int belowTerrain;
    private final int aboveTerrain;
    private final int minY;
    private final int rangeY;
    private final SilverProcessorSettings processors;
    private final SilverDungeonStructure original;

    public SilverAcropolisStructure(StructureSettings settings, int maxY, int belowTerrain, int aboveTerrain,
                                     int minY, int rangeY, SilverProcessorSettings processors) {
        super(settings);
        this.maxY = maxY;
        this.belowTerrain = belowTerrain;
        this.aboveTerrain = aboveTerrain;
        this.minY = minY;
        this.rangeY = rangeY;
        this.processors = processors;
        this.original = new SilverDungeonStructure(settings, maxY, belowTerrain, aboveTerrain, minY, rangeY, processors);
    }

    /**
     * Picks an elevated sky generation Y for the Silver Acropolis while strictly respecting
     * both bottom (cloud bed + keel) and top (cupola finial at originY + 42) dimension bounds.
     */
    public static int pickGenerationY(int terrainY, int minBuildY, int maxBuildY,
                                      int minY, int maxY, int belowTerrain, int aboveTerrain, int rangeY,
                                      RandomSource random) {
        return DungeonAltitude.pickSilverY(terrainY, minBuildY, maxBuildY, minY, maxY, belowTerrain, aboveTerrain, rangeY, random);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkGenerator generator = context.chunkGenerator();
        int blockX = context.chunkPos().getMiddleBlockX();
        int blockZ = context.chunkPos().getMiddleBlockZ();
        int terrainY = generator.getBaseHeight(blockX, blockZ, Heightmap.Types.WORLD_SURFACE_WG,
                context.heightAccessor(), context.randomState());
        int y = pickGenerationY(
                terrainY,
                context.heightAccessor().getMinBuildHeight(),
                context.heightAccessor().getMaxBuildHeight(),
                this.minY,
                this.maxY,
                this.belowTerrain,
                this.aboveTerrain,
                this.rangeY,
                context.random()
        );
        BlockPos origin = new BlockPos(blockX, y, blockZ);
        return Optional.of(new GenerationStub(origin, builder -> generatePieces(builder, context, origin)));
    }

    private void generatePieces(StructurePiecesBuilder builder, GenerationContext context, BlockPos origin) {
        WorldgenRandom random = context.random();
        Rotation rotation = Rotation.getRandom(random);
        Direction direction = rotation.rotate(Direction.SOUTH);
        StructureTemplateManager templates = context.structureTemplateManager();

        BlockPos rearOrigin = origin
                .relative(rotation.rotate(Direction.NORTH), 54)
                .relative(rotation.rotate(Direction.WEST), 15);
        BlockPos skeletonPos = rearOrigin.offset(new BlockPos(0, 0, 31).rotate(rotation));

        // 1. Expanded Acropolis Cloud Bed cradling the enlarged Basilica & forecourt
        buildExpandedCloudBed(builder, random, rearOrigin, rotation, direction);

        // 2. Vanilla Silver Dungeon front labyrinth shell (skeleton.nbt) + 3x3x3 room maze
        builder.addPiece(new SilverTemplePiece(templates, "skeleton", skeletonPos, rotation, this.processors.roomSettings()));

        StructurePiecesBuilder mazeBuilder = new StructurePiecesBuilder();
        SilverDungeonBuilder dungeonGrid = new SilverDungeonBuilder(random, 3, 3, 3, this.processors);
        dungeonGrid.assembleDungeon(mazeBuilder, templates, skeletonPos, rotation, direction);
        List<StructurePiece> mazePieces = mazeBuilder.build().pieces();
        int bossDoorLocalX = detectBossDoorLocalX(mazePieces, rearOrigin, rotation);
        for (StructurePiece mazePiece : mazePieces) {
            builder.addPiece(mazePiece);
        }

        // 3. Expanded Grand Throne Basilica (replaces vanilla rear + boss_room; placed after maze so seam & doorway stay clean)
        builder.addPiece(new SilverGrandThroneHallPiece(rearOrigin, rotation, bossDoorLocalX));

        // 4. Exterior Parthenon-Cathedral facade upgrades around skeleton.nbt
        builder.addPiece(new SilverAcropolisFacadePiece(rearOrigin, rotation));
    }

    public static int detectBossDoorLocalX(List<StructurePiece> mazePieces, BlockPos rearOrigin, Rotation rotation) {
        for (StructurePiece piece : mazePieces) {
            if (piece instanceof SilverTemplePiece templatePiece) {
                BoundingBox bb = templatePiece.getBoundingBox();
                if (bb.getYSpan() == 2 && bb.minY() == rearOrigin.getY() + SilverGrandThroneHallPiece.ARENA_WALK_Y) {
                    BlockPos local = SilverGrandThroneHallPiece.toLocal(rearOrigin, rotation, templatePiece.templatePosition());
                    if (local.getY() == SilverGrandThroneHallPiece.ARENA_WALK_Y
                            && local.getZ() == SilverGrandThroneHallPiece.ARENA_MAX_Z
                            && (local.getX() == 8 || local.getX() == 15 || local.getX() == 22)) {
                        return local.getX();
                    }
                }
            }
        }
        return 15;
    }

    private void buildExpandedCloudBed(StructurePiecesBuilder builder, RandomSource random,
                                       BlockPos rearOrigin, Rotation rotation, Direction direction) {
        Map<ChunkPos, Set<BlockPos>> chunks = new HashMap<>();
        int localMinX = -15;
        int localWidth = 62;
        int localMinZ = -21;
        int localLength = 93;

        for (int puff = 0; puff < 135; puff++) {
            int lx = localMinX + random.nextInt(localWidth);
            int ly = -3;
            int lz = localMinZ + random.nextInt(localLength);
            int driftX = random.nextInt(3) - 1;
            int driftZ = random.nextInt(3) - 1;

            for (int step = 0; step < 9; step++) {
                lx += random.nextInt(3) - 1 + driftX;
                if (random.nextBoolean()) {
                    ly = Math.max(-6, Math.min(-1, ly + random.nextInt(3) - 1));
                }
                lz += random.nextInt(3) - 1 + driftZ;

                int xEnd = lx + random.nextInt(4) + 3;
                int yEnd = ly + random.nextInt(2) + 2;
                int zEnd = lz + random.nextInt(4) + 3;
                for (int px = lx; px < xEnd; px++) {
                    for (int py = ly; py < yEnd; py++) {
                        int clampedY = Math.max(-7, Math.min(-1, py));
                        for (int pz = lz; pz < zEnd; pz++) {
                            if (Math.abs(px - lx) + Math.abs(py - ly) + Math.abs(pz - lz) < 4 + random.nextInt(2)) {
                                BlockPos worldPos = SilverGrandThroneHallPiece.toWorld(rearOrigin, rotation, px, clampedY, pz);
                                chunks.computeIfAbsent(new ChunkPos(worldPos), ignored -> new HashSet<>()).add(worldPos);
                            }
                        }
                    }
                }
            }
        }

        BlockState aercloud = AetherBlocks.COLD_AERCLOUD.get().defaultBlockState()
                .setValue(AetherBlockStateProperties.DOUBLE_DROPS, true);
        BlockStateProvider provider = BlockStateProvider.simple(aercloud);
        chunks.forEach((chunkPos, positions) -> BoundingBox.encapsulatingPositions(positions).ifPresent(box ->
                builder.addPiece(new LargeAercloudChunk(positions, provider, box, direction))));
    }

    @Override
    public void afterPlace(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                           RandomSource random, BoundingBox box, ChunkPos chunk, PiecesContainer pieces) {
        original.afterPlace(level, structures, generator, random, box, chunk, pieces);
    }

    @Override
    public StructureType<?> type() {
        return ModRegistries.SILVER_ACROPOLIS_STRUCTURE.get();
    }

    /** Placement for older structure starts saved with the original Reforged piece ID. */
    public static final class Piece extends StructurePiece {
        private final BlockPos origin;

        public Piece(StructurePieceSerializationContext ctx, CompoundTag tag) {
            super(ModRegistries.SILVER_ACROPOLIS_PIECE.get(), tag);
            this.origin = new BlockPos(tag.getInt("OX"), tag.getInt("OY"), tag.getInt("OZ"));
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
            tag.putInt("OX", origin.getX());
            tag.putInt("OY", origin.getY());
            tag.putInt("OZ", origin.getZ());
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                                RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
            int ox = origin.getX();
            int oy = origin.getY();
            int oz = origin.getZ();

            BlockState air = Blocks.AIR.defaultBlockState();
            BlockState angelic = AetherBlocks.ANGELIC_STONE.get().defaultBlockState();
            BlockState lightAngelic = AetherBlocks.LIGHT_ANGELIC_STONE.get().defaultBlockState();
            BlockState lockedAngelic = AetherBlocks.LOCKED_ANGELIC_STONE.get().defaultBlockState();
            BlockState lockedLight = AetherBlocks.LOCKED_LIGHT_ANGELIC_STONE.get().defaultBlockState();
            BlockState pillar = AetherBlocks.PILLAR.get().defaultBlockState();
            BlockState pillarTop = AetherBlocks.PILLAR_TOP.get().defaultBlockState();
            BlockState cloud = AetherBlocks.COLD_AERCLOUD.get().defaultBlockState();
            BlockState blueCloud = AetherBlocks.BLUE_AERCLOUD.get().defaultBlockState();
            BlockState glass = ModRegistries.LOCKED_QUICKSOIL_GLASS.get().defaultBlockState();
            BlockState bossDoor = DungeonBuildHelper.invisibleDoorway(AetherBlocks.BOSS_DOORWAY_ANGELIC_STONE.get().defaultBlockState());
            BlockState treasureDoor = DungeonBuildHelper.sealedDoorway(AetherBlocks.TREASURE_DOORWAY_ANGELIC_STONE.get().defaultBlockState());

            // 0. Tapered Cloud-and-Angelic Pedestal Base (eliminates jarring flat floating cutoff!)
            for (int depth = 1; depth <= 6; depth++) {
                int inset = depth * 2;
                int xSpan = Math.max(4, 17 - inset);
                int zMin = oz - 2 + depth;
                int zMax = oz + 67 - depth;
                BlockState baseMat = depth <= 2 ? angelic : (depth == 5 ? blueCloud : cloud);
                DungeonBuildHelper.fillBox(level, box, ox - xSpan, oy - depth, zMin, ox + xSpan, oy - depth, zMax, baseMat);
            }

            // 1. Grand Parthenon Approach & Colonnade Portico (Z: 0..10, X: -15..15)
            DungeonBuildHelper.fillBox(level, box, ox - 15, oy, oz, ox + 15, oy, oz + 10, angelic);
            DungeonBuildHelper.fillBox(level, box, ox - 15, oy + 1, oz, ox + 15, oy + 14, oz + 10, air);
            // Glowing central marble carpet
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy, oz, ox + 2, oy, oz + 28, lightAngelic);
            // Front Parthenon columns & triangular pediment
            for (int xOff : new int[]{-14, -9, -4, 4, 9, 14}) {
                for (int y = 1; y <= 10; y++) {
                    DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + xOff, oy + y, oz + 1), y == 10 ? pillarTop : pillar);
                }
            }
            // Classical stepped gable roof pediment above front portico
            for (int step = 0; step <= 5; step++) {
                int halfW = 15 - step * 3;
                DungeonBuildHelper.fillBox(level, box, ox - halfW, oy + 11 + step, oz, ox + halfW, oy + 11 + step, oz + 10,
                        step == 0 ? lightAngelic : angelic);
            }

            // 2. Processional Nave + Dual Valkyrie Trial Wings (Z: 10..27, X: -15..15, Y: 0..11)
            DungeonBuildHelper.fillBox(level, box, ox - 15, oy, oz + 10, ox + 15, oy + 11, oz + 27, angelic);
            DungeonBuildHelper.fillBox(level, box, ox - 14, oy + 1, oz + 11, ox + 14, oy + 10, oz + 26, air);
            // Grand entrance archway from portico into nave
            DungeonBuildHelper.fillBox(level, box, ox - 4, oy + 1, oz + 10, ox + 4, oy + 7, oz + 10, air);
            // Nave colonnade separating left & right trial halls
            for (int zOff : new int[]{14, 19, 24}) {
                for (int y = 1; y <= 10; y++) {
                    DungeonBuildHelper.setBlock(level, box, new BlockPos(ox - 5, oy + y, oz + zOff), y == 10 ? pillarTop : pillar);
                    DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + 5, oy + y, oz + zOff), y == 10 ? pillarTop : pillar);
                }
            }
            // Left & Right Trial Chests (with standard Silver loot + 2 Victory Medals bonus each so collecting 10 feels brisk!)
            placeMedalBonusChest(level, box, new BlockPos(ox - 12, oy + 1, oz + 18), Direction.EAST, random);
            placeMedalBonusChest(level, box, new BlockPos(ox + 12, oy + 1, oz + 18), Direction.WEST, random);

            // Spawn 3 Curated Trial Valkyrie Champions (Left Wing, Right Wing, Nave Vanguard)
            BlockPos[] trialSpawns = {
                    new BlockPos(ox - 10, oy + 1, oz + 18),
                    new BlockPos(ox + 10, oy + 1, oz + 18),
                    new BlockPos(ox, oy + 1, oz + 21)
            };
            for (BlockPos sp : trialSpawns) {
                if (box.isInside(sp)) {
                    for (int k = 0; k < 2; k++) {
                        Valkyrie valk = AetherEntityTypes.VALKYRIE.get().create(level.getLevel());
                        if (valk != null) {
                            valk.moveTo(sp.getX() + 0.5 + (k == 0 ? -1.0 : 1.0), sp.getY(), sp.getZ() + 0.5, 180.0F, 0.0F);
                            DungeonBuildHelper.spawnEntityIfInChunk(level, box, sp, valk);
                        }
                    }
                }
            }

            // 3. Open-Skylight Throne Arena (Z: 28..58, X: -15..15, Y: 0..18)
            int arenaMinZ = oz + 28;
            int arenaMaxZ = oz + 58;
            int arenaCenterZ = oz + 43;
            DungeonBuildHelper.fillBox(level, box, ox - 15, oy, arenaMinZ, ox + 15, oy + 18, arenaMaxZ, lockedAngelic);
            DungeonBuildHelper.fillBox(level, box, ox - 14, oy + 1, arenaMinZ + 1, ox + 14, oy + 17, arenaMaxZ - 1, air);

            // Glowing Floor Mandala & Skylight Canopy (Quicksoil Glass dome letting sky light pour in!)
            for (int dx = -14; dx <= 14; dx++) {
                for (int dz = -14; dz <= 14; dz++) {
                    double r = Math.hypot(dx, dz);
                    if (Math.abs(r - 9.0) < 0.8 || dx == 0 || dz == 0) {
                        DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + dx, oy, arenaCenterZ + dz), lockedLight);
                    }
                    if (r <= 10.5) {
                        DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + dx, oy + 18, arenaCenterZ + dz), glass);
                    }
                }
            }
            // Perimeter Grand Colonnade Pillars inside Throne Hall
            for (int zOff = arenaMinZ + 3; zOff <= arenaMaxZ - 3; zOff += 5) {
                for (int y = 1; y <= 16; y++) {
                    DungeonBuildHelper.setBlock(level, box, new BlockPos(ox - 13, oy + y, zOff), y == 16 ? pillarTop : pillar);
                    DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + 13, oy + y, zOff), y == 16 ? pillarTop : pillar);
                }
            }
            // Boss Doorway Arch (Z: 27..28)
            DungeonBuildHelper.fillBox(level, box, ox - 3, oy + 1, oz + 27, ox + 3, oy + 6, oz + 27, air);
            DungeonBuildHelper.fillBox(level, box, ox - 3, oy + 1, oz + 28, ox + 3, oy + 6, oz + 28, bossDoor);

            // Royal Throne Dais at north end (Z: 51..56)
            DungeonBuildHelper.fillBox(level, box, ox - 4, oy + 1, oz + 52, ox + 4, oy + 1, oz + 56, lockedLight);
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy + 2, oz + 54, ox + 2, oy + 2, oz + 56, lockedAngelic);

            // 4. Sealed Silver Treasure Vault behind the Throne (Z: 59..66, X: -6..6, Y: 0..8)
            DungeonBuildHelper.fillBox(level, box, ox - 6, oy, oz + 59, ox + 6, oy + 8, oz + 66, lockedAngelic);
            DungeonBuildHelper.fillBox(level, box, ox - 5, oy + 1, oz + 60, ox + 5, oy + 7, oz + 65, air);
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy + 1, oz + 58, ox + 2, oy + 4, oz + 59, treasureDoor);
            DungeonBuildHelper.fillBox(level, box, ox - 1, oy + 1, oz + 62, ox + 1, oy + 1, oz + 64, lockedLight);
            DungeonBuildHelper.placeTreasureChest(level, box, new BlockPos(ox, oy + 2, oz + 63),
                    "silver", AetherLoot.SILVER_DUNGEON_REWARD, random);

            Vec3 bossSpawnVec = new Vec3(ox + 0.5, oy + 3.1, oz + 55.0);
            AABB arenaBounds = new AABB(
                    ox - 16, oy - 1, arenaMinZ - 1,
                    ox + 17, oy + 20, arenaMaxZ + 2);

            // Spawn Remastered Valkyrie Queen awaiting challengers on her throne!
            BlockPos bossAnchor = new BlockPos(ox, oy + 3, oz + 55);
            if (box.isInside(bossAnchor)) {
                RemasteredValkyrieQueenEntity queen = ModRegistries.REMASTERED_VALKYRIE_QUEEN.get().create(level.getLevel());
                if (queen != null) {
                    queen.moveTo(bossSpawnVec.x, bossSpawnVec.y, bossSpawnVec.z, 180.0F, 0.0F);
                    queen.setDungeon(new BossRoomTracker<>(queen, bossSpawnVec, arenaBounds, new ArrayList<>()));
                    queen.finalizeSpawn(level, level.getCurrentDifficultyAt(bossAnchor), MobSpawnType.STRUCTURE, null);
                    DungeonBuildHelper.spawnEntityIfInChunk(level, box, bossAnchor, queen);
                }
            }
        }

        private static void placeMedalBonusChest(WorldGenLevel level, BoundingBox box, BlockPos pos,
                                                 Direction facing, RandomSource random) {
            if (!box.isInside(pos)) {
                return;
            }
            level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), 2);
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof ChestBlockEntity chest) {
                chest.setLootTable(AetherLoot.SILVER_DUNGEON, random.nextLong());
                chest.setItem(13, new ItemStack(AetherItems.VICTORY_MEDAL.get(), 2));
            }
        }
    }
}

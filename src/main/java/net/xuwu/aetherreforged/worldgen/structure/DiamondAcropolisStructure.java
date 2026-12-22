package net.xuwu.aetherreforged.worldgen.structure;

import com.aetherteam.aether.block.miscellaneous.FacingPillarBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.worldgen.lunar.AstralRiftBlock;
import net.xuwu.aetherreforged.worldgen.lunar.DaylightBarrierBlockEntity;
import net.xuwu.aetherreforged.worldgen.lunar.DaylightDomeManager;
import net.xuwu.aetherreforged.worldgen.lunar.TrappedAstralStoneBlock;
import net.xuwu.aetherreforged.worldgen.structure.DiamondCityPlan.Tile;

import java.util.Arrays;
import java.util.Optional;

/** Floating Diamond Acropolis. Nine disjoint pieces read a single continuous city plan. */
public class DiamondAcropolisStructure extends Structure {
    public static final MapCodec<DiamondAcropolisStructure> CODEC = simpleCodec(DiamondAcropolisStructure::new);

    public static final ResourceKey<LootTable> DIAMOND_DUNGEON_CHEST_LOOT = ResourceKey.create(
            Registries.LOOT_TABLE,
            ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "chests/diamond_dungeon"));

    public static final ResourceKey<LootTable> DIAMOND_DUNGEON_REWARD_LOOT = ResourceKey.create(
            Registries.LOOT_TABLE,
            ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "chests/diamond_dungeon_reward"));

    public static final int RIFT_REL_X = DiamondCityPlan.RIFT_X;
    public static final int RIFT_REL_Y = DiamondCityPlan.RIFT_Y;
    public static final int RIFT_REL_Z = DiamondCityPlan.RIFT_Z;

    public static final int CITY_MIN_X = DiamondCityPlan.MIN_X;
    public static final int CITY_MAX_X = DiamondCityPlan.MAX_X;
    public static final int CITY_MIN_Y = DiamondCityPlan.MIN_Y;
    public static final int CITY_MAX_Y = DiamondCityPlan.MAX_Y;
    public static final int CITY_MIN_Z = DiamondCityPlan.MIN_Z;
    public static final int CITY_MAX_Z = DiamondCityPlan.MAX_Z;

    private static final int[] TILE_X_MIN = {CITY_MIN_X, -30, 31};
    private static final int[] TILE_X_MAX = {-31, 30, CITY_MAX_X};
    private static final int[] TILE_Z_MIN = {CITY_MIN_Z, -32, 33};
    private static final int[] TILE_Z_MAX = {-33, 32, CITY_MAX_Z};

    public DiamondAcropolisStructure(StructureSettings settings) {
        super(settings);
    }

    public static boolean isOpenSkyFootprint(int minBuildY, int[] sampledHeights) {
        return DungeonAltitude.isOpenSkyFootprint(minBuildY, sampledHeights);
    }

    public static int pickOpenSkyY(int minBuildY, int maxBuildY, RandomSource random) {
        return DungeonAltitude.pickDiamondY(minBuildY, maxBuildY, random);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int cx = context.chunkPos().getMiddleBlockX();
        int cz = context.chunkPos().getMiddleBlockZ();
        int minY = context.heightAccessor().getMinBuildHeight();
        int maxY = context.heightAccessor().getMaxBuildHeight();

        // Sample 5x5 core footprint across [-48..+48] to ensure open Aether sky with no floating islands
        for (int gx = -2; gx <= 2; gx++) {
            for (int gz = -2; gz <= 2; gz++) {
                int sx = cx + gx * 24;
                int sz = cz + gz * 24;
                int height = context.chunkGenerator().getBaseHeight(
                        sx, sz, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
                if (!DungeonAltitude.isOpenSkyHeight(minY, height)) return Optional.empty();
            }
        }

        int y = pickOpenSkyY(minY, maxY, context.random());
        // Reject islands touching the projecting landing, lantern towers, wings or temple.
        int[][] checkPts = {
                {0, 0}, {0, -78}, {0, 74},
                {-72, -10}, {72, -10},
                {-56, -10}, {56, -10}, {-20, -60}, {20, -60}, {-20, 64}, {20, 64}
        };
        for (int[] pt : checkPts) {
            NoiseColumn col = context.chunkGenerator().getBaseColumn(
                    cx + pt[0], cz + pt[1], context.heightAccessor(), context.randomState());
            for (int sy = Math.max(minY, y + CITY_MIN_Y); sy <= Math.min(maxY - 1, y + CITY_MAX_Y); sy += 4) {
                if (!col.getBlock(sy).isAir()) {
                    return Optional.empty();
                }
            }
        }

        BlockPos origin = new BlockPos(cx, y, cz);
        return Optional.of(new GenerationStub(origin, builder -> {
            // 3x3 disjoint modular grid covering 185x191x93 blocks seamlessly across chunks!
            for (int gx = -1; gx <= 1; gx++) {
                for (int gz = -1; gz <= 1; gz++) {
                    builder.addPiece(new Piece(origin, gx, gz));
                }
            }
        }));
    }

    @Override
    public StructureType<?> type() {
        return ModRegistries.DIAMOND_DUNGEON_STRUCTURE.get();
    }

    /** Only touch the intersection of this city and an already loaded chunk. */
    public static void unlockChunk(ServerLevel level, BlockPos origin, LevelChunk chunk) {
        ChunkPos pos = chunk.getPos();
        int minX = Math.max(pos.getMinBlockX(), origin.getX() + CITY_MIN_X);
        int maxX = Math.min(pos.getMaxBlockX(), origin.getX() + CITY_MAX_X);
        int minY = Math.max(level.getMinBuildHeight(), origin.getY() + CITY_MIN_Y);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + CITY_MAX_Y);
        int minZ = Math.max(pos.getMinBlockZ(), origin.getZ() + CITY_MIN_Z);
        int maxZ = Math.min(pos.getMaxBlockZ(), origin.getZ() + CITY_MAX_Z);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int baseY = minY & ~15; baseY <= maxY; baseY += 16) {
            var section = chunk.getSection(chunk.getSectionIndex(baseY));
            if (section.hasOnlyAir() || !section.maybeHas(state -> unlockState(state) != null)) continue;
            for (int y = Math.max(minY, baseY); y <= Math.min(maxY, baseY + 15); y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    for (int x = minX; x <= maxX; x++) {
                        BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
                        if (state.isAir()) continue;
                        BlockState unlocked = unlockState(state);
                        if (unlocked != null) level.setBlock(cursor.set(x, y, z), unlocked, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    public static BlockState unlockState(BlockState state) {
        Block block = state.getBlock();
        // The boss releases the masonry. Only a player triggering a trap consumes its charge.
        if (block instanceof TrappedAstralStoneBlock) return null;
        if (block == ModRegistries.LOCKED_ASTRAL_DIAMOND_STONE.get()) {
            return ModRegistries.ASTRAL_DIAMOND_STONE.get().defaultBlockState();
        }
        if (block == ModRegistries.LOCKED_LIGHT_ASTRAL_DIAMOND_STONE.get()) {
            return ModRegistries.LIGHT_ASTRAL_DIAMOND_STONE.get().defaultBlockState();
        }
        if (block == ModRegistries.STAR_MIRROR.get() || block == ModRegistries.POOL_ALTAR.get()
                || block == ModRegistries.LOCKED_CELESTIAL_CRYSTAL_GLASS.get()) {
            return ModRegistries.CELESTIAL_CRYSTAL_GLASS.get().defaultBlockState();
        }
        if (block == ModRegistries.LOCKED_DIAMOND_PILLAR.get()) {
            return ModRegistries.DIAMOND_PILLAR.get().defaultBlockState()
                    .setValue(RotatedPillarBlock.AXIS, state.getValue(RotatedPillarBlock.AXIS));
        }
        if (block == ModRegistries.LOCKED_DIAMOND_PILLAR_TOP.get()) {
            return ModRegistries.DIAMOND_PILLAR_TOP.get().defaultBlockState()
                    .setValue(FacingPillarBlock.FACING, state.getValue(FacingPillarBlock.FACING));
        }
        if (block == ModRegistries.LOCKED_DIAMOND_STAIRS.get()) {
            return ModRegistries.DIAMOND_STAIRS.get().defaultBlockState()
                    .setValue(StairBlock.FACING, state.getValue(StairBlock.FACING))
                    .setValue(StairBlock.HALF, state.getValue(StairBlock.HALF))
                    .setValue(StairBlock.SHAPE, state.getValue(StairBlock.SHAPE))
                    .setValue(StairBlock.WATERLOGGED, state.getValue(StairBlock.WATERLOGGED));
        }
        if (block == ModRegistries.LOCKED_DIAMOND_SLAB.get()) {
            return ModRegistries.DIAMOND_SLAB.get().defaultBlockState()
                    .setValue(SlabBlock.TYPE, state.getValue(SlabBlock.TYPE))
                    .setValue(SlabBlock.WATERLOGGED, state.getValue(SlabBlock.WATERLOGGED));
        }
        if (block == ModRegistries.LOCKED_DIAMOND_WALL.get()) {
            return ModRegistries.DIAMOND_WALL.get().defaultBlockState()
                    .setValue(WallBlock.UP, state.getValue(WallBlock.UP))
                    .setValue(WallBlock.NORTH_WALL, state.getValue(WallBlock.NORTH_WALL))
                    .setValue(WallBlock.SOUTH_WALL, state.getValue(WallBlock.SOUTH_WALL))
                    .setValue(WallBlock.EAST_WALL, state.getValue(WallBlock.EAST_WALL))
                    .setValue(WallBlock.WEST_WALL, state.getValue(WallBlock.WEST_WALL))
                    .setValue(WallBlock.WATERLOGGED, state.getValue(WallBlock.WATERLOGGED));
        }
        return null;
    }

    public static final class Piece extends StructurePiece {
        private final BlockPos origin;
        private final int gx;
        private final int gz;

        public Piece(BlockPos origin) {
            this(origin, 0, 0);
        }

        public Piece(BlockPos origin, int gx, int gz) {
            super(ModRegistries.DIAMOND_DUNGEON_PIECE.get(), (gx + 1) * 3 + (gz + 1), tileBox(origin, gx, gz));
            this.origin = origin;
            this.gx = Mth.clamp(gx, -1, 1);
            this.gz = Mth.clamp(gz, -1, 1);
        }

        public Piece(StructurePieceSerializationContext ctx, CompoundTag tag) {
            super(ModRegistries.DIAMOND_DUNGEON_PIECE.get(), tag);
            this.origin = new BlockPos(tag.getInt("OX"), tag.getInt("OY"), tag.getInt("OZ"));
            this.gx = tag.contains("GX") ? Mth.clamp(tag.getInt("GX"), -1, 1) : 0;
            this.gz = tag.contains("GZ") ? Mth.clamp(tag.getInt("GZ"), -1, 1) : 0;
        }

        private static BoundingBox tileBox(BlockPos origin, int gx, int gz) {
            int ix = Mth.clamp(gx, -1, 1) + 1;
            int iz = Mth.clamp(gz, -1, 1) + 1;
            return new BoundingBox(
                    origin.getX() + TILE_X_MIN[ix], origin.getY() + CITY_MIN_Y, origin.getZ() + TILE_Z_MIN[iz],
                    origin.getX() + TILE_X_MAX[ix], origin.getY() + CITY_MAX_Y, origin.getZ() + TILE_Z_MAX[iz]);
        }

        public BlockPos origin() {
            return origin;
        }

        public BlockPos riftPos() {
            return origin.offset(RIFT_REL_X, RIFT_REL_Y, RIFT_REL_Z);
        }

        public BlockPos domeCenter() {
            return origin.offset(DaylightDomeManager.DOME_OFFSET_X,
                    DaylightDomeManager.DOME_OFFSET_Y,
                    DaylightDomeManager.DOME_OFFSET_Z);
        }

        public BoundingBox rematchBox() {
            return BoundingBox.fromCorners(origin.offset(-28, 26, 40), origin.offset(28, 64, 90));
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
            tag.putInt("OX", origin.getX());
            tag.putInt("OY", origin.getY());
            tag.putInt("OZ", origin.getZ());
            tag.putInt("GX", gx);
            tag.putInt("GZ", gz);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                                RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
            // Clip to both the tile and the chunk before looking up any local coordinates.
            int minX = Math.max(chunkBox.minX(), this.boundingBox.minX());
            int maxX = Math.min(chunkBox.maxX(), this.boundingBox.maxX());
            int minZ = Math.max(chunkBox.minZ(), this.boundingBox.minZ());
            int maxZ = Math.min(chunkBox.maxZ(), this.boundingBox.maxZ());
            if (minX > maxX || minZ > maxZ) return;

            int minY = Math.max(chunkBox.minY(), boundingBox.minY());
            int maxY = Math.min(chunkBox.maxY(), boundingBox.maxY());
            DiamondCityPlan plan = DiamondCityPlan.INSTANCE;
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    int dx = x - origin.getX(), dz = z - origin.getZ();
                    int first = Math.max(minY, origin.getY() + plan.firstY(dx, dz));
                    int last = Math.min(maxY, origin.getY() + plan.lastY(dx, dz));
                    for (int y = first; y <= last; y++) {
                        Tile tile = plan.at(dx, y - origin.getY(), dz);
                        if (tile == Tile.SKIP) continue;
                        cursor.set(x, y, z);
                        if (tile == Tile.AIR && level.isEmptyBlock(cursor)) continue;
                        level.setBlock(cursor, Palette.STATES[tile.ordinal()], Block.UPDATE_CLIENTS);
                        if (tile == Tile.ANCHOR && level.getBlockEntity(cursor) instanceof DaylightBarrierBlockEntity anchor) {
                            anchor.configureDomeAnchor(domeCenter());
                        } else if ((tile == Tile.CHEST_E || tile == Tile.CHEST_W)
                                && level.getBlockEntity(cursor) instanceof ChestBlockEntity chest) {
                            chest.setLootTable(DIAMOND_DUNGEON_CHEST_LOOT, random.nextLong());
                        }
                    }
                }
            }
        }

        // Resolve registry objects lazily, after registration and only on the worldgen path.
        private static final class Palette {
            static final BlockState[] STATES = Arrays.stream(Tile.values())
                    .map(Palette::state).toArray(BlockState[]::new);

            private static BlockState state(Tile tile) {
                return switch (tile) {
                    case SKIP, AIR -> Blocks.AIR.defaultBlockState();
                    case STONE -> ModRegistries.LOCKED_ASTRAL_DIAMOND_STONE.get().defaultBlockState();
                    case LIGHT -> ModRegistries.LOCKED_LIGHT_ASTRAL_DIAMOND_STONE.get().defaultBlockState();
                    case TRAPPED_STONE -> ModRegistries.TRAPPED_ASTRAL_DIAMOND_STONE.get().defaultBlockState();
                    case TRAPPED_LIGHT -> ModRegistries.TRAPPED_LIGHT_ASTRAL_DIAMOND_STONE.get().defaultBlockState();
                    case SHAFT -> ModRegistries.LOCKED_DIAMOND_PILLAR.get().defaultBlockState();
                    case CAP -> ModRegistries.LOCKED_DIAMOND_PILLAR_TOP.get().defaultBlockState();
                    case SLAB -> ModRegistries.LOCKED_DIAMOND_SLAB.get().defaultBlockState();
                    case GLASS -> ModRegistries.LOCKED_CELESTIAL_CRYSTAL_GLASS.get().defaultBlockState();
                    case GOLD -> Blocks.YELLOW_TERRACOTTA.defaultBlockState();
                    case WALL -> ModRegistries.LOCKED_DIAMOND_WALL.get().defaultBlockState();
                    case NORTH, SOUTH -> ModRegistries.LOCKED_DIAMOND_STAIRS.get().defaultBlockState()
                            .setValue(StairBlock.FACING, tile == Tile.NORTH ? Direction.NORTH : Direction.SOUTH);
                    case BOOKS -> Blocks.BOOKSHELF.defaultBlockState();
                    case DESK -> Blocks.LECTERN.defaultBlockState();
                    case BENCH -> Blocks.DARK_OAK_PLANKS.defaultBlockState();
                    case CUTTER -> Blocks.STONECUTTER.defaultBlockState();
                    case FORGE -> Blocks.BLAST_FURNACE.defaultBlockState();
                    case WORKSHOP -> Blocks.SMITHING_TABLE.defaultBlockState();
                    case CHEST_E, CHEST_W -> Blocks.CHEST.defaultBlockState()
                            .setValue(ChestBlock.FACING, tile == Tile.CHEST_E ? Direction.EAST : Direction.WEST);
                    case STAR_MIRROR -> ModRegistries.STAR_MIRROR.get().defaultBlockState();
                    case POOL_ALTAR -> ModRegistries.POOL_ALTAR.get().defaultBlockState();
                    case ANCHOR -> ModRegistries.DAYLIGHT_BARRIER.get().defaultBlockState();
                    case RIFT_BASE, RIFT_MIDDLE, RIFT_TOP -> ModRegistries.ASTRAL_RIFT.get().defaultBlockState()
                            .setValue(AstralRiftBlock.PART, tile == Tile.RIFT_BASE ? 0 : tile == Tile.RIFT_MIDDLE ? 1 : 2);
                };
            }
        }
    }
}

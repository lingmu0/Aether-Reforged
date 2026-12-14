package net.xuwu.aetherreforged.worldgen.structure;

import com.aetherteam.aether.block.AetherBlocks;
import com.aetherteam.aether.block.miscellaneous.FacingPillarBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.xuwu.aetherreforged.core.ModRegistries;

/**
 * Exterior Acropolis facade enhancement wrapping vanilla Silver Dungeon's front wing (skeleton.nbt).
 */
public final class SilverAcropolisFacadePiece extends StructurePiece {
    public static final int LOCAL_MIN_X = -6;
    public static final int LOCAL_MAX_X = 37;
    public static final int LOCAL_MIN_Y = -4;
    public static final int LOCAL_MAX_Y = 32;
    public static final int LOCAL_MIN_Z = 31;
    public static final int LOCAL_MAX_Z = 65;

    private final BlockPos rearOrigin;
    private final Rotation rotation;

    public SilverAcropolisFacadePiece(BlockPos rearOrigin, Rotation rotation) {
        super(ModRegistries.SILVER_ACROPOLIS_FACADE_PIECE.get(), 0,
                SilverGrandThroneHallPiece.worldBox(rearOrigin, rotation,
                        LOCAL_MIN_X, LOCAL_MIN_Y, LOCAL_MIN_Z, LOCAL_MAX_X, LOCAL_MAX_Y, LOCAL_MAX_Z));
        this.rearOrigin = rearOrigin;
        this.rotation = rotation;
    }

    public SilverAcropolisFacadePiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(ModRegistries.SILVER_ACROPOLIS_FACADE_PIECE.get(), tag);
        this.rearOrigin = new BlockPos(tag.getInt("RX"), tag.getInt("RY"), tag.getInt("RZ"));
        this.rotation = Rotation.values()[Math.floorMod(tag.getInt("Rot"), Rotation.values().length)];
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("RX", this.rearOrigin.getX());
        tag.putInt("RY", this.rearOrigin.getY());
        tag.putInt("RZ", this.rearOrigin.getZ());
        tag.putInt("Rot", this.rotation.ordinal());
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                            RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
        Palette p = new Palette(this.rotation);

        buildFrontUndersideKeel(level, box, p);
        buildForecourtAndStairs(level, box, p);
        buildFrontPedimentAndAcroteria(level, box, p);
        buildSideButtressesAndCornice(level, box, p);
        buildRoofRidgeCrest(level, box, p);
        buildFlankingLanternIslets(level, box, p);
    }

    private void buildFrontUndersideKeel(WorldGenLevel level, BoundingBox box, Palette p) {
        int[][] layers = {
                {-1, 3, 28, 31, 54},
                {-2, 6, 25, 31, 51},
                {-3, 9, 22, 31, 47},
                {-4, 12, 19, 31, 43}
        };
        for (int[] layer : layers) {
            int ly = layer[0], x0 = layer[1], x1 = layer[2], z0 = layer[3], z1 = layer[4];
            for (int lx = x0; lx <= x1; lx++) {
                for (int lz = z0; lz <= z1; lz++) {
                    if ((lx == x0 || lx == x1) && lz == z1) continue;
                    setLocal(level, box, lx, ly, lz, p.holystone);
                }
            }
        }
    }

    private void buildForecourtAndStairs(WorldGenLevel level, BoundingBox box, Palette p) {
        for (int lx = 4; lx <= 27; lx++) {
            for (int lz = 56; lz <= 61; lz++) {
                boolean carpet = (lx >= 14 && lx <= 17);
                boolean rim = (lx == 4 || lx == 27 || lz == 61);
                BlockState deck = (carpet || rim) ? p.lightAngelic : p.angelic;
                setLocal(level, box, lx, 0, lz, deck);
                for (int ly = 1; ly <= 7; ly++) {
                    setLocal(level, box, lx, ly, lz, p.air);
                }
            }
        }
        for (int lx = 5; lx <= 26; lx++) {
            for (int lz = 56; lz <= 61; lz++) {
                boolean brickRim = lx == 5 || lx == 26 || lz == 61;
                setLocal(level, box, lx, -1, lz, brickRim ? p.holystoneBricks : p.holystone);
            }
        }
        for (int lx = 8; lx <= 23; lx++) {
            for (int lz = 56; lz <= 60; lz++) {
                setLocal(level, box, lx, -2, lz, p.holystone);
            }
        }
        for (int lx = 11; lx <= 20; lx++) {
            for (int lz = 56; lz <= 59; lz++) {
                setLocal(level, box, lx, -3, lz, p.holystone);
            }
        }

        for (int lx = 11; lx <= 20; lx++) {
            setLocal(level, box, lx, 0, 62, p.stairsNorth);
            setLocal(level, box, lx, -1, 62, p.angelic);
            setLocal(level, box, lx, -1, 63, p.stairsNorth);
            setLocal(level, box, lx, -2, 63, p.holystoneBricks);
            setLocal(level, box, lx, -2, 64, p.stairsNorth);
            for (int ly = 1; ly <= 6; ly++) {
                setLocal(level, box, lx, ly, 62, p.air);
                setLocal(level, box, lx, ly, 63, p.air);
            }
        }
        for (int bx : new int[]{10, 21}) {
            setLocal(level, box, bx, 0, 62, p.lightAngelic);
            setLocal(level, box, bx, 1, 62, p.pillar);
            setLocal(level, box, bx, 2, 62, p.pillarTop);
            setLocal(level, box, bx, 3, 62, p.glowstone);
            setLocal(level, box, bx, -1, 62, p.angelic);
            setLocal(level, box, bx, -1, 63, p.angelic);
            setLocal(level, box, bx, 0, 63, p.angelicWall);
            setLocal(level, box, bx, -2, 64, p.angelic);
        }

        for (int lx = 4; lx <= 9; lx++) {
            setLocal(level, box, lx, 1, 61, p.angelicWall);
        }
        for (int lx = 22; lx <= 27; lx++) {
            setLocal(level, box, lx, 1, 61, p.angelicWall);
        }
        for (int lz = 56; lz <= 61; lz++) {
            setLocal(level, box, 4, 1, lz, p.angelicWall);
            setLocal(level, box, 27, 1, lz, p.angelicWall);
        }
        for (int cx : new int[]{4, 27}) {
            setLocal(level, box, cx, 1, 61, p.pillar);
            setLocal(level, box, cx, 2, 61, p.pillarTop);
            setLocal(level, box, cx, 3, 61, p.glowstone);
        }

        for (int ox : new int[]{8, 23}) {
            setLocal(level, box, ox, 1, 59, p.angelic);
            setLocal(level, box, ox, 2, 59, p.pillar);
            setLocal(level, box, ox, 3, 59, p.pillar);
            setLocal(level, box, ox, 4, 59, p.pillarTop);
            setLocal(level, box, ox, 5, 59, p.glowstone);
            setLocal(level, box, ox, 6, 59, p.goldBlock);
            setLocal(level, box, ox, 7, 59, p.angelicWall);
        }
    }

    private void buildFrontPedimentAndAcroteria(WorldGenLevel level, BoundingBox box, Palette p) {
        for (int step = 0; step <= 6; step++) {
            int ly = 20 + step;
            int leftX = step * 2;
            int rightX = 31 - step * 2;
            setLocal(level, box, leftX, ly, 56, p.lightAngelic);
            setLocal(level, box, leftX + 1, ly, 56, p.lightAngelic);
            setLocal(level, box, rightX - 1, ly, 56, p.lightAngelic);
            setLocal(level, box, rightX, ly, 56, p.lightAngelic);
        }
        for (int lx = 2; lx <= 29; lx += 3) {
            setLocal(level, box, lx, 20, 56, p.lightAngelic);
        }

        setLocal(level, box, 15, 22, 56, p.goldBlock);
        setLocal(level, box, 16, 22, 56, p.goldBlock);
        setLocal(level, box, 15, 23, 56, p.goldBlock);
        setLocal(level, box, 16, 23, 56, p.goldBlock);
        setLocal(level, box, 15, 24, 56, p.glowstone);
        setLocal(level, box, 16, 24, 56, p.glowstone);
        for (int offset : new int[]{2, 3, 4}) {
            int wy = offset == 2 ? 22 : (offset == 3 ? 22 : 21);
            setLocal(level, box, 15 - offset, wy, 56, p.lightAngelic);
            setLocal(level, box, 16 + offset, wy, 56, p.lightAngelic);
            if (offset <= 3) {
                setLocal(level, box, 15 - offset, 23, 56, p.lightAngelic);
                setLocal(level, box, 16 + offset, 23, 56, p.lightAngelic);
            }
        }

        setLocal(level, box, 14, 27, 56, p.angelic);
        setLocal(level, box, 15, 27, 56, p.lightAngelic);
        setLocal(level, box, 16, 27, 56, p.lightAngelic);
        setLocal(level, box, 17, 27, 56, p.angelic);
        setLocal(level, box, 14, 28, 56, p.goldBlock);
        setLocal(level, box, 15, 28, 56, p.glowstone);
        setLocal(level, box, 16, 28, 56, p.glowstone);
        setLocal(level, box, 17, 28, 56, p.goldBlock);
        setLocal(level, box, 15, 29, 56, p.goldBlock);
        setLocal(level, box, 16, 29, 56, p.goldBlock);
        setLocal(level, box, 15, 30, 56, p.angelicWall);
        setLocal(level, box, 16, 30, 56, p.angelicWall);

        for (int px : new int[]{1, 30}) {
            setLocal(level, box, px, 21, 55, p.angelic);
            for (int ly = 22; ly <= 24; ly++) {
                setLocal(level, box, px, ly, 55, p.pillar);
            }
            setLocal(level, box, px, 25, 55, p.pillarTop);
            setLocal(level, box, px, 26, 55, p.glowstone);
            setLocal(level, box, px, 27, 55, p.goldBlock);
            setLocal(level, box, px, 28, 55, p.angelicWall);
        }
    }

    private void buildSideButtressesAndCornice(WorldGenLevel level, BoundingBox box, Palette p) {
        for (int lz = 31; lz <= 55; lz++) {
            BlockState trim = (lz % 3 == 0) ? p.lightAngelic : p.slabTop;
            setLocal(level, box, -1, 20, lz, trim);
            setLocal(level, box, 32, 20, lz, trim);
        }

        for (int lz : new int[]{34, 40, 46, 52}) {
            buildSideButtress(level, box, p, -1, -2, -3, lz, true);
            buildSideButtress(level, box, p, 32, 33, 34, lz, false);
        }
    }

    private void buildSideButtress(WorldGenLevel level, BoundingBox box, Palette p,
                                   int innerX, int midX, int outerX, int lz, boolean westSide) {
        for (int ly = 2; ly <= 4; ly++) {
            setLocal(level, box, innerX, ly, lz, p.holystoneBricks);
            if (ly >= 3) {
                setLocal(level, box, midX, ly, lz, p.holystoneBricks);
            }
        }
        setLocal(level, box, innerX, 5, lz, p.angelic);
        setLocal(level, box, midX, 5, lz, p.lightAngelic);
        setLocal(level, box, outerX, 5, lz, westSide ? p.stairsEast : p.stairsWest);

        for (int ly = 6; ly <= 18; ly++) {
            setLocal(level, box, midX, ly, lz, p.pillar);
        }
        setLocal(level, box, midX, 19, lz, p.pillarTop);

        setLocal(level, box, innerX, 19, lz, p.angelic);
        setLocal(level, box, innerX, 20, lz, p.lightAngelic);
        setLocal(level, box, midX, 20, lz, p.lightAngelic);
        setLocal(level, box, midX, 21, lz, p.glowstone);
        setLocal(level, box, midX, 22, lz, p.angelicWall);
    }

    private void buildRoofRidgeCrest(WorldGenLevel level, BoundingBox box, Palette p) {
        for (int lz = 31; lz <= 55; lz++) {
            boolean finial = (lz % 6 == 3);
            setLocal(level, box, 15, 27, lz, finial ? p.lightAngelic : p.slabBottom);
            setLocal(level, box, 16, 27, lz, finial ? p.lightAngelic : p.slabBottom);
            if (finial) {
                setLocal(level, box, 15, 28, lz, p.angelicWall);
                setLocal(level, box, 16, 28, lz, p.angelicWall);
            }
        }
    }

    private void buildFlankingLanternIslets(WorldGenLevel level, BoundingBox box, Palette p) {
        for (int cx : new int[]{-4, 35}) {
            int cz = 59;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (Math.abs(dx) == 1 && Math.abs(dz) == 1) continue;
                    setLocal(level, box, cx + dx, 1, cz + dz, p.coldAercloud);
                    setLocal(level, box, cx + dx, 0, cz + dz, p.coldAercloud);
                }
            }
            setLocal(level, box, cx, -1, cz, p.blueAercloud);
            setLocal(level, box, cx, 1, cz, p.angelic);
            setLocal(level, box, cx, 2, cz, p.pillar);
            setLocal(level, box, cx, 3, cz, p.pillarTop);
            setLocal(level, box, cx, 4, cz, p.glowstone);
            setLocal(level, box, cx, 5, cz, p.goldBlock);
        }
    }

    private void setLocal(WorldGenLevel level, BoundingBox box, int lx, int ly, int lz, BlockState state) {
        BlockPos pos = SilverGrandThroneHallPiece.toWorld(this.rearOrigin, this.rotation, lx, ly, lz);
        if (box.isInside(pos)) {
            level.setBlock(pos, state, 2);
        }
    }

    private static final class Palette {
        final BlockState air = Blocks.AIR.defaultBlockState();
        final BlockState angelic = AetherBlocks.LOCKED_ANGELIC_STONE.get().defaultBlockState();
        final BlockState lightAngelic = AetherBlocks.LOCKED_LIGHT_ANGELIC_STONE.get().defaultBlockState();
        final BlockState pillar = ModRegistries.LOCKED_PILLAR.get().defaultBlockState();
        final BlockState pillarTop = ModRegistries.LOCKED_PILLAR_TOP.get().defaultBlockState()
                .setValue(FacingPillarBlock.FACING, Direction.UP);
        final BlockState holystone = AetherBlocks.HOLYSTONE.get().defaultBlockState();
        final BlockState holystoneBricks = AetherBlocks.HOLYSTONE_BRICKS.get().defaultBlockState();
        final BlockState angelicWall = ModRegistries.LOCKED_ANGELIC_WALL.get().defaultBlockState();
        final BlockState slabBottom = ModRegistries.LOCKED_ANGELIC_SLAB.get().defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        final BlockState slabTop = ModRegistries.LOCKED_ANGELIC_SLAB.get().defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.TOP);
        final BlockState coldAercloud = AetherBlocks.COLD_AERCLOUD.get().defaultBlockState();
        final BlockState blueAercloud = AetherBlocks.BLUE_AERCLOUD.get().defaultBlockState();
        final BlockState goldBlock = AetherBlocks.LOCKED_LIGHT_ANGELIC_STONE.get().defaultBlockState();
        final BlockState glowstone = AetherBlocks.LOCKED_LIGHT_ANGELIC_STONE.get().defaultBlockState();
        final BlockState stairsNorth;
        final BlockState stairsEast;
        final BlockState stairsWest;

        Palette(Rotation rotation) {
            BlockState baseStairs = ModRegistries.LOCKED_ANGELIC_STAIRS.get().defaultBlockState()
                    .setValue(StairBlock.HALF, Half.BOTTOM);
            this.stairsNorth = baseStairs.setValue(StairBlock.FACING, Direction.NORTH).rotate(rotation);
            this.stairsEast = baseStairs.setValue(StairBlock.FACING, Direction.EAST).rotate(rotation);
            this.stairsWest = baseStairs.setValue(StairBlock.FACING, Direction.WEST).rotate(rotation);
        }
    }
}

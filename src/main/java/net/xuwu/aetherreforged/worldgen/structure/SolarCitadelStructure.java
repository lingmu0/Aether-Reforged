package net.xuwu.aetherreforged.worldgen.structure;

import com.aetherteam.aether.block.AetherBlocks;
import com.aetherteam.nitrogen.entity.BossRoomTracker;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.entity.sunspirit.RemasteredSunSpiritEntity;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager;

import java.util.ArrayList;
import java.util.Optional;

/**
 * Remastered Gold Dungeon ("Solar Citadel") replacing aether:gold_dungeon.
 * Features:
 * 1. An organic sculpted floating Aether island crowned with a Golden Solar Observatory Dome & Golden Oak grove
 * 2. Dual-axis celestial Hellfire Armillary / Sundial rings with 4 cardinal solar pylons
 * 3. A grand ceremonial Solar Causeway, twin-column Triumphal Entry Portico, and vaulted approach corridor
 * 4. The 35x35x20 circular Solar Temple arena (unchanged combat dimensions) with an upgraded Helios compass mosaic floor,
 *    sealed vaulted ceiling dome, and airtight unbreakable outer shell preventing players from digging in before victory.
 */
public class SolarCitadelStructure extends Structure {
    public static final MapCodec<SolarCitadelStructure> CODEC = simpleCodec(SolarCitadelStructure::new);

    public SolarCitadelStructure(StructureSettings settings) {
        super(settings);
    }

    public static int pickGenerationY(int terrainY, int minBuildY, int maxBuildY, RandomSource random) {
        return DungeonAltitude.pickGoldY(terrainY, minBuildY, maxBuildY, random);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int blockX = context.chunkPos().getMiddleBlockX();
        int blockZ = context.chunkPos().getMiddleBlockZ();
        int terrainY = context.chunkGenerator().getBaseHeight(
                blockX, blockZ, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
        int y = pickGenerationY(terrainY, context.heightAccessor().getMinBuildHeight(),
                context.heightAccessor().getMaxBuildHeight(), context.random());
        BlockPos origin = new BlockPos(blockX, y, blockZ);
        return Optional.of(new GenerationStub(origin, builder -> builder.addPiece(new Piece(origin))));
    }

    @Override
    public StructureType<?> type() {
        return ModRegistries.SOLAR_CITADEL_STRUCTURE.get();
    }

    public static final class Piece extends StructurePiece {
        public static final int ARENA_RADIUS = 16;
        public static final int ARENA_HEIGHT = 20;

        private final BlockPos origin;

        public BlockPos origin() { return origin; }

        public BlockPos pitCenter() { return origin.offset(0, -1, 22); }

        public BoundingBox rematchBox() {
            return BoundingBox.fromCorners(origin.offset(-18, -11, -18), origin.offset(18, 22, 27));
        }

        public boolean inRematchArea(BlockPos pos) {
            int x = pos.getX() - origin.getX(), z = pos.getZ() - origin.getZ(), y = pos.getY() - origin.getY();
            if (y < -1) {
                return y >= -3 - SolarSanctumManager.PIT_DEPTH && Math.abs(z - 22) <= 6
                        && x * x + (z - 22) * (z - 22) <= 5.8 * 5.8;
            }
            return (y <= ARENA_HEIGHT + 1 && x * x + z * z <= 17.6 * 17.6)
                    || (y <= 8 && z >= 17 && z <= 26 && Math.abs(x) <= 6)
                    || (y <= 7 && z >= -17 && z <= -15 && Math.abs(x) <= 4);
        }

        public Piece(BlockPos origin) {
            super(ModRegistries.SOLAR_CITADEL_PIECE.get(), 0,
                    new BoundingBox(
                            origin.getX() - 32, origin.getY() - 22, origin.getZ() - 34,
                            origin.getX() + 32, origin.getY() + 30, origin.getZ() + 34));
            this.origin = origin;
        }

        public Piece(StructurePieceSerializationContext ctx, CompoundTag tag) {
            super(ModRegistries.SOLAR_CITADEL_PIECE.get(), tag);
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

            Palette p = new Palette();
            int minX = box.minX() - ox, maxX = box.maxX() - ox;
            int minZ = box.minZ() - oz, maxZ = box.maxZ() - oz;
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

            // 1. Exterior Island, Solar Crown Observatory, Armillary Rings, & Grand Portico (worldgen only; skipped during Rematch)
            if (!(level instanceof ServerLevel)) {
                buildSculptedIsland(level, box, ox, oy, oz, minX, maxX, minZ, maxZ, cursor, p);
                buildGoldenOakGrove(level, box, ox, oy, oz, p);
                buildDualArmillaryRings(level, box, ox, oy, oz, p);
                buildSolarCrownSummit(level, box, ox, oy, oz, minX, maxX, minZ, maxZ, cursor, p);
                buildGrandEntryPorticoAndBridge(level, box, ox, oy, oz, p);
                buildNorthVolcanicButtress(level, box, ox, oy, oz, p);
            }

            // 2. Sealed Entry Corridor Threshold & Airtight Circular Solar Temple Arena (35x35x20 — unchanged size!)
            buildBossArenaAndSolarFloor(level, box, ox, oy, oz, minX, maxX, minZ, maxZ, cursor, p);

            // 3. Sealed North Descent Chamber & Airtight Volcanic Pit Shaft (Z: 17..26)
            buildNorthDescentChamberAndPit(level, box, ox, oy, oz, minX, maxX, minZ, maxZ, cursor, p);

            // 4. Spawn Sun Spirit Servitor (烈阳巨灵奴仆) floating in the center of the Solar Temple
            Vec3 bossSpawnVec = new Vec3(ox + 0.5, oy + 2.5, oz + 0.5);
            AABB arenaBounds = new AABB(
                    ox - ARENA_RADIUS - 2, oy - 2, oz - ARENA_RADIUS - 2,
                    ox + ARENA_RADIUS + 3, oy + ARENA_HEIGHT + 3, oz + 27);

            BlockPos bossAnchor = new BlockPos(ox, oy + 2, oz);
            if (box.isInside(bossAnchor)) {
                RemasteredSunSpiritEntity spirit = ModRegistries.REMASTERED_SUN_SPIRIT.get().create(level.getLevel());
                if (spirit != null) {
                    spirit.moveTo(bossSpawnVec.x, bossSpawnVec.y, bossSpawnVec.z, 180.0F, 0.0F);
                    spirit.setDungeon(new BossRoomTracker<>(spirit, bossSpawnVec, arenaBounds, new ArrayList<>()));
                    spirit.finalizeSpawn(level, level.getCurrentDifficultyAt(bossAnchor), MobSpawnType.STRUCTURE, null);
                    DungeonBuildHelper.spawnEntityIfInChunk(level, box, bossAnchor, spirit);
                }
            }
        }

        private void buildSculptedIsland(WorldGenLevel level, BoundingBox box, int ox, int oy, int oz,
                                         int minX, int maxX, int minZ, int maxZ, BlockPos.MutableBlockPos cursor, Palette p) {
            int islandR = 23;
            for (int dx = Math.max(-islandR, minX); dx <= Math.min(islandR, maxX); dx++) {
                for (int dz = Math.max(-islandR, minZ); dz <= Math.min(islandR, maxZ); dz++) {
                    double horizR = Math.hypot(dx, dz);
                    if (horizR > islandR + 1.0) continue;

                    double angle = Math.atan2(dz, dx);
                    double cragWave = Math.sin(angle * 5.0 + 0.7) * 1.4 + Math.cos(angle * 9.0 - 0.4) * 0.8;
                    double radialFrac = horizR / islandR;
                    if (radialFrac > 1.0 + cragWave * 0.03) continue;

                    int topY = (int) Math.round(Math.sqrt(Math.max(0.0, 1.0 - radialFrac * radialFrac)) * 19.5 + 1.5
                            + Math.sin(dx * 0.23) * Math.cos(dz * 0.23) * 1.1);
                    topY = Math.min(21, topY);

                    // Dramatic hanging stalactite underside keel reaching down to dy = -20 at island center
                    double keelCore = Math.pow(Math.max(0.0, 1.0 - radialFrac), 0.75);
                    double spike = Math.abs(Math.sin(dx * 0.37 + dz * 0.29)) * 3.5;
                    int botY = (int) Math.round(-keelCore * 17.5 - (radialFrac < 0.72 ? spike * keelCore : 0.0) + cragWave * 0.6);
                    botY = Math.max(-20, botY);

                    for (int dy = botY; dy <= topY; dy++) {
                        BlockPos pos = cursor.set(ox + dx, oy + dy, oz + dz);
                        BlockState mat;
                        if (dy == topY && dy >= 8) {
                            mat = p.aetherGrass;
                        } else if (dy >= topY - 2 && dy >= 6) {
                            mat = p.aetherDirt;
                        } else {
                            int hash = Math.floorMod((ox + dx) * 31 + (oy + dy) * 17 + (oz + dz) * 13, 29);
                            if (dy <= -4 && dy >= -12 && hash == 0) {
                                mat = p.holystoneBricks;
                            } else if (dy >= 0 && dy <= 5 && horizR >= 19.5 && hash <= 2) {
                                mat = p.hellfire;
                            } else {
                                mat = p.holystone;
                            }
                        }
                        DungeonBuildHelper.setBlock(level, box, pos, mat);
                    }
                }
            }
        }

        private void buildGoldenOakGrove(WorldGenLevel level, BoundingBox box, int ox, int oy, int oz, Palette p) {
            // Root each Golden Oak cleanly onto the sculpted island meadow surrounding the Solar Crown
            int[][] trees = {
                    {-14, -10, 5}, {14, -10, 6},
                    {-16, 4, 6}, {16, 4, 5},
                    {-11, 13, 5}, {11, 13, 6},
                    {-18, -3, 4}, {18, -3, 5}
            };
            for (int[] t : trees) {
                int dx = t[0], dz = t[1], trunkH = t[2];
                double radialFrac = Math.hypot(dx, dz) / 23.0;
                int surfY = Math.min(20, (int) Math.round(Math.sqrt(Math.max(0.0, 1.0 - radialFrac * radialFrac)) * 19.5 + 1.5
                        + Math.sin(dx * 0.23) * Math.cos(dz * 0.23) * 1.1));
                int tx = ox + dx, ty = oy + surfY + 1, tz = oz + dz;

                // Ground root pad so trunks never hang over a slope
                DungeonBuildHelper.setBlock(level, box, new BlockPos(tx, ty - 1, tz), p.aetherDirt);
                for (int y = 0; y < trunkH; y++) {
                    DungeonBuildHelper.setBlock(level, box, new BlockPos(tx, ty + y, tz), p.goldOakLog);
                }
                // Rounded natural Golden Oak canopy (never exceeds oy + 28)
                int crownBase = ty + trunkH - 2;
                for (int ly = 0; ly <= 3; ly++) {
                    int r = (ly == 0 || ly == 1) ? 2 : (ly == 2 ? 2 : 1);
                    for (int cx = -r; cx <= r; cx++) {
                        for (int cz = -r; cz <= r; cz++) {
                            if (ly == 2 && Math.abs(cx) == 2 && Math.abs(cz) == 2) continue;
                            if (ly == 3 && Math.abs(cx) == 1 && Math.abs(cz) == 1) continue;
                            if (ly == 0 && cx == 0 && cz == 0) continue;
                            DungeonBuildHelper.setBlock(level, box, new BlockPos(tx + cx, crownBase + ly, tz + cz), p.goldOakLeaves);
                        }
                    }
                }
            }
        }

        private void buildDualArmillaryRings(WorldGenLevel level, BoundingBox box, int ox, int oy, int oz, Palette p) {
            // 1. Primary Tilted Golden Sundial Ring (r = 27.5, tilt ±7) with carved trim & glowing solstice markers
            for (int deg = 0; deg < 360; deg += 2) {
                double rad = Math.toRadians(deg);
                int rx = (int) Math.round(Math.cos(rad) * 27.5);
                int rz = (int) Math.round(Math.sin(rad) * 27.5);
                int ry = (int) Math.round(Math.sin(rad) * 7.0) + 4;
                // Keep a clean ceremonial gap directly in front of the South approach bridge (deg ~ 270)
                if (rz < -23 && Math.abs(rx) <= 7) continue;

                boolean majorMark = (deg % 30 == 0);
                boolean goldNode = (deg % 45 == 0);
                BlockState core = goldNode ? p.goldBlock : (majorMark ? p.lightHellfire : p.hellfire);
                DungeonBuildHelper.fillBox(level, box, ox + rx - 1, oy + ry, oz + rz - 1,
                        ox + rx + 1, oy + ry + 1, oz + rz + 1, core);
                if (majorMark) {
                    DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + rx, oy + ry + 2, oz + rz), p.lightHellfire);
                    DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + rx, oy + ry - 1, oz + rz), p.hellfireSlabTop);
                }
            }

            // 2. Secondary Counter-Tilted Slender Celestial Armillary Arc (r = 25.0, opposite X-axis tilt)
            for (int deg = 0; deg < 360; deg += 3) {
                double rad = Math.toRadians(deg);
                int rx = (int) Math.round(Math.cos(rad) * 25.0);
                int rz = (int) Math.round(Math.sin(rad) * 25.0);
                int ry = (int) Math.round(Math.cos(rad) * 8.5) + 6;
                if (rz < -21 && Math.abs(rx) <= 7) continue;
                BlockState mat = (deg % 18 == 0) ? p.goldBlock : ((deg % 9 == 0) ? p.lightHellfire : p.hellfire);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + rx, oy + ry, oz + rz), mat);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + rx, oy + ry + 1, oz + rz),
                        (deg % 18 == 0) ? p.lightHellfire : p.hellfireSlabBottom);
            }

            // 3. Three Floating Solar Sundial Obelisk Pylons on East, West, and North cardinal points
            int[][] pylons = {{28, 4, 0}, {-28, 4, 0}, {0, 11, 28}};
            for (int[] py : pylons) {
                int px = ox + py[0], pyBase = oy + py[1], pz = oz + py[2];
                DungeonBuildHelper.fillBox(level, box, px - 1, pyBase - 1, pz - 1, px + 1, pyBase + 2, pz + 1, p.hellfire);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(px, pyBase + 3, pz), p.lightHellfire);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(px, pyBase + 4, pz), p.goldBlock);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(px, pyBase + 5, pz), p.glowstone);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(px, pyBase + 6, pz), p.hellfireWall);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(px, pyBase - 2, pz), p.lightHellfire);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(px, pyBase - 3, pz), p.hellfireWall);
            }
        }

        private void buildSolarCrownSummit(WorldGenLevel level, BoundingBox box, int ox, int oy, int oz,
                                           int minX, int maxX, int minZ, int maxZ, BlockPos.MutableBlockPos cursor, Palette p) {
            // Monumental Gilded Solar Crown Observatory crowning the sealed top of the island (dy = 21..29)
            for (int dx = Math.max(-11, minX); dx <= Math.min(11, maxX); dx++) {
                for (int dz = Math.max(-11, minZ); dz <= Math.min(11, maxZ); dz++) {
                    double r = Math.hypot(dx, dz);
                    if (r > 11.2) continue;

                    // Stepped concentric Hellfire sanctuary plinth on top of the sealed dome
                    if (r <= 10.6) {
                        BlockState ring = (r >= 9.6) ? p.lightHellfire : p.hellfire;
                        DungeonBuildHelper.setBlock(level, box, cursor.set(ox + dx, oy + 22, oz + dz), ring);
                    }
                    if (r <= 8.2) {
                        BlockState ring2 = (r >= 7.2) ? p.goldBlock : p.hellfire;
                        DungeonBuildHelper.setBlock(level, box, cursor.set(ox + dx, oy + 23, oz + dz), ring2);
                    }
                    if (r <= 5.4 && r >= 4.0) {
                        DungeonBuildHelper.setBlock(level, box, cursor.set(ox + dx, oy + 24, oz + dz), p.lightHellfire);
                    }
                    // Central Solar Sun-Altar Dais inside the crown
                    if (r <= 2.3) {
                        DungeonBuildHelper.setBlock(level, box, cursor.set(ox + dx, oy + 24, oz + dz),
                                r <= 1.2 ? p.goldBlock : p.lightHellfire);
                    }
                }
            }

            // 8 Radial Solar Crown Pillars & Glowing Braziers (r = 9)
            for (int i = 0; i < 8; i++) {
                double ang = i * (Math.PI / 4.0);
                int px = ox + (int) Math.round(Math.cos(ang) * 9.0);
                int pz = oz + (int) Math.round(Math.sin(ang) * 9.0);
                boolean cardinal = (i % 2 == 0);
                int h = cardinal ? 5 : 4;
                for (int y = 0; y < h; y++) {
                    DungeonBuildHelper.setBlock(level, box, new BlockPos(px, oy + 23 + y, pz),
                            y == h - 1 ? p.lightHellfire : p.hellfire);
                }
                DungeonBuildHelper.setBlock(level, box, new BlockPos(px, oy + 23 + h, pz),
                        cardinal ? p.glowstone : p.goldBlock);
                if (cardinal) {
                    DungeonBuildHelper.setBlock(level, box, new BlockPos(px, oy + 24 + h, pz), p.hellfireWall);
                }
            }

            // Central Hovering Golden Sun Beacon Finial (dy = 25..29)
            DungeonBuildHelper.setBlock(level, box, new BlockPos(ox, oy + 25, oz), p.hellfireWall);
            DungeonBuildHelper.setBlock(level, box, new BlockPos(ox, oy + 26, oz), p.goldBlock);
            DungeonBuildHelper.setBlock(level, box, new BlockPos(ox, oy + 27, oz), p.glowstone);
            DungeonBuildHelper.setBlock(level, box, new BlockPos(ox, oy + 28, oz), p.goldBlock);
            DungeonBuildHelper.setBlock(level, box, new BlockPos(ox, oy + 29, oz), p.lightHellfire);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                DungeonBuildHelper.setBlock(level, box,
                        new BlockPos(ox + d.getStepX(), oy + 27, oz + d.getStepZ()), p.lightHellfire);
            }
        }

        private void buildGrandEntryPorticoAndBridge(WorldGenLevel level, BoundingBox box, int ox, int oy, int oz, Palette p) {
            // 1. Ceremonial Solar Approach Bridge & Forecourt (Z: -33..-24, X: -5..5)
            DungeonBuildHelper.fillBox(level, box, ox - 5, oy, oz - 33, ox + 5, oy, oz - 24, p.hellfire);
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy, oz - 33, ox + 2, oy, oz - 24, p.lightHellfire);
            DungeonBuildHelper.fillBox(level, box, ox, oy, oz - 32, ox, oy, oz - 24, p.goldBlock);
            // Clear open sky above the causeway
            DungeonBuildHelper.fillBox(level, box, ox - 5, oy + 1, oz - 33, ox + 5, oy + 10, oz - 24, p.air);

            // Tapered stone piers supporting the bridge underneath (oy - 4 .. oy - 1)
            DungeonBuildHelper.fillBox(level, box, ox - 4, oy - 1, oz - 32, ox + 4, oy - 1, oz - 24, p.hellfire);
            DungeonBuildHelper.fillBox(level, box, ox - 3, oy - 2, oz - 30, ox + 3, oy - 2, oz - 24, p.holystoneBricks);
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy - 3, oz - 28, ox + 2, oy - 3, oz - 24, p.holystone);
            // Bridge entry descending steps at Z = -34
            for (int dx = -3; dx <= 3; dx++) {
                DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + dx, oy, oz - 34), p.stairsSouth);
            }

            // Balustrades & 4 Solar Brazier Pedestals along the causeway flanks
            for (int dz = -33; dz <= -25; dz++) {
                DungeonBuildHelper.setBlock(level, box, new BlockPos(ox - 5, oy + 1, oz + dz), p.hellfireWall);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + 5, oy + 1, oz + dz), p.hellfireWall);
            }
            for (int bz : new int[]{-32, -26}) {
                for (int bx : new int[]{-5, 5}) {
                    DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + bx, oy + 1, oz + bz), p.hellfire);
                    DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + bx, oy + 2, oz + bz), p.lightHellfire);
                    DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + bx, oy + 3, oz + bz), p.glowstone);
                    DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + bx, oy + 4, oz + bz), p.goldBlock);
                }
            }

            // 2. Monumental Twin-Column Triumphal Sun-Arch Portico Facade (Z: -24..-21, X: -7..7, Y: 0..12)
            for (int px : new int[]{-6, 6}) {
                DungeonBuildHelper.fillBox(level, box, ox + px - 1, oy - 2, oz - 24, ox + px + 1, oy + 9, oz - 22, p.hellfire);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + px, oy + 10, oz - 23), p.lightHellfire);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + px, oy + 11, oz - 23), p.glowstone);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + px, oy + 12, oz - 23), p.goldBlock);
            }
            // Stepped Sun-Arch Pediment spanning between the twin pylons (Y = 7..11)
            DungeonBuildHelper.fillBox(level, box, ox - 5, oy + 7, oz - 24, ox + 5, oy + 8, oz - 22, p.hellfire);
            DungeonBuildHelper.fillBox(level, box, ox - 4, oy + 9, oz - 24, ox + 4, oy + 9, oz - 22, p.lightHellfire);
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy + 10, oz - 24, ox + 2, oy + 10, oz - 22, p.goldBlock);
            DungeonBuildHelper.setBlock(level, box, new BlockPos(ox, oy + 11, oz - 23), p.glowstone);
            // Glowing Rising-Sun Emblem above the doorway arch
            DungeonBuildHelper.setBlock(level, box, new BlockPos(ox, oy + 8, oz - 24), p.goldBlock);
            DungeonBuildHelper.setBlock(level, box, new BlockPos(ox - 1, oy + 8, oz - 24), p.lightHellfire);
            DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + 1, oy + 8, oz - 24), p.lightHellfire);

            // 3. Vaulted Processional Entry Corridor (Z: -23..-17, X: -4..4, Y: -1..7)
            DungeonBuildHelper.fillBox(level, box, ox - 4, oy - 1, oz - 23, ox + 4, oy + 7, oz - 17, p.hellfire);
            DungeonBuildHelper.fillBox(level, box, ox - 3, oy + 1, oz - 23, ox + 3, oy + 6, oz - 17, p.air);
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy, oz - 23, ox + 2, oy, oz - 17, p.lightHellfire);
            DungeonBuildHelper.fillBox(level, box, ox, oy, oz - 23, ox, oy, oz - 17, p.goldBlock);
            // Side arched ceiling ribs & glowing lantern alcoves inside the entry corridor
            for (int dz = -22; dz <= -18; dz += 2) {
                DungeonBuildHelper.setBlock(level, box, new BlockPos(ox - 3, oy + 6, oz + dz), p.lightHellfire);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + 3, oy + 6, oz + dz), p.lightHellfire);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(ox - 4, oy + 3, oz + dz), p.glowstone);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + 4, oy + 3, oz + dz), p.glowstone);
            }
        }

        private void buildNorthVolcanicButtress(WorldGenLevel level, BoundingBox box, int ox, int oy, int oz, Palette p) {
            // Architectural Hellfire & Holystone cladding around the protruding North descent chamber (Z: 17..28)
            DungeonBuildHelper.fillBox(level, box, ox - 7, oy - 2, oz + 17, ox + 7, oy + 9, oz + 27, p.holystone);
            DungeonBuildHelper.fillBox(level, box, ox - 5, oy + 9, oz + 18, ox + 5, oy + 10, oz + 26, p.hellfire);
            DungeonBuildHelper.fillBox(level, box, ox - 3, oy + 11, oz + 19, ox + 3, oy + 11, oz + 25, p.lightHellfire);
            // Decorative rear Hellfire spine fin
            for (int dy = 1; dy <= 10; dy++) {
                DungeonBuildHelper.setBlock(level, box, new BlockPos(ox, oy + dy, oz + 28),
                        (dy % 3 == 0) ? p.lightHellfire : p.hellfire);
            }
            DungeonBuildHelper.setBlock(level, box, new BlockPos(ox, oy + 11, oz + 28), p.goldBlock);
        }

        private void buildBossArenaAndSolarFloor(WorldGenLevel level, BoundingBox box, int ox, int oy, int oz,
                                                 int minX, int maxX, int minZ, int maxZ, BlockPos.MutableBlockPos cursor, Palette p) {
            // Airtight circular Solar Temple Arena (exact same radius 16 & height 20 combat space!)
            // Outer shell extends to r = 17.25, sub-floor at oy - 1, sealed vaulted ceiling at oy + 20..21!
            int shellR = ARENA_RADIUS + 2;
            for (int dx = Math.max(-shellR, minX); dx <= Math.min(shellR, maxX); dx++) {
                for (int dz = Math.max(-shellR, minZ); dz <= Math.min(shellR, maxZ); dz++) {
                    double r = Math.hypot(dx, dz);
                    if (r > ARENA_RADIUS + 1.35) continue;

                    int wx = ox + dx;
                    int wz = oz + dz;
                    boolean isInnerWall = r >= ARENA_RADIUS - 1.0 && r <= ARENA_RADIUS + 0.5;
                    boolean isOuterArmor = r > ARENA_RADIUS + 0.5;

                    // 1. Unbreakable sub-floor backing at oy - 1 (prevents digging up from below!)
                    DungeonBuildHelper.setBlock(level, box, cursor.set(wx, oy - 1, wz), p.lockedHellfire);

                    // 2. Upgraded Helios Astrolabe & 8-Pointed Solar Compass Mosaic Floor at oy (100% flat!)
                    BlockState floorMat = isOuterArmor ? p.lockedHellfire : solarFloorBlock(dx, dz, r, p);
                    DungeonBuildHelper.setBlock(level, box, cursor.set(wx, oy, wz), floorMat);

                    // 3. Circular Temple Walls, Vertical Sun-Ribs, & Sealed Vaulted Ceiling Dome (ZERO open hole!)
                    boolean radialRib = (dx == 0 || dz == 0 || Math.abs(Math.abs(dx) - Math.abs(dz)) <= 1);
                    for (int y = 1; y <= ARENA_HEIGHT + 1; y++) {
                        BlockPos pos = cursor.set(wx, oy + y, wz);
                        if (isOuterArmor) {
                            // Airtight unbreakable outer armor jacket (except South boss tunnel throat)
                            boolean inSouthApproach = (dz < -14 && Math.abs(dx) <= 2 && y <= 5);
                            if (!inSouthApproach) {
                                DungeonBuildHelper.setBlock(level, box, pos, p.lockedHellfire);
                            }
                        } else if (isInnerWall) {
                            boolean accentBand = (y == 1 || y == 6 || y == 12 || y == 18 || y == ARENA_HEIGHT);
                            boolean litRib = radialRib && (y >= 2 && y <= ARENA_HEIGHT - 1);
                            BlockState wallMat = (accentBand || litRib) ? p.lockedLight : p.lockedHellfire;
                            DungeonBuildHelper.setBlock(level, box, pos, wallMat);
                        } else if (y == ARENA_HEIGHT + 1) {
                            // Solid unbreakable upper ceiling armor cap (impossible to dig in from top!)
                            DungeonBuildHelper.setBlock(level, box, pos, p.lockedHellfire);
                        } else if (y == ARENA_HEIGHT) {
                            // Sealed radiant vaulted ceiling medallion (replaces old exploitable open hole!)
                            boolean ceilingPattern = (r <= 3.2) || Math.abs(r - 7.0) <= 0.7 || Math.abs(r - 11.5) <= 0.65
                                    || (radialRib && r <= 14.5);
                            DungeonBuildHelper.setBlock(level, box, pos, ceilingPattern ? p.lockedLight : p.lockedHellfire);
                        } else {
                            DungeonBuildHelper.setBlock(level, box, pos, p.air);
                        }
                    }
                }
            }

            // 4. Unbreakable Boss Doorway Collar (oz - 17 .. oz - 15) so players cannot mine around the doorway!
            DungeonBuildHelper.fillBox(level, box, ox - 4, oy - 1, oz - 17, ox + 4, oy + 7, oz - 15, p.lockedHellfire);
            // Glowing doorway frame trim
            for (int y = 1; y <= 6; y++) {
                DungeonBuildHelper.setBlock(level, box, new BlockPos(ox - 3, oy + y, oz - 17), p.lockedLight);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(ox + 3, oy + y, oz - 17), p.lockedLight);
            }
            DungeonBuildHelper.fillBox(level, box, ox - 3, oy + 6, oz - 17, ox + 3, oy + 6, oz - 15, p.lockedLight);
            // Open entry threshold at oz - 17 & invisible passable Boss Doorway at oz - 16..-15 (seals ONLY when fight starts!)
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy, oz - 17, ox + 2, oy, oz - 15, p.lockedLight);
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy + 1, oz - 17, ox + 2, oy + 5, oz - 17, p.air);
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy + 1, oz - 16, ox + 2, oy + 5, oz - 15, p.bossDoor);
        }

        private BlockState solarFloorBlock(int dx, int dz, double r, Palette p) {
            // Outer wall seat
            if (r >= ARENA_RADIUS - 1.0) {
                return p.lockedHellfire;
            }
            // Central Helios Sunburst Medallion (r <= 3.6)
            if (r <= 1.65) {
                return p.lockedLight;
            }
            if (r <= 2.65) {
                return p.goldBlock;
            }
            if (r <= 3.55) {
                return (Math.abs(dx) == 0 || Math.abs(dz) == 0) ? p.lockedLight : p.polishedBlackstone;
            }

            // Outer Perimeter Ceremonial Ring (r in 13.4 .. 14.9)
            if (r >= 13.4 && r <= 14.85) {
                if (r >= 14.1) {
                    return ((dx + dz) & 1) == 0 ? p.lockedLight : p.gildedBlackstone;
                }
                return p.polishedBlackstone;
            }

            // Mid-Arena Orbital Sundial Ring (r in 8.4 .. 10.2) with 12 golden zodiac hour markers
            if (r >= 8.4 && r <= 10.2) {
                double deg = Math.toDegrees(Math.atan2(dz, dx));
                if (deg < 0) deg += 360.0;
                double nearestHour = Math.round(deg / 30.0) * 30.0;
                double hourDiff = Math.abs(deg - nearestHour);
                if (hourDiff <= 4.5 && r >= 8.8 && r <= 9.8) {
                    return p.goldBlock;
                }
                if (r >= 8.9 && r <= 9.7) {
                    return p.lockedLight;
                }
                return p.gildedBlackstone;
            }

            // 4 Broad Cardinal Processional Avenues (N/S/E/W)
            if (Math.abs(dx) <= 1 || Math.abs(dz) <= 1) {
                if (dx == 0 || dz == 0) {
                    return p.lockedLight;
                }
                return (((Math.abs(dx) + Math.abs(dz)) % 2) == 0) ? p.gildedBlackstone : p.lockedHellfire;
            }

            // 4 Diagonal Sunburst Rays (NE/NW/SE/SW)
            if (Math.abs(Math.abs(dx) - Math.abs(dz)) <= 0.75) {
                return p.lockedLight;
            }

            // Subtle geometric checkered warmth across open solar courtyard quadrants
            if (r > 5.0 && r < 7.5 && ((dx + dz) & 3) == 0) {
                return p.gildedBlackstone;
            }
            return p.lockedHellfire;
        }

        private void buildNorthDescentChamberAndPit(WorldGenLevel level, BoundingBox box, int ox, int oy, int oz,
                                                    int minX, int maxX, int minZ, int maxZ, BlockPos.MutableBlockPos cursor, Palette p) {
            // 1. Airtight Sealed North Descent Chamber (Z: 17..26, X: -6..6, Y: 0..8)
            DungeonBuildHelper.fillBox(level, box, ox - 6, oy, oz + 17, ox + 6, oy + 8, oz + 26, p.lockedHellfire);
            DungeonBuildHelper.fillBox(level, box, ox - 5, oy + 1, oz + 18, ox + 5, oy + 7, oz + 25, p.air);
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy + 1, oz + 15, ox + 2, oy + 4, oz + 17, p.treasureDoor);

            // 2. Volcanic downward pit centered at (ox, oy - 1, oz + 22) + airtight LOCKED_HELLFIRE_STONE outer casing
            BlockState sanctumPortal = ModRegistries.SOLAR_SANCTUM_PORTAL.get().defaultBlockState();
            int pitCenterZ = oz + 22;
            int safetyFloorOffset = -2 - SolarSanctumManager.PIT_DEPTH;
            for (int dy = 0; dy >= safetyFloorOffset - 1; dy--) {
                int wy = oy + dy;
                for (int dx = Math.max(-6, minX); dx <= Math.min(6, maxX); dx++) {
                    for (int dz = Math.max(-5, minZ - 22); dz <= Math.min(5, maxZ - 22); dz++) {
                        int wx = ox + dx;
                        int wz = pitCenterZ + dz;
                        if (wz <= oz + 17 && dy >= 0) {
                            continue; // Keep safe doorway landing strip at oz + 18 intact
                        }
                        double r = Math.hypot(dx, dz);
                        BlockPos pos = cursor.set(wx, wy, wz);
                        if (dy == safetyFloorOffset - 1) {
                            // Unbreakable bottom armor plate under the pit shaft (prevents mining up from underneath!)
                            if (r <= 5.65) {
                                DungeonBuildHelper.setBlock(level, box, pos, p.lockedHellfire);
                            }
                        } else if (dy == safetyFloorOffset) {
                            if (r <= 4.6) {
                                DungeonBuildHelper.setBlock(level, box, pos, p.blackstone);
                            } else if (r <= 5.65) {
                                DungeonBuildHelper.setBlock(level, box, pos, p.lockedHellfire);
                            }
                        } else if (SolarSanctumManager.isPitOpeningBlock(dx, dz)) {
                            if (dy == -1 && dx == 0 && dz == 0) {
                                DungeonBuildHelper.setBlock(level, box, pos, sanctumPortal);
                            } else {
                                DungeonBuildHelper.setBlock(level, box, pos, p.air);
                            }
                        } else if (r <= 4.55) {
                            int hash = Math.abs(wx * 31 + wy * 17 + wz * 13) % 10;
                            BlockState wall;
                            if (dy == 0) {
                                wall = (hash < 4) ? p.magma : p.lockedLight;
                            } else if (r <= 3.75 && hash < 3) {
                                wall = p.magma;
                            } else if (hash == 3 || hash == 4) {
                                wall = p.blackstone;
                            } else {
                                wall = p.stone;
                            }
                            DungeonBuildHelper.setBlock(level, box, pos, wall);
                        } else if (r <= 5.65) {
                            // Airtight LOCKED_HELLFIRE_STONE pit shaft armor jacket!
                            DungeonBuildHelper.setBlock(level, box, pos, p.lockedHellfire);
                        }
                    }
                }
            }
            // Safe landing & return threshold just inside the vault doorway (Z = oz + 18)
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy, oz + 18, ox + 2, oy, oz + 18, p.lockedLight);
        }

        private static final class Palette {
            final BlockState air = Blocks.AIR.defaultBlockState();
            final BlockState holystone = AetherBlocks.HOLYSTONE.get().defaultBlockState();
            final BlockState holystoneBricks = AetherBlocks.HOLYSTONE_BRICKS.get().defaultBlockState();
            final BlockState aetherDirt = AetherBlocks.AETHER_DIRT.get().defaultBlockState();
            final BlockState aetherGrass = AetherBlocks.AETHER_GRASS_BLOCK.get().defaultBlockState();
            final BlockState hellfire = AetherBlocks.HELLFIRE_STONE.get().defaultBlockState();
            final BlockState lightHellfire = AetherBlocks.LIGHT_HELLFIRE_STONE.get().defaultBlockState();
            final BlockState lockedHellfire = AetherBlocks.LOCKED_HELLFIRE_STONE.get().defaultBlockState();
            final BlockState lockedLight = AetherBlocks.LOCKED_LIGHT_HELLFIRE_STONE.get().defaultBlockState();
            final BlockState hellfireWall = AetherBlocks.HELLFIRE_WALL.get().defaultBlockState();
            final BlockState hellfireSlabBottom = AetherBlocks.HELLFIRE_SLAB.get().defaultBlockState()
                    .setValue(SlabBlock.TYPE, SlabType.BOTTOM);
            final BlockState hellfireSlabTop = AetherBlocks.HELLFIRE_SLAB.get().defaultBlockState()
                    .setValue(SlabBlock.TYPE, SlabType.TOP);
            final BlockState stairsSouth = AetherBlocks.HELLFIRE_STAIRS.get().defaultBlockState()
                    .setValue(StairBlock.HALF, Half.BOTTOM).setValue(StairBlock.FACING, Direction.SOUTH);
            final BlockState goldOakLog = AetherBlocks.GOLDEN_OAK_LOG.get().defaultBlockState();
            final BlockState goldOakLeaves = AetherBlocks.GOLDEN_OAK_LEAVES.get().defaultBlockState();
            final BlockState goldBlock = Blocks.GOLD_BLOCK.defaultBlockState();
            final BlockState glowstone = Blocks.GLOWSTONE.defaultBlockState();
            final BlockState polishedBlackstone = Blocks.POLISHED_BLACKSTONE.defaultBlockState();
            final BlockState gildedBlackstone = Blocks.GILDED_BLACKSTONE.defaultBlockState();
            final BlockState stone = Blocks.STONE.defaultBlockState();
            final BlockState magma = Blocks.MAGMA_BLOCK.defaultBlockState();
            final BlockState blackstone = Blocks.BLACKSTONE.defaultBlockState();
            final BlockState bossDoor = DungeonBuildHelper.invisibleDoorway(
                    AetherBlocks.BOSS_DOORWAY_HELLFIRE_STONE.get().defaultBlockState());
            final BlockState treasureDoor = DungeonBuildHelper.sealedDoorway(
                    AetherBlocks.TREASURE_DOORWAY_HELLFIRE_STONE.get().defaultBlockState());
        }
    }
}

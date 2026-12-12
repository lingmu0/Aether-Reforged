package net.xuwu.aetherreforged.worldgen.structure;

import com.aetherteam.aether.block.AetherBlocks;
import com.aetherteam.aether.loot.AetherLoot;
import com.aetherteam.nitrogen.entity.BossRoomTracker;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.entity.sunspirit.FrostSundialCrystalEntity;
import net.xuwu.aetherreforged.entity.sunspirit.RemasteredSunSpiritEntity;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager;

import java.util.ArrayList;
import java.util.Optional;

/**
 * Remastered Gold Dungeon ("Solar Citadel") replacing aether:gold_dungeon.
 * Preserves the iconic Golden Oak spherical floating island silhouette while elevating it with:
 * 1. An orbiting tilted Golden Hellfire Sundial Ring around the island
 * 2. A carved Sundial Entry Portico & Molten Bridge leading into the mountain heart
 * 3. A grand 35x35x22 Open-Oculus Solar Temple housing 4 interactive Frost Sundial Pillars
 *    (with FrostSundialCrystalEntities), the Remastered Sun Spirit, and a Sealed Gold Treasure Vault
 *    with a portal to the Solar Sanctum.
 */
public class SolarCitadelStructure extends Structure {
    public static final com.mojang.serialization.Codec<SolarCitadelStructure> CODEC = simpleCodec(SolarCitadelStructure::new);

    public SolarCitadelStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int blockX = context.chunkPos().getMiddleBlockX();
        int blockZ = context.chunkPos().getMiddleBlockZ();
        int y = 58 + context.random().nextInt(38);
        BlockPos origin = new BlockPos(blockX, y, blockZ);
        return Optional.of(new GenerationStub(origin, builder -> builder.addPiece(new Piece(origin))));
    }

    @Override
    public StructureType<?> type() {
        return ModRegistries.SOLAR_CITADEL_STRUCTURE.get();
    }

    public static final class Piece extends StructurePiece {
        private final BlockPos origin;

        public BlockPos pitCenter() { return origin.offset(0, -1, 22); }

        public boolean inRematchArea(BlockPos pos) {
            int x = pos.getX() - origin.getX(), z = pos.getZ() - origin.getZ(), y = pos.getY() - origin.getY();
            if (y < 0) return y >= -2 - SolarSanctumManager.PIT_DEPTH && Math.abs(z - 22) <= 4
                    && x * x + (z - 22) * (z - 22) <= 4.6 * 4.6;
            return y <= 20 && x * x + z * z <= 16.5 * 16.5
                    || y <= 8 && z >= 17 && z <= 26 && Math.abs(x) <= 6
                    || y <= 4 && z == 16 && Math.abs(x) <= 2;
        }

        public Piece(BlockPos origin) {
            super(ModRegistries.SOLAR_CITADEL_PIECE.get(), 0,
                    new BoundingBox(
                            origin.getX() - 28, origin.getY() - 20, origin.getZ() - 28,
                            origin.getX() + 28, origin.getY() + 28, origin.getZ() + 34));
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

            BlockState air = Blocks.AIR.defaultBlockState();
            BlockState holystone = AetherBlocks.HOLYSTONE.get().defaultBlockState();
            BlockState aetherDirt = AetherBlocks.AETHER_DIRT.get().defaultBlockState();
            BlockState aetherGrass = AetherBlocks.AETHER_GRASS_BLOCK.get().defaultBlockState();
            BlockState hellfire = AetherBlocks.HELLFIRE_STONE.get().defaultBlockState();
            BlockState lightHellfire = AetherBlocks.LIGHT_HELLFIRE_STONE.get().defaultBlockState();
            BlockState lockedHellfire = AetherBlocks.LOCKED_HELLFIRE_STONE.get().defaultBlockState();
            BlockState lockedLight = AetherBlocks.LOCKED_LIGHT_HELLFIRE_STONE.get().defaultBlockState();
            BlockState packedIce = Blocks.PACKED_ICE.defaultBlockState();
            BlockState goldOakLog = AetherBlocks.GOLDEN_OAK_LOG.get().defaultBlockState();
            BlockState goldOakLeaves = AetherBlocks.GOLDEN_OAK_LEAVES.get().defaultBlockState();
            BlockState bossDoor = DungeonBuildHelper.invisibleDoorway(AetherBlocks.BOSS_DOORWAY_HELLFIRE_STONE.get().defaultBlockState());
            BlockState treasureDoor = DungeonBuildHelper.sealedDoorway(AetherBlocks.TREASURE_DOORWAY_HELLFIRE_STONE.get().defaultBlockState());

            // Restrict generation to the active chunk or the rematch bounds.
            int minX = box.minX() - ox, maxX = box.maxX() - ox;
            int minZ = box.minZ() - oz, maxZ = box.maxZ() - oz;
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            if (!(level instanceof net.minecraft.server.level.ServerLevel)) {
                int islandR = 22;
                for (int dx = Math.max(-islandR, minX); dx <= Math.min(islandR, maxX); dx++) {
                    for (int dz = Math.max(-islandR, minZ); dz <= Math.min(islandR, maxZ); dz++) {
                        for (int dy = -16; dy <= 21; dy++) {
                            double ellip = (dx * dx + dz * dz) / (double) (islandR * islandR) + (dy * dy) / (19.0 * 19.0);
                            if (ellip <= 1.0) {
                                BlockPos p = cursor.set(ox + dx, oy + dy, oz + dz);
                                if (dy >= 10 && ellip > 0.86) {
                                    DungeonBuildHelper.setBlock(level, box, p, aetherGrass);
                                } else if (dy >= 8 && ellip > 0.78) {
                                    DungeonBuildHelper.setBlock(level, box, p, aetherDirt);
                                } else {
                                    DungeonBuildHelper.setBlock(level, box, p, holystone);
                                }
                            }
                        }
                    }
                }

                // 2. Orbiting Tilted Golden Sundial Ring around the spherical island!
                for (int deg = 0; deg < 360; deg += 4) {
                    double rad = Math.toRadians(deg);
                    int rx = (int) Math.round(Math.cos(rad) * 26.0);
                    int rz = (int) Math.round(Math.sin(rad) * 26.0);
                    int ry = (int) Math.round(Math.sin(rad) * 7.0) + 4;
                    BlockState ringMat = (deg % 20 == 0) ? lightHellfire : hellfire;
                    DungeonBuildHelper.fillBox(level, box, ox + rx - 1, oy + ry, oz + rz - 1, ox + rx + 1, oy + ry + 1, oz + rz + 1, ringMat);
                }

                // Decorative Golden Oak Trees atop island ridge
                int[][] treeOffsets = {{-12, -10}, {12, -10}, {-14, 8}, {14, 8}, {0, -14}};
                for (int[] t : treeOffsets) {
                    int tx = ox + t[0];
                    int tz = oz + t[1];
                    int ty = oy + 16;
                    for (int y = 0; y < 5; y++) {
                        DungeonBuildHelper.setBlock(level, box, new BlockPos(tx, ty + y, tz), goldOakLog);
                    }
                    DungeonBuildHelper.fillBox(level, box, tx - 2, ty + 3, tz - 2, tx + 2, ty + 5, tz + 2, goldOakLeaves);
                    DungeonBuildHelper.fillBox(level, box, tx - 1, ty + 6, tz - 1, tx + 1, ty + 6, tz + 1, goldOakLeaves);
                }

            }
            // 3. Grand Sundial Entry Tunnel & Molten Bridge (South approach Z: -24..-15, X: -4..4, Y: 0..8)
            DungeonBuildHelper.fillBox(level, box, ox - 4, oy - 1, oz - 24, ox + 4, oy + 7, oz - 14, hellfire);
            DungeonBuildHelper.fillBox(level, box, ox - 3, oy + 1, oz - 24, ox + 3, oy + 6, oz - 14, air);
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy, oz - 24, ox + 2, oy, oz - 14, lightHellfire);

            // 4. Grand Circular Open-Oculus Solar Temple Arena (Center ox, oy, oz; Radius 16; Height 20)
            int arenaR = 16;
            int arenaH = 20;
            for (int dx = Math.max(-arenaR, minX); dx <= Math.min(arenaR, maxX); dx++) {
                for (int dz = Math.max(-arenaR, minZ); dz <= Math.min(arenaR, maxZ); dz++) {
                    double r = Math.hypot(dx, dz);
                    if (r > arenaR + 0.5) {
                        continue;
                    }
                    boolean isWall = r >= arenaR - 1.0;
                    int wx = ox + dx;
                    int wz = oz + dz;

                    // Sunburst Mosaic Floor
                    boolean sunRay = (dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz)) || Math.abs(r - 10.0) < 0.85;
                    DungeonBuildHelper.setBlock(level, box, new BlockPos(wx, oy, wz), sunRay ? lockedLight : lockedHellfire);

                    // Domed Temple Walls & Open Solar Oculus at the zenith (r <= 6 open to sky!)
                    for (int y = 1; y <= arenaH; y++) {
                        BlockPos p = cursor.set(wx, oy + y, wz);
                        if (isWall) {
                            boolean accent = (y % 5 == 0);
                            DungeonBuildHelper.setBlock(level, box, p, accent ? lockedLight : lockedHellfire);
                        } else if (y == arenaH) {
                            if (r > 6.5) {
                                DungeonBuildHelper.setBlock(level, box, p, lockedHellfire);
                            } else {
                                DungeonBuildHelper.setBlock(level, box, p, air);
                            }
                        } else {
                            DungeonBuildHelper.setBlock(level, box, p, air);
                        }
                    }
                }
            }
            // Clear vertical skylight shaft above oculus so real sunlight pours into the Solar Temple!
            for (int dx = Math.max(-6, minX); dx <= Math.min(6, maxX); dx++) {
                for (int dz = Math.max(-6, minZ); dz <= Math.min(6, maxZ); dz++) {
                    if (Math.hypot(dx, dz) <= 6.2) {
                        DungeonBuildHelper.fillBox(level, box, ox + dx, oy + arenaH, oz + dz, ox + dx, oy + 26, oz + dz, air);
                    }
                }
            }

            // Boss Doorway Arch (South Z: -16..-15)
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy + 1, oz - 16, ox + 2, oy + 5, oz - 15, bossDoor);

            // 5. Four Interactive Frost Sundial Pillars around the Solar Temple!
            int[][] frostPillars = {{-9, -9}, {9, -9}, {-9, 9}, {9, 9}};
            for (int[] fp : frostPillars) {
                int px = ox + fp[0];
                int pz = oz + fp[1];
                DungeonBuildHelper.setBlock(level, box, new BlockPos(px, oy + 1, pz), lockedLight);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(px, oy + 2, pz), packedIce);
                DungeonBuildHelper.setBlock(level, box, new BlockPos(px, oy + 3, pz), packedIce);
                BlockPos crystalPos = new BlockPos(px, oy + 4, pz);
                if (box.isInside(crystalPos)) {
                    FrostSundialCrystalEntity crystal = ModRegistries.FROST_SUNDIAL_CRYSTAL.get().create(level.getLevel());
                    if (crystal != null) {
                        crystal.moveTo(px + 0.5, oy + 4.1, pz + 0.5, 0.0F, 0.0F);
                        DungeonBuildHelper.spawnEntityIfInChunk(level, box, crystalPos, crystal);
                    }
                }
            }

            // 6. Sealed North Descent Chamber (Z: 17..26, X: -6..6, Y: 0..8)
            // After defeating the Sun Spirit Acolyte (烈阳巨灵奴仆), this vault reveals a deep volcanic
            // pit shaft matching the BossRush drop chimney, seamlessly transferring falling players
            // into aether_reforged:solar_sanctum to face the true Legendary Sun Spirit!
            DungeonBuildHelper.fillBox(level, box, ox - 6, oy, oz + 17, ox + 6, oy + 8, oz + 26, lockedHellfire);
            DungeonBuildHelper.fillBox(level, box, ox - 5, oy + 1, oz + 18, ox + 5, oy + 7, oz + 25, air);
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy + 1, oz + 15, ox + 2, oy + 4, oz + 17, treasureDoor);

            // Volcanic downward pit centered at (ox, oy - 1, oz + 22) with Immersive-Portal-style
            // live 3D stencil see-through view into the BossRush volcanic chimney & caldera below!
            BlockState stone = Blocks.STONE.defaultBlockState();
            BlockState magma = Blocks.MAGMA_BLOCK.defaultBlockState();
            BlockState blackstone = Blocks.BLACKSTONE.defaultBlockState();
            BlockState sanctumPortal = ModRegistries.SOLAR_SANCTUM_PORTAL.get().defaultBlockState();
            int pitCenterZ = oz + 22;
            int safetyFloorOffset = -2 - SolarSanctumManager.PIT_DEPTH;
            for (int dy = 0; dy >= safetyFloorOffset; dy--) {
                int wy = oy + dy;
                for (int dx = Math.max(-5, minX); dx <= Math.min(5, maxX); dx++) {
                    for (int dz = Math.max(-4, minZ - 22); dz <= Math.min(4, maxZ - 22); dz++) {
                        int wx = ox + dx;
                        int wz = pitCenterZ + dz;
                        if (wz <= oz + 17) {
                            continue; // Keep safe doorway landing strip at oz + 18 completely intact
                        }
                        double r = Math.hypot(dx, dz);
                        BlockPos p = cursor.set(wx, wy, wz);
                        if (dy == safetyFloorOffset) {
                            // Safety floor below the transfer plane.
                            if (r <= 4.6) {
                                DungeonBuildHelper.setBlock(level, box, p, blackstone);
                            }
                        } else if (SolarSanctumManager.isPitOpeningBlock(dx, dz)) {
                            // Open pit interior — single center portal anchor at (ox, oy - 1, oz + 22)
                            if (dy == -1 && dx == 0 && dz == 0) {
                                DungeonBuildHelper.setBlock(level, box, p, sanctumPortal);
                            } else {
                                DungeonBuildHelper.setBlock(level, box, p, air);
                            }
                        } else if (r <= 4.55) {
                            // Organic stone + magma + hellfire rim matching BossRush Y=189 shaft mouth
                            int hash = Math.abs(wx * 31 + wy * 17 + wz * 13) % 10;
                            BlockState wall;
                            if (dy == 0) {
                                wall = (hash < 4) ? magma : lockedLight;
                            } else if (r <= 3.75 && hash < 3) {
                                wall = magma;
                            } else if (hash == 3 || hash == 4) {
                                wall = blackstone;
                            } else {
                                wall = stone;
                            }
                            DungeonBuildHelper.setBlock(level, box, p, wall);
                        } else if (dy < 0 && r <= 5.5) {
                            DungeonBuildHelper.setBlock(level, box, p, holystone);
                        }
                    }
                }
            }
            // Safe landing & return threshold just inside the vault doorway (Z = oz + 18)
            DungeonBuildHelper.fillBox(level, box, ox - 2, oy, oz + 18, ox + 2, oy, oz + 18, lockedLight);

            Vec3 bossSpawnVec = new Vec3(ox + 0.5, oy + 2.5, oz + 0.5);
            AABB arenaBounds = new AABB(
                    ox - arenaR - 1, oy - 1, oz - arenaR - 1,
                    ox + arenaR + 2, oy + arenaH + 4, oz + arenaR + 2);

            // Spawn Sun Spirit Acolyte (烈阳巨灵奴仆) floating in the center of the Solar Temple!
            BlockPos bossAnchor = new BlockPos(ox, oy + 2, oz);
            if (box.isInside(bossAnchor)) {
                RemasteredSunSpiritEntity spirit = ModRegistries.REMASTERED_SUN_SPIRIT.get().create(level.getLevel());
                if (spirit != null) {
                    spirit.moveTo(bossSpawnVec.x, bossSpawnVec.y, bossSpawnVec.z, 180.0F, 0.0F);
                    spirit.setDungeon(new BossRoomTracker<>(spirit, bossSpawnVec, arenaBounds, new ArrayList<>()));
                    spirit.finalizeSpawn(level, level.getCurrentDifficultyAt(bossAnchor), MobSpawnType.STRUCTURE, null, null);
                    DungeonBuildHelper.spawnEntityIfInChunk(level, box, bossAnchor, spirit);
                }
            }
        }
    }
}

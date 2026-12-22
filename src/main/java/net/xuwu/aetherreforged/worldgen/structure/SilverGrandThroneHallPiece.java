package net.xuwu.aetherreforged.worldgen.structure;

import com.aetherteam.aether.block.AetherBlocks;
import com.aetherteam.aether.block.dungeon.TreasureChestBlock;
import com.aetherteam.aether.block.miscellaneous.FacingPillarBlock;
import com.aetherteam.aether.blockentity.TreasureChestBlockEntity;
import com.aetherteam.aether.loot.AetherLoot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.entity.valkyrie.RemasteredValkyrieQueenEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Expanded Silver Dungeon Grand Throne Basilica replacing vanilla rear + boss_room.
 * Features a monumental colonnaded Parthenon-Cathedral exterior, an expanded 36x39
 * completely flat boss arena floor at Y=5, a 3-tier elevated Valkyrie Queen throne
 * dais at Y=8 with the sealed Silver Treasure Shrine nestled cleanly beneath it,
 * and 6 symmetrical Valkyrie Guard pillars framing the open battle floor.
 */
public final class SilverGrandThroneHallPiece extends StructurePiece {
    // Full exterior piece footprint in local unrotated coordinates relative to rearOrigin
    public static final int LOCAL_MIN_X = SilverAcropolisLayout.LOCAL_MIN_X;
    public static final int LOCAL_MAX_X = SilverAcropolisLayout.LOCAL_MAX_X;
    public static final int LOCAL_MIN_Y = SilverAcropolisLayout.LOCAL_MIN_Y;
    public static final int LOCAL_MAX_Y = SilverAcropolisLayout.LOCAL_MAX_Y;
    public static final int LOCAL_MIN_Z = SilverAcropolisLayout.LOCAL_MIN_Z;
    public static final int LOCAL_MAX_Z = SilverAcropolisLayout.LOCAL_MAX_Z;

    // Sealed boss arena shell (walls, floor slab, coffered ceiling)
    public static final int ARENA_MIN_X = SilverAcropolisLayout.ARENA_MIN_X;
    public static final int ARENA_MAX_X = SilverAcropolisLayout.ARENA_MAX_X;
    public static final int ARENA_FLOOR_SLAB_Y = SilverAcropolisLayout.ARENA_FLOOR_SLAB_Y;
    public static final int ARENA_WALK_Y = SilverAcropolisLayout.ARENA_WALK_Y;
    public static final int ARENA_CEILING_Y = SilverAcropolisLayout.ARENA_CEILING_Y;
    public static final int ARENA_MIN_Z = SilverAcropolisLayout.ARENA_MIN_Z;
    public static final int ARENA_MAX_Z = SilverAcropolisLayout.ARENA_MAX_Z;

    // Elevated Royal Throne walking surface (3 blocks higher than the flat combat floor)
    public static final int THRONE_WALK_Y = SilverAcropolisLayout.THRONE_WALK_Y;

    // Symmetrical 6 Guard pillar X/Z & flat combat landing X/Z
    public static final int[] GUARD_PILLAR_X = SilverAcropolisLayout.GUARD_PILLAR_X;
    public static final int[] GUARD_PILLAR_Z = SilverAcropolisLayout.GUARD_PILLAR_Z;
    public static final int GUARD_PERCH_Y = SilverAcropolisLayout.GUARD_PERCH_Y;
    public static final int[] GUARD_LANDING_X = SilverAcropolisLayout.GUARD_LANDING_X;
    public static final int[] GUARD_LANDING_Z = SilverAcropolisLayout.GUARD_LANDING_Z;

    private static final int DEFAULT_BOSS_DOOR_LOCAL_X = 15;

    private final BlockPos rearOrigin;
    private final Rotation rotation;
    private final int bossDoorLocalX;

    public SilverGrandThroneHallPiece(BlockPos rearOrigin, Rotation rotation, int bossDoorLocalX) {
        super(ModRegistries.SILVER_GRAND_THRONE_HALL_PIECE.get(), 0,
                worldBox(rearOrigin, rotation, LOCAL_MIN_X, LOCAL_MIN_Y, LOCAL_MIN_Z, LOCAL_MAX_X, LOCAL_MAX_Y, LOCAL_MAX_Z));
        this.rearOrigin = rearOrigin;
        this.rotation = rotation;
        this.bossDoorLocalX = sanitizeBossDoorX(bossDoorLocalX);
    }

    public SilverGrandThroneHallPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(ModRegistries.SILVER_GRAND_THRONE_HALL_PIECE.get(), tag);
        this.rearOrigin = new BlockPos(tag.getInt("RX"), tag.getInt("RY"), tag.getInt("RZ"));
        this.rotation = Rotation.values()[Math.floorMod(tag.getInt("Rot"), Rotation.values().length)];
        this.bossDoorLocalX = sanitizeBossDoorX(tag.contains("DoorX") ? tag.getInt("DoorX") : DEFAULT_BOSS_DOOR_LOCAL_X);
    }

    private static int sanitizeBossDoorX(int x) {
        return (x == 8 || x == 15 || x == 22) ? x : DEFAULT_BOSS_DOOR_LOCAL_X;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("RX", this.rearOrigin.getX());
        tag.putInt("RY", this.rearOrigin.getY());
        tag.putInt("RZ", this.rearOrigin.getZ());
        tag.putInt("Rot", this.rotation.ordinal());
        tag.putInt("DoorX", this.bossDoorLocalX);
    }

    public BlockPos rearOrigin() {
        return this.rearOrigin;
    }

    public Rotation pieceRotation() {
        return this.rotation;
    }

    public int bossDoorLocalX() {
        return this.bossDoorLocalX;
    }

    public BlockPos toWorld(int lx, int ly, int lz) {
        return toWorld(this.rearOrigin, this.rotation, lx, ly, lz);
    }

    public static BlockPos toWorld(BlockPos rearOrigin, Rotation rotation, int lx, int ly, int lz) {
        return SilverAcropolisLayout.toWorld(rearOrigin, rotation, lx, ly, lz);
    }

    public static BlockPos toLocal(BlockPos rearOrigin, Rotation rotation, BlockPos worldPos) {
        return SilverAcropolisLayout.toLocal(rearOrigin, rotation, worldPos);
    }

    public static Rotation inverseRotation(Rotation rotation) {
        return SilverAcropolisLayout.inverseRotation(rotation);
    }

    public static BoundingBox worldBox(BlockPos rearOrigin, Rotation rotation,
                                       int x0, int y0, int z0, int x1, int y1, int z1) {
        return SilverAcropolisLayout.worldBox(rearOrigin, rotation, x0, y0, z0, x1, y1, z1);
    }

    public BoundingBox arenaBoundingBox() {
        return SilverAcropolisLayout.arenaBoundingBox(this.rearOrigin, this.rotation);
    }

    public AABB roomBounds() {
        return AABB.of(arenaBoundingBox());
    }

    public Vec3 arenaCenter() {
        Vec3 a = Vec3.atBottomCenterOf(toWorld(15, ARENA_WALK_Y, 14));
        Vec3 b = Vec3.atBottomCenterOf(toWorld(16, ARENA_WALK_Y, 15));
        return a.add(b).scale(0.5);
    }

    public Vec3 queenSeat() {
        Vec3 a = Vec3.atBottomCenterOf(toWorld(15, THRONE_WALK_Y, -6));
        Vec3 b = Vec3.atBottomCenterOf(toWorld(16, THRONE_WALK_Y, -6));
        return a.add(b).scale(0.5);
    }

    public BlockPos rematchLanding() {
        return toWorld(15, ARENA_WALK_Y, 24);
    }

    public boolean isInsideTreasureVault(BlockPos worldPos) {
        BlockPos local = toLocal(this.rearOrigin, this.rotation, worldPos);
        return local.getX() >= 13 && local.getX() <= 18
                && local.getY() >= 5 && local.getY() <= 6
                && local.getZ() >= -9 && local.getZ() <= -2;
    }

    public UUID queenId(ServerLevelAccessor level) {
        return arenaEntityId(level, "queen");
    }

    public UUID guardId(ServerLevelAccessor level, int slot) {
        return arenaEntityId(level, "Guard " + slot);
    }

    private UUID arenaEntityId(ServerLevelAccessor level, String role) {
        String key = level.getLevel().dimension().location() + "/" + this.rearOrigin.asLong() + "/" + this.rotation.name();
        return UUID.nameUUIDFromBytes((key + "/" + role).getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                            RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
        Palette p = new Palette(this.rotation);

        // 1. Exterior underside floating-island keel & outer stylobate colonnade (skipped during Rematch arena-only box)
        BoundingBox keelBox = worldBox(this.rearOrigin, this.rotation, LOCAL_MIN_X, LOCAL_MIN_Y, LOCAL_MIN_Z, LOCAL_MAX_X, 3, LOCAL_MAX_Z);
        if (box.intersects(keelBox)) {
            buildUndersideKeel(level, box, p);
        }

        BoundingBox peristyleBox = worldBox(this.rearOrigin, this.rotation, LOCAL_MIN_X, 4, LOCAL_MIN_Z, LOCAL_MAX_X, 26, LOCAL_MAX_Z);
        if (box.intersects(peristyleBox)) {
            buildExteriorPeristyle(level, box, p);
        }

        // 2. Core Boss Arena (flat floor Y=4/walk Y=5, tall clerestory walls, coffered skylight ceiling, elevated throne, vault, 6 pillars)
        BoundingBox arenaBox = arenaBoundingBox();
        if (box.intersects(arenaBox)) {
            buildBossArenaShellAndFloor(level, box, p);
            buildElevatedThroneAndTreasureVault(level, box, p, random);
            buildGuardPillarsAndDoorway(level, box, p);
            buildWingGallery(level, box, p);
        }

        // 3. Upper Cathedral Gable Roof, 4 Corner Bell-Spires, and Central Celestial Glass Lantern Cupola (Y=27..42)
        BoundingBox roofBox = worldBox(this.rearOrigin, this.rotation, LOCAL_MIN_X, 27, LOCAL_MIN_Z, LOCAL_MAX_X, LOCAL_MAX_Y, LOCAL_MAX_Z);
        if (box.intersects(roofBox)) {
            buildCathedralRoofAndSpires(level, box, p);
            buildCelestialCupola(level, box, p);
        }

        // 4. Spawn Valkyrie Queen on her elevated throne + 6 Valkyrie Guards on their flanking pillars
        spawnBossAndGuards(level, box);
    }

    private void buildUndersideKeel(WorldGenLevel level, BoundingBox box, Palette p) {
        // Tapered natural floating-island base under the Grand Basilica so there is no harsh flat slab cutoff
        int[][] layers = {
                // {ly, x0, x1, z0, z1}
                {3, -6, 37, -12, 30},
                {2, -5, 36, -11, 30},
                {1, -3, 34, -9, 30},
                {0, -1, 32, -7, 30},
                {-1, 2, 29, -4, 28},
                {-2, 5, 26, -1, 25},
                {-3, 8, 23, 3, 21},
                {-4, 11, 20, 7, 17},
                {-5, 13, 18, 10, 14}
        };
        for (int[] layer : layers) {
            int ly = layer[0], x0 = layer[1], x1 = layer[2], z0 = layer[3], z1 = layer[4];
            for (int lx = x0; lx <= x1; lx++) {
                for (int lz = z0; lz <= z1; lz++) {
                    // Gently bevel corners for an organic tapered acropolis keel
                    boolean cornerCut = ly <= 2 && ((lx == x0 || lx == x1) && (lz == z0 || lz == z1));
                    if (cornerCut) continue;
                    boolean rim = ly == 3 && (lx == x0 || lx == x1 || lz == z0);
                    BlockState mat = rim ? p.holystoneBricks : p.holystone;
                    setLocal(level, box, lx, ly, lz, mat);
                }
            }
        }
    }

    private void buildExteriorPeristyle(WorldGenLevel level, BoundingBox box, Palette p) {
        // Clear exterior ambulatory air around the arena walls so clouds/terrain never clip into the colonnade
        for (int ly = 5; ly <= 25; ly++) {
            for (int lx = LOCAL_MIN_X; lx <= LOCAL_MAX_X; lx++) {
                for (int lz = LOCAL_MIN_Z; lz <= LOCAL_MAX_Z; lz++) {
                    if (lx >= ARENA_MIN_X && lx <= ARENA_MAX_X && lz >= ARENA_MIN_Z && lz <= ARENA_MAX_Z) continue;
                    setLocal(level, box, lx, ly, lz, p.air);
                }
            }
        }

        // Stylobate podium floor at Y=4 surrounding the Basilica walls
        for (int lx = LOCAL_MIN_X; lx <= LOCAL_MAX_X; lx++) {
            for (int lz = LOCAL_MIN_Z; lz <= LOCAL_MAX_Z; lz++) {
                if (lx >= ARENA_MIN_X && lx <= ARENA_MAX_X && lz >= ARENA_MIN_Z && lz <= ARENA_MAX_Z) continue;
                boolean outerEdge = lx == LOCAL_MIN_X || lx == LOCAL_MAX_X || lz == LOCAL_MIN_Z;
                if (outerEdge) {
                    setLocal(level, box, lx, 4, lz, p.lockedLight);
                } else {
                    setLocal(level, box, lx, 4, lz, p.lockedAngelic);
                }
            }
        }

        // Low outer balustrade along the stylobate edge (between columns)
        for (int lz = -12; lz <= 29; lz++) {
            setLocal(level, box, -6, 5, lz, p.lockedAngelicWall);
            setLocal(level, box, 37, 5, lz, p.lockedAngelicWall);
        }
        for (int lx = -6; lx <= 37; lx++) {
            setLocal(level, box, lx, 5, -12, p.lockedAngelicWall);
        }
        for (int lx = -6; lx <= -1; lx++) {
            setLocal(level, box, lx, 5, 29, p.lockedAngelicWall);
        }
        for (int lx = 32; lx <= 37; lx++) {
            setLocal(level, box, lx, 5, 29, p.lockedAngelicWall);
        }

        // Monumental Double-Height Peristyle Columns (Y=5..24)
        for (int lz = -12; lz <= 28; lz += 4) {
            placeExteriorColumn(level, box, p, -6, lz);
            placeExteriorColumn(level, box, p, 37, lz);
        }
        for (int lx : new int[]{-2, 2, 6, 10, 14, 17, 21, 25, 29, 33}) {
            placeExteriorColumn(level, box, p, lx, -12);
        }
        for (int lx : new int[]{-6, -2, 33, 37}) {
            placeExteriorColumn(level, box, p, lx, 29);
        }

        // Projecting Classical Architrave & Glowing Frieze Cornice (Y=25..26)
        for (int lx = LOCAL_MIN_X; lx <= LOCAL_MAX_X; lx++) {
            for (int lz = LOCAL_MIN_Z; lz <= LOCAL_MAX_Z; lz++) {
                if (lx >= ARENA_MIN_X && lx <= ARENA_MAX_X && lz >= ARENA_MIN_Z && lz <= ARENA_MAX_Z) continue;
                boolean onColonnadeBeam = lx <= -5 || lx >= 36 || lz <= -11 || (lz >= 28 && (lx <= 0 || lx >= 31));
                if (onColonnadeBeam) {
                    boolean triglyph = ((lx + 100) % 4 == 2) || ((lz + 100) % 4 == 0);
                    setLocal(level, box, lx, 25, lz, triglyph ? p.lockedLight : p.lockedAngelic);
                }
                boolean corniceRim = lx == LOCAL_MIN_X || lx == LOCAL_MAX_X || lz == LOCAL_MIN_Z || (lz == 30 && (lx <= -1 || lx >= 32));
                setLocal(level, box, lx, 26, lz, corniceRim ? p.lockedLight : p.lockedAngelic);
            }
        }
    }

    private void placeExteriorColumn(WorldGenLevel level, BoundingBox box, Palette p, int lx, int lz) {
        setLocal(level, box, lx, 5, lz, p.lockedAngelic);
        for (int ly = 6; ly <= 23; ly++) {
            setLocal(level, box, lx, ly, lz, p.lockedPillar);
        }
        setLocal(level, box, lx, 24, lz, p.lockedPillarTop);
    }

    private void buildBossArenaShellAndFloor(WorldGenLevel level, BoundingBox box, Palette p) {
        // 1. Interior clear volume (36 x 21 x 39 open combat hall)
        for (int ly = ARENA_WALK_Y; ly < ARENA_CEILING_Y; ly++) {
            for (int lx = ARENA_MIN_X + 1; lx < ARENA_MAX_X; lx++) {
                for (int lz = ARENA_MIN_Z + 1; lz < ARENA_MAX_Z; lz++) {
                    setLocal(level, box, lx, ly, lz, p.air);
                }
            }
        }

        // 2. Completely FLAT combat floor slab at Y=4 (walking surface Y=5) with radiant marble geometric inlay
        for (int lx = ARENA_MIN_X; lx <= ARENA_MAX_X; lx++) {
            for (int lz = ARENA_MIN_Z; lz <= ARENA_MAX_Z; lz++) {
                BlockState floorMat = isFloorInlayGlow(lx, lz) ? p.lockedLight : p.lockedAngelic;
                setLocal(level, box, lx, ARENA_FLOOR_SLAB_Y, lz, floorMat);
            }
        }

        // 3. Outer Arena Walls (X = -3, 34; Z = -10, 30; Y = 5..25)
        for (int ly = ARENA_WALK_Y; ly < ARENA_CEILING_Y; ly++) {
            for (int lz = ARENA_MIN_Z; lz <= ARENA_MAX_Z; lz++) {
                setLocal(level, box, ARENA_MIN_X, ly, lz, sideWallBlock(ARENA_MIN_X, ly, lz, p));
                setLocal(level, box, ARENA_MAX_X, ly, lz, sideWallBlock(ARENA_MAX_X, ly, lz, p));
            }
            for (int lx = ARENA_MIN_X + 1; lx < ARENA_MAX_X; lx++) {
                setLocal(level, box, lx, ly, ARENA_MIN_Z, northWallBlock(lx, ly, p));
                setLocal(level, box, lx, ly, ARENA_MAX_Z, southWallBlock(lx, ly, p));
            }
        }

        // 4. Coffered Ceiling at Y=26 with central circular Skylight Oculus opening into the Celestial Cupola
        for (int lx = ARENA_MIN_X; lx <= ARENA_MAX_X; lx++) {
            for (int lz = ARENA_MIN_Z; lz <= ARENA_MAX_Z; lz++) {
                double distFromCupola = Math.hypot(lx - 15.5, lz - 14.5);
                if (distFromCupola <= 6.2) {
                    setLocal(level, box, lx, ARENA_CEILING_Y, lz, p.air);
                } else if (distFromCupola <= 7.6) {
                    setLocal(level, box, lx, ARENA_CEILING_Y, lz, p.lockedLight);
                } else {
                    boolean cofferRib = (lx == 3 || lx == 11 || lx == 20 || lx == 28
                            || lz == -2 || lz == 6 || lz == 15 || lz == 23);
                    setLocal(level, box, lx, ARENA_CEILING_Y, lz, cofferRib ? p.lockedLight : p.lockedAngelic);
                }
            }
        }
    }

    // One half of the Valkyrie emblem. The same cut feathers appear above the throne and in the floor.
    private static final String[] WING = {
            "          *",
            "       ***+",
            "    ***++* ",
            "  **+++**  ",
            " *+++**++* ",
            "*++**++**  ",
            "+**++**+*  ",
            " ++**+**   ",
            "  * ***    "
    };

    private void buildWingGallery(WorldGenLevel level, BoundingBox box, Palette p) {
        for (int side : new int[]{-1, 1}) {
            // Glass feathers with a stepped luminous rim, one block in front of the rear wall.
            for (int row = 0; row < WING.length; row++) {
                for (int col = 0; col < WING[row].length(); col++) {
                    char pixel = WING[row].charAt(col);
                    if (pixel == ' ') continue;
                    int x = side < 0 ? 11 - col : 20 + col;
                    setLocal(level, box, x, 20 - row, -9, pixel == '*' ? p.lockedLight : p.lockedQuicksoilGlass);
                }
            }

            // Recessed arcades between the upper windows. Keep guard landings and the flying lane clear.
            int wall = side < 0 ? ARENA_MIN_X + 1 : ARENA_MAX_X - 1;
            for (int z = -7; z <= 25; z += 8) {
                for (int y = 12; y <= 22; y++) {
                    setLocal(level, box, wall, y, z, y == 22 ? p.lockedPillarTop
                            : y == 12 ? p.lockedLight : p.lockedPillar);
                }
                for (int i = 1; i <= 4; i++) {
                    int y = 21 + Math.min(i, 3);
                    if (z - i > ARENA_MIN_Z) setLocal(level, box, wall, y, z - i, p.lockedAngelic);
                    if (z + i < ARENA_MAX_Z) setLocal(level, box, wall, y, z + i, p.lockedAngelic);
                }
            }

            // Pendant lanterns line the galleries, clear of the oculus and high above the six perches.
            int x = side < 0 ? 3 : 28;
            for (int z : GUARD_PILLAR_Z) {
                for (int y = 23; y <= 25; y++) setLocal(level, box, x, y, z, p.lockedAngelicWall);
                setLocal(level, box, x, 22, z, p.lockedPillarTop);
                setLocal(level, box, x, 21, z, p.lockedLight);
                setLocal(level, box, x, 20, z, p.lockedAngelicSlab);
                for (int d : new int[]{-1, 1}) {
                    setLocal(level, box, x + d, 21, z, p.lockedQuicksoilGlass);
                    setLocal(level, box, x, 21, z + d, p.lockedQuicksoilGlass);
                }
            }
        }
    }

    private boolean isFloorInlayGlow(int lx, int lz) {
        if (lx <= ARENA_MIN_X || lx >= ARENA_MAX_X || lz <= ARENA_MIN_Z || lz >= ARENA_MAX_Z) {
            return false;
        }
        // Perimeter glowing border frame
        if (lx == -1 || lx == 32 || lz == -8 || lz == 28) {
            return lx >= -1 && lx <= 32 && lz >= -8 && lz <= 28;
        }
        // Grand central ceremonial runner from boss door approach up to the throne dais
        if (lz >= 0 && lz <= 28) {
            if (lx == 14 || lx == 17) return true;
            if ((lx == 15 || lx == 16) && (lz % 4 == 0)) return true;
        }
        // Central Celestial Arena Mandala centered over (15.5, 14.5)
        double dx = lx - 15.5;
        double dz = lz - 14.5;
        double r = Math.hypot(dx, dz);
        int col = Math.max(lx - 18, 13 - lx);
        int row = lz - 10;
        if (row >= 0 && row < WING.length && col >= 0 && col < WING[row].length()) {
            return WING[row].charAt(col) == '*';
        }
        if (Math.abs(r - 11.5) <= .52 || Math.abs(dx) + Math.abs(dz) == 3 || r <= 1) return true;
        // Plinth glow ring under each of the 6 Guard Pillars
        for (int px : GUARD_PILLAR_X) {
            for (int pz : GUARD_PILLAR_Z) {
                int manhattan = Math.abs(lx - px) + Math.abs(lz - pz);
                if (manhattan == 1) return true;
            }
        }
        // Subtle radiant pedestal inside the under-throne Treasure Shrine
        return (lx == 15 || lx == 16) && lz == -5;
    }

    private BlockState sideWallBlock(int lx, int ly, int lz, Palette p) {
        // Horizontal architectural frieze bands
        if (ly == 12 || ly == 23) {
            return p.lockedLight;
        }
        // Four tall arched Clerestory Locked Quicksoil Glass bays along each side wall (Y=14..21)
        if (ly >= 14 && ly <= 21) {
            int[][] bays = {{-5, -1}, {3, 7}, {11, 15}, {19, 23}};
            for (int[] bay : bays) {
                if (lz >= bay[0] && lz <= bay[1]) {
                    boolean archCorner = ly == 21 && (lz == bay[0] || lz == bay[1]);
                    return archCorner ? p.lockedLight : p.lockedQuicksoilGlass;
                }
            }
        }
        // Lower wall subtle vertical pilasters & Aether weathering
        if (ly >= 5 && ly <= 11 && ((lz + 100) % 6 == 2)) {
            return ly == 11 ? p.lockedLight : p.lockedAngelic;
        }
        return weatheredLocked(lx, ly, lz, p);
    }

    private BlockState northWallBlock(int lx, int ly, Palette p) {
        if (ly == 12 || ly == 23) {
            return p.lockedLight;
        }
        // Grand Arched Celestial Rose Window behind the Queen's Throne (X=11..20, Y=14..21)
        if (ly >= 14 && ly <= 21 && lx >= 11 && lx <= 20) {
            double rx = (lx - 15.5) / 4.8;
            double ry = (ly - 17.5) / 4.2;
            double dist = rx * rx + ry * ry;
            if (dist <= 0.92) {
                // Golden sun-cross tracery inside the rose window
                if (ly == 17 || lx == 15 || lx == 16) return p.lockedLight;
                return p.lockedQuicksoilGlass;
            }
            if (dist <= 1.25) {
                return p.lockedLight;
            }
        }
        // Flanking upper clerestory lancets (X=1..4 and X=27..30, Y=15..20)
        if (ly >= 15 && ly <= 20 && ((lx >= 1 && lx <= 4) || (lx >= 27 && lx <= 30))) {
            boolean archCorner = ly == 20 && (lx == 1 || lx == 4 || lx == 27 || lx == 30);
            return archCorner ? p.lockedLight : p.lockedQuicksoilGlass;
        }
        return weatheredLocked(lx, ly, ARENA_MIN_Z, p);
    }

    private BlockState southWallBlock(int lx, int ly, Palette p) {
        if (ly == 12 || ly == 23) {
            return p.lockedLight;
        }
        return weatheredLocked(lx, ly, ARENA_MAX_Z, p);
    }

    private BlockState weatheredLocked(int lx, int ly, int lz, Palette p) {
        int hash = Math.floorMod(lx * 31337 + ly * 7919 + lz * 104729, 20);
        return (hash == 0 && ly >= 6 && ly <= 24) ? p.lockedLight : p.lockedAngelic;
    }

    private void buildElevatedThroneAndTreasureVault(WorldGenLevel level, BoundingBox box, Palette p, RandomSource random) {
        // 1. Solid masonry base for the 3-tier Royal Throne Dais (Y=5..7)
        // Left & Right Grand Staircases occupy X=9..12 and X=19..22, climbing Z=0 -> -4 up to Y=7 (walk Y=8)
        for (int lx = 9; lx <= 22; lx++) {
            for (int lz = -9; lz <= -1; lz++) {
                boolean isVaultInterior = lx >= 14 && lx <= 17 && lz >= -8 && lz <= -3;
                boolean isVaultDoorway = lx >= 14 && lx <= 17 && lz == -2;

                // Tier 1 core (Y=5)
                if (lz <= -1 && !isVaultInterior && !isVaultDoorway) {
                    if (lx <= 12 || lx >= 19 || lz <= -2) {
                        setLocal(level, box, lx, 5, lz, p.lockedAngelic);
                    }
                }
                // Tier 2 core (Y=6)
                if (lz <= -2 && !isVaultInterior && !isVaultDoorway) {
                    if (lx <= 12 || lx >= 19 || lz <= -2) {
                        setLocal(level, box, lx, 6, lz, p.lockedAngelic);
                    }
                }
                // Tier 3 Royal Throne Deck (Y=7, walking surface Y=8 — 100% unbreakable over the under-throne vault!)
                boolean onDeck = (lz <= -5) || (lx >= 13 && lx <= 18 && lz <= -2);
                if (onDeck) {
                    BlockState deckMat = p.lockedAngelic;
                    if (lx == 15 || lx == 16) {
                        if (lz >= -7 && lz <= -2) deckMat = p.lockedLight;
                    } else if ((lx == 14 || lx == 17) && lz >= -8 && lz <= -2) {
                        deckMat = p.lockedLight;
                    } else if (lz == -5 && (lx == 9 || lx == 22)) {
                        deckMat = p.lockedLight;
                    }
                    setLocal(level, box, lx, 7, lz, deckMat);
                }
            }
        }

        // Clear any stray blocks inside the under-throne Silver Treasure Shrine (X=14..17, Y=5..6, Z=-8..-3)
        for (int ly = 5; ly <= 6; ly++) {
            for (int lx = 14; lx <= 17; lx++) {
                for (int lz = -8; lz <= -3; lz++) {
                    setLocal(level, box, lx, ly, lz, p.air);
                }
            }
        }
        // Glowing back accent inside the shrine
        setLocal(level, box, 15, 5, -9, p.lockedLight);
        setLocal(level, box, 16, 5, -9, p.lockedLight);
        setLocal(level, box, 15, 6, -9, p.lockedLight);
        setLocal(level, box, 16, 6, -9, p.lockedLight);

        // Sealed Silver Treasure Shrine Doorway (flush with flat Y=5 floor, directly beneath the Throne Balcony!)
        for (int ly = 5; ly <= 6; ly++) {
            for (int lx = 14; lx <= 17; lx++) {
                setLocal(level, box, lx, ly, -2, p.treasureDoor);
            }
        }
        // Shrine doorway flanking pilasters
        for (int ly = 5; ly <= 6; ly++) {
            setLocal(level, box, 13, ly, -2, p.lockedPillar);
            setLocal(level, box, 18, ly, -2, p.lockedPillar);
        }
        setLocal(level, box, 13, 7, -2, p.lockedLight);
        setLocal(level, box, 18, 7, -2, p.lockedLight);

        // Place Silver Treasure Chest inside the under-throne shrine (facing SOUTH toward the arena!)
        BlockPos chestPos = toWorld(15, 5, -5);
        if (box.isInside(chestPos)) {
            BlockState chestState = AetherBlocks.TREASURE_CHEST.get().defaultBlockState()
                    .setValue(TreasureChestBlock.FACING, this.rotation.rotate(Direction.SOUTH));
            level.setBlock(chestPos, chestState, 2);
            BlockEntity be = level.getBlockEntity(chestPos);
            if (be instanceof TreasureChestBlockEntity chest) {
                chest.setKind(new ResourceLocation("aether", "silver"));
                chest.setLocked(true);
                chest.setLootTable(AetherLoot.SILVER_DUNGEON_REWARD, random.nextLong());
            }
        }

        // 2. Smooth flanking marble stairs ascending to the Elevated Throne Deck (Left X=9..12, Right X=19..22)
        for (int side = 0; side < 2; side++) {
            int sx0 = side == 0 ? 9 : 19;
            int sx1 = side == 0 ? 12 : 22;
            for (int lx = sx0; lx <= sx1; lx++) {
                // Step 1 (Y=5 at Z=0) -> Tier 1 landing (Z=-1, Y=5)
                setLocal(level, box, lx, 5, 0, p.lockedStairsNorth);
                // Step 2 (Y=6 at Z=-2) -> Tier 2 landing (Z=-3, Y=6)
                setLocal(level, box, lx, 6, -2, p.lockedStairsNorth);
                // Step 3 (Y=7 at Z=-4) -> Throne Deck (Z=-9..-5, Y=7, walk Y=8)
                setLocal(level, box, lx, 7, -4, p.lockedStairsNorth);
            }
        }

        // Flanking Staircase Marble Balustrades & Golden Lantern Newel Posts (X=8 & X=23)
        for (int bx : new int[]{8, 23}) {
            for (int lz = -9; lz <= 0; lz++) {
                int topY = lz <= -4 ? 7 : (lz <= -2 ? 6 : 5);
                for (int ly = 5; ly <= topY; ly++) {
                    setLocal(level, box, bx, ly, lz, ly == topY ? p.lockedLight : p.lockedAngelic);
                }
                if (lz == -8 || lz == -5 || lz == 0) {
                    setLocal(level, box, bx, topY + 1, lz, p.lockedPillar);
                    setLocal(level, box, bx, topY + 2, lz, p.lockedPillarTop);
                    if (lz == 0 || lz == -8) {
                        setLocal(level, box, bx, topY + 3, lz, p.lockedLight);
                    }
                } else {
                    setLocal(level, box, bx, topY + 1, lz, p.lockedAngelicWall);
                }
            }
        }

        // 3. Sovereign Valkyrie Throne Chair (X=13..18, Z=-8..-7, standing atop Y=7 deck)
        // High gilded backrest at Z=-8
        for (int ly = 8; ly <= 11; ly++) {
            setLocal(level, box, 14, ly, -8, p.lockedLight);
            setLocal(level, box, 15, ly, -8, p.lockedAngelic);
            setLocal(level, box, 16, ly, -8, p.lockedAngelic);
            setLocal(level, box, 17, ly, -8, p.lockedLight);
        }
        // Radiant winged crown crest atop the throne backrest
        setLocal(level, box, 14, 11, -8, p.lockedLight);
        setLocal(level, box, 17, 11, -8, p.lockedLight);
        setLocal(level, box, 15, 12, -8, p.lockedLight);
        setLocal(level, box, 16, 12, -8, p.lockedLight);
        setLocal(level, box, 15, 13, -8, p.lockedLight);
        setLocal(level, box, 16, 13, -8, p.lockedLight);
        // Twin flanking throne spire columns at (13, -8) & (18, -8)
        for (int tx : new int[]{13, 18}) {
            for (int ly = 8; ly <= 12; ly++) {
                setLocal(level, box, tx, ly, -8, p.lockedPillar);
            }
            setLocal(level, box, tx, 13, -8, p.lockedPillarTop);
            // Sculpted throne armrests at Z=-7
            setLocal(level, box, tx, 8, -7, p.lockedLight);
            setLocal(level, box, tx, 9, -7, p.lockedAngelicSlab);
        }
        // Royal seat cushion backing at Z=-7 (high half against NORTH backrest Z=-8, open low seat facing SOUTH)
        setLocal(level, box, 14, 8, -7, p.lockedStairsNorth);
        setLocal(level, box, 15, 8, -7, p.lockedStairsNorth);
        setLocal(level, box, 16, 8, -7, p.lockedStairsNorth);
        setLocal(level, box, 17, 8, -7, p.lockedStairsNorth);
    }

    private void buildGuardPillarsAndDoorway(WorldGenLevel level, BoundingBox box, Palette p) {
        // 6 Symmetrical Valkyrie Guard Pillars rising cleanly from the flat Y=4 floor (Y=5..8 -> Guard perches at Y=9)
        for (int px : GUARD_PILLAR_X) {
            for (int pz : GUARD_PILLAR_Z) {
                for (int ly = 5; ly <= 7; ly++) {
                    setLocal(level, box, px, ly, pz, p.lockedPillar);
                }
                setLocal(level, box, px, 8, pz, p.lockedPillarTop);
            }
        }

        // Boss Doorway on South Wall (Z=30, X=bossDoorLocalX..bossDoorLocalX+1, Y=5..6)
        int dx = this.bossDoorLocalX;
        for (int ly = 5; ly <= 6; ly++) {
            setLocal(level, box, dx, ly, ARENA_MAX_Z, p.bossDoor);
            setLocal(level, box, dx + 1, ly, ARENA_MAX_Z, p.bossDoor);
        }
        // Grand Interior Triumphal Arch framing the Boss Doorway at Z=29
        for (int ly = 5; ly <= 7; ly++) {
            setLocal(level, box, dx - 1, ly, 29, p.lockedPillar);
            setLocal(level, box, dx + 2, ly, 29, p.lockedPillar);
        }
        setLocal(level, box, dx - 1, 8, 29, p.lockedPillarTop);
        setLocal(level, box, dx + 2, 8, 29, p.lockedPillarTop);
        for (int lx = dx - 1; lx <= dx + 2; lx++) {
            setLocal(level, box, lx, 7, ARENA_MAX_Z, p.lockedLight);
            setLocal(level, box, lx, 9, 29, p.lockedLight);
        }
        setLocal(level, box, dx, 8, 29, p.lockedLight);
        setLocal(level, box, dx + 1, 8, 29, p.lockedLight);
        setLocal(level, box, dx, 10, 29, p.lockedLight);
        setLocal(level, box, dx + 1, 10, 29, p.lockedLight);
    }

    private void buildCathedralRoofAndSpires(WorldGenLevel level, BoundingBox box, Palette p) {
        // 1. Pitched Stepped Cathedral Gable Roof (Y=27..34, Z=-12..30), 100% locked unbreakable masonry
        for (int step = 0; step <= 7; step++) {
            int ly = 27 + step;
            int x0 = -5 + step * 2;
            int x1 = 36 - step * 2;
            for (int lz = -12; lz <= 30; lz++) {
                for (int lx = x0; lx <= x1; lx++) {
                    double distFromCupola = Math.hypot(lx - 15.5, lz - 14.5);
                    if (distFromCupola <= 7.8) continue;

                    boolean outerSlope = (lx == x0 || lx == x1);
                    boolean northPediment = (lz == -12);
                    boolean ridge = (step == 7 && (lx == 15 || lx == 16));
                    if (outerSlope) {
                        setLocal(level, box, lx, ly, lz, lx == x0 ? p.lockedStairsEast : p.lockedStairsWest);
                    } else if (northPediment) {
                        boolean sunEmblem = (step >= 3 && step <= 5 && lx >= 14 && lx <= 17);
                        setLocal(level, box, lx, ly, lz, sunEmblem ? p.lockedLight : p.lockedAngelic);
                    } else if (ridge) {
                        setLocal(level, box, lx, ly, lz, p.lockedLight);
                    } else {
                        // Hollow interior attic above Y=27 except locked shell & gable walls
                        boolean shell = (lx <= x0 + 2 || lx >= x1 - 2 || lz == -11 || lz == 30 || step == 7);
                        if (shell) {
                            setLocal(level, box, lx, ly, lz, p.lockedAngelic);
                        }
                    }
                }
            }
        }
        // Roof spine cresting along Z=-12..5 and Z=24..30 at Y=35
        for (int lz = -12; lz <= 30; lz++) {
            if (Math.abs(lz - 14.5) <= 8.5) continue;
            BlockState crest = (lz == -12 || lz == 30 || (lz % 4 == 0)) ? p.lockedAngelicWall : p.lockedAngelicSlab;
            setLocal(level, box, 15, 35, lz, crest);
            setLocal(level, box, 16, 35, lz, crest);
        }
        // North Pediment Peak Acroterion Finial
        setLocal(level, box, 15, 35, -12, p.lockedLight);
        setLocal(level, box, 16, 35, -12, p.lockedLight);
        setLocal(level, box, 15, 36, -12, p.lockedAngelicWall);
        setLocal(level, box, 16, 36, -12, p.lockedAngelicWall);

        // 2. Four Corner Celestial Bell-Spire Turrets (Y=27..36)
        int[][] corners = {{-5, -11}, {36, -11}, {-5, 28}, {36, 28}};
        for (int[] c : corners) {
            int cx = c[0], cz = c[1];
            // 3x3 plinth base (Y=27..28)
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    boolean edge = Math.abs(dx) == 1 || Math.abs(dz) == 1;
                    setLocal(level, box, cx + dx, 27, cz + dz, p.lockedAngelic);
                    setLocal(level, box, cx + dx, 28, cz + dz, edge ? p.lockedLight : p.lockedAngelic);
                }
            }
            // Open 4-column belfry lantern (Y=29..32)
            for (int ly = 29; ly <= 32; ly++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        boolean cornerCol = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                        if (cornerCol) {
                            setLocal(level, box, cx + dx, ly, cz + dz, ly == 32 ? p.lockedPillarTop : p.lockedPillar);
                        } else if (dx == 0 && dz == 0 && (ly == 30 || ly == 31)) {
                            setLocal(level, box, cx, ly, cz, p.lockedLight);
                        } else {
                            setLocal(level, box, cx + dx, ly, cz + dz, p.air);
                        }
                    }
                }
            }
            // Stepped spire cap & pinnacle (Y=33..36)
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    setLocal(level, box, cx + dx, 33, cz + dz, (dx == 0 && dz == 0) ? p.lockedLight : p.lockedAngelic);
                }
            }
            setLocal(level, box, cx, 34, cz, p.lockedLight);
            setLocal(level, box, cx, 35, cz, p.lockedLight);
            setLocal(level, box, cx, 36, cz, p.lockedAngelicWall);
        }
    }

    private void buildCelestialCupola(WorldGenLevel level, BoundingBox box, Palette p) {
        double cx = 15.5;
        double cz = 14.5;

        // 1. Octagonal Lantern Drum (Y=27..32): locked pillar ribs + locked luminous Quicksoil Glass clerestory
        for (int ly = 27; ly <= 32; ly++) {
            for (int lx = 7; lx <= 24; lx++) {
                for (int lz = 6; lz <= 23; lz++) {
                    double dx = lx - cx;
                    double dz = lz - cz;
                    double r = Math.hypot(dx, dz);
                    if (r < 6.4) {
                        setLocal(level, box, lx, ly, lz, p.air);
                    } else if (r <= 7.8) {
                        if (ly == 27 || ly == 32) {
                            setLocal(level, box, lx, ly, lz, p.lockedLight);
                        } else {
                            // 8 radial ribs (cardinals + 45 deg diagonals) in LOCKED_PILLAR, locked glass windows between
                            double angle = Math.atan2(dz, dx);
                            double sector = Math.abs(((angle / (Math.PI / 4.0)) - Math.round(angle / (Math.PI / 4.0))));
                            if (sector < 0.14) {
                                setLocal(level, box, lx, ly, lz, ly == 31 ? p.lockedPillarTop : p.lockedPillar);
                            } else {
                                setLocal(level, box, lx, ly, lz, p.lockedQuicksoilGlass);
                            }
                        }
                    }
                }
            }
        }

        // 2. Curved Ribbed Celestial Glass Dome (Y=33..38) — 100% locked unbreakable!
        double[] domeRadii = {7.2, 6.4, 5.4, 4.3, 3.1, 1.9};
        for (int i = 0; i < domeRadii.length; i++) {
            int ly = 33 + i;
            double outerR = domeRadii[i];
            double innerR = Math.max(0.0, outerR - 1.25);
            for (int lx = 8; lx <= 23; lx++) {
                for (int lz = 7; lz <= 22; lz++) {
                    double dx = lx - cx;
                    double dz = lz - cz;
                    double r = Math.hypot(dx, dz);
                    if (r < innerR) {
                        setLocal(level, box, lx, ly, lz, p.air);
                    } else if (r <= outerR) {
                        boolean cardinalRib = Math.abs(dx) <= 0.7 || Math.abs(dz) <= 0.7
                                || Math.abs(Math.abs(dx) - Math.abs(dz)) <= 0.85;
                        BlockState mat = (i == domeRadii.length - 1) ? p.lockedLight
                                : (cardinalRib ? p.lockedAngelic : p.lockedQuicksoilGlass);
                        setLocal(level, box, lx, ly, lz, mat);
                    }
                }
            }
        }

        // 3. Crown Lantern Finial (Y=39..42) — sealed with unbreakable locked masonry!
        for (int lx = 15; lx <= 16; lx++) {
            for (int lz = 14; lz <= 15; lz++) {
                setLocal(level, box, lx, 39, lz, p.lockedLight);
                setLocal(level, box, lx, 40, lz, p.lockedLight);
                setLocal(level, box, lx, 41, lz, p.lockedAngelic);
            }
        }
        setLocal(level, box, 15, 42, 14, p.lockedAngelicWall);
        setLocal(level, box, 16, 42, 15, p.lockedAngelicWall);
    }

    private void spawnBossAndGuards(WorldGenLevel level, BoundingBox box) {
        UUID queenId = queenId(level);
        Vec3 center = arenaCenter();
        AABB bounds = roomBounds();

        // Spawn Valkyrie Queen enthroned on her elevated dais
        BlockPos queenAnchor = toWorld(15, THRONE_WALK_Y, -6);
        if (box.isInside(queenAnchor) && level.getLevel().getEntity(queenId) == null) {
            RemasteredValkyrieQueenEntity queen = ModRegistries.REMASTERED_VALKYRIE_QUEEN.get().create(level.getLevel());
            if (queen != null) {
                queen.setUUID(queenId);
                float yaw = this.rotation.rotate(Direction.SOUTH).toYRot();
                Vec3 seat = queenSeat();
                queen.moveTo(seat.x, seat.y, seat.z, yaw, 0.0F);
                queen.configureThrone(seat, yaw, bounds, center);
                queen.finalizeSpawn(level, level.getCurrentDifficultyAt(queenAnchor), MobSpawnType.STRUCTURE, null, null);
                queen.setPersistenceRequired();
                level.addFreshEntityWithPassengers(queen);
            }
        }

        // Spawn 6 Valkyrie Guards on their 6 symmetrical pillars
        for (int pair = 0; pair < GUARD_PILLAR_Z.length; pair++) {
            for (int side = 0; side < 2; side++) {
                int slot = pair * 2 + side;
                BlockPos perchBlock = toWorld(GUARD_PILLAR_X[side], GUARD_PERCH_Y, GUARD_PILLAR_Z[pair]);
                if (!box.isInside(perchBlock)) {
                    continue;
                }
                UUID guardId = arenaEntityId(level, "Guard " + slot);
                if (level.getLevel().getEntity(guardId) != null) {
                    continue;
                }
                ValkyrieGuardEntity guard = ModRegistries.VALKYRIE_GUARD.get().create(level.getLevel());
                if (guard != null) {
                    guard.setUUID(guardId);
                    Vec3 perch = Vec3.atBottomCenterOf(perchBlock);
                    Vec3 landing = Vec3.atBottomCenterOf(toWorld(GUARD_LANDING_X[side], ARENA_WALK_Y, GUARD_LANDING_Z[pair]));
                    guard.assignPerch(queenId, slot, perch, center, landing);
                    guard.finalizeSpawn(level, level.getCurrentDifficultyAt(perchBlock), MobSpawnType.STRUCTURE, null, null);
                    guard.setArchetype(ValkyrieGuardEntity.GuardArchetype.byId(slot));
                    level.addFreshEntityWithPassengers(guard);
                }
            }
        }
    }

    private void setLocal(WorldGenLevel level, BoundingBox box, int lx, int ly, int lz, BlockState state) {
        BlockPos pos = toWorld(lx, ly, lz);
        if (box.isInside(pos)) {
            level.setBlock(pos, state, 2);
        }
    }

    private static final class Palette {
        final BlockState air = Blocks.AIR.defaultBlockState();
        final BlockState lockedAngelic = AetherBlocks.LOCKED_ANGELIC_STONE.get().defaultBlockState();
        final BlockState lockedLight = AetherBlocks.LOCKED_LIGHT_ANGELIC_STONE.get().defaultBlockState();
        final BlockState lockedPillar = ModRegistries.LOCKED_PILLAR.get().defaultBlockState();
        final BlockState lockedPillarTop = ModRegistries.LOCKED_PILLAR_TOP.get().defaultBlockState()
                .setValue(FacingPillarBlock.FACING, Direction.UP);
        final BlockState lockedQuicksoilGlass = ModRegistries.LOCKED_QUICKSOIL_GLASS.get().defaultBlockState();
        final BlockState lockedAngelicWall = ModRegistries.LOCKED_ANGELIC_WALL.get().defaultBlockState();
        final BlockState lockedAngelicSlab = ModRegistries.LOCKED_ANGELIC_SLAB.get().defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        final BlockState holystone = AetherBlocks.HOLYSTONE.get().defaultBlockState();
        final BlockState holystoneBricks = AetherBlocks.HOLYSTONE_BRICKS.get().defaultBlockState();
        final BlockState bossDoor = DungeonBuildHelper.invisibleDoorway(
                AetherBlocks.BOSS_DOORWAY_ANGELIC_STONE.get().defaultBlockState());
        final BlockState treasureDoor = DungeonBuildHelper.sealedDoorway(
                AetherBlocks.TREASURE_DOORWAY_ANGELIC_STONE.get().defaultBlockState());
        final BlockState lockedStairsNorth;
        final BlockState lockedStairsEast;
        final BlockState lockedStairsWest;

        Palette(Rotation rotation) {
            BlockState baseStairs = ModRegistries.LOCKED_ANGELIC_STAIRS.get().defaultBlockState()
                    .setValue(StairBlock.HALF, Half.BOTTOM);
            this.lockedStairsNorth = baseStairs.setValue(StairBlock.FACING, Direction.NORTH).rotate(rotation);
            this.lockedStairsEast = baseStairs.setValue(StairBlock.FACING, Direction.EAST).rotate(rotation);
            this.lockedStairsWest = baseStairs.setValue(StairBlock.FACING, Direction.WEST).rotate(rotation);
        }
    }
}

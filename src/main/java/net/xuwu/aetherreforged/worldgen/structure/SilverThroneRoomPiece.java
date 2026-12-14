package net.xuwu.aetherreforged.worldgen.structure;

import com.aetherteam.aether.block.AetherBlocks;
import com.aetherteam.aether.blockentity.TreasureChestBlockEntity;
import com.aetherteam.aether.loot.AetherLoot;
import com.aetherteam.aether.world.processor.BorderBoxPosTest;
import com.aetherteam.aether.world.structurepiece.AetherTemplateStructurePiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.AlwaysTrueTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.ProcessorRule;
import net.minecraft.world.level.levelgen.structure.templatesystem.RandomBlockMatchTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.entity.valkyrie.RemasteredValkyrieQueenEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

public final class SilverThroneRoomPiece extends AetherTemplateStructurePiece {
    public static final ResourceLocation TEMPLATE = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "silver_dungeon/throne_room");
    private static final BlockPos ARENA_CENTER = new BlockPos(10, 3, 16);
    private static final int[] LANDING_ROWS = {20, 16, 12};

    public SilverThroneRoomPiece(StructureTemplateManager manager, BlockPos origin, Rotation rotation,
                                 Holder<StructureProcessorList> processors) {
        super(ModRegistries.SILVER_THRONE_ROOM_PIECE.get(), manager, TEMPLATE,
                roomSettings(manager, TEMPLATE).setRotation(rotation), origin, processors);
    }

    public SilverThroneRoomPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(ModRegistries.SILVER_THRONE_ROOM_PIECE.get(), context.registryAccess(), tag,
                context.structureTemplateManager(), template -> roomSettings(context.structureTemplateManager(), template));
    }

    public BlockPos rematchLanding() {
        return templatePosition().offset(StructureTemplate.calculateRelativePosition(placeSettings(), ARENA_CENTER));
    }

    private static StructurePlaceSettings roomSettings(StructureTemplateManager manager, ResourceLocation template) {
        // Keep SilverBossRoom's original border weathering and use the same data-pack processor list.
        var size = manager.getOrCreate(template).getSize();
        RuleProcessor weathering = new RuleProcessor(List.of(new ProcessorRule(
                new RandomBlockMatchTest(AetherBlocks.LOCKED_ANGELIC_STONE.get(), 0.05F),
                AlwaysTrueTest.INSTANCE, new BorderBoxPosTest(0, 1, 0, size.getX() - 1, size.getY() - 1, size.getZ() - 1),
                AetherBlocks.LOCKED_LIGHT_ANGELIC_STONE.get().defaultBlockState())));
        return new StructurePlaceSettings().addProcessor(weathering).setIgnoreEntities(true);
    }

    // TemplateStructurePiece stores its active chunk box on the piece's shared placement settings.
    @Override
    public synchronized void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                                         RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        super.postProcess(level, structures, generator, random, box, chunk, pivot);
    }

    @Override
    protected void handleDataMarker(String marker, BlockPos pos, ServerLevelAccessor level, RandomSource random,
                                    BoundingBox box) {
        if (!box.isInside(pos)) {
            return;
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        if (marker.equals("Treasure Chest")) {
            BlockPos chest = pos.below();
            if (level.getBlockEntity(chest) instanceof RandomizableContainerBlockEntity container) {
                container.setLootTable(AetherLoot.SILVER_DUNGEON_REWARD, random.nextLong());
            }
            TreasureChestBlockEntity.setDungeonType(level, chest, ResourceLocation.fromNamespaceAndPath("aether", "silver"));
            return;
        }

        UUID queenId = queenId(level);
        Vec3 center = Vec3.atBottomCenterOf(templatePosition().offset(
                StructureTemplate.calculateRelativePosition(placeSettings(), ARENA_CENTER)));
        if (marker.equals("Queen Throne")) {
            RemasteredValkyrieQueenEntity queen = ModRegistries.REMASTERED_VALKYRIE_QUEEN.get().create(level.getLevel());
            if (queen != null) {
                queen.setUUID(queenId);
                float yaw = this.getRotation().rotate(Direction.SOUTH).toYRot();
                Vec3 seat = Vec3.atBottomCenterOf(pos)
                        .subtract(Vec3.atLowerCornerOf(this.getRotation().rotate(Direction.EAST).getNormal()).scale(0.5));
                queen.moveTo(seat, yaw, 0.0F);
                queen.configureThrone(seat, yaw, AABB.of(this.getBoundingBox()), center);
                queen.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null);
                queen.setPersistenceRequired();
                level.addFreshEntityWithPassengers(queen);
            }
            return;
        }
        if (marker.length() == 7 && marker.startsWith("Guard ")) {
            int slot = marker.charAt(6) - '0';
            if (slot >= 0 && slot < ValkyrieGuardEntity.ARENA_GUARD_COUNT) {
                ValkyrieGuardEntity guard = ModRegistries.VALKYRIE_GUARD.get().create(level.getLevel());
                if (guard != null) {
                    guard.setUUID(arenaEntityId(level, marker));
                    Vec3 aisle = Vec3.atBottomCenterOf(templatePosition().offset(StructureTemplate.calculateRelativePosition(
                            placeSettings(), new BlockPos(slot % 2 == 0 ? 8 : 13, 3, LANDING_ROWS[slot / 2]))));
                    guard.assignPerch(queenId, slot, Vec3.atBottomCenterOf(pos), center, aisle);
                    guard.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null);
                    guard.setArchetype(ValkyrieGuardEntity.GuardArchetype.byId(slot));
                    level.addFreshEntityWithPassengers(guard);
                }
            }
        }
    }

    public UUID queenId(ServerLevelAccessor level) {
        return arenaEntityId(level, "queen");
    }

    private UUID arenaEntityId(ServerLevelAccessor level, String role) {
        String room = level.getLevel().dimension().location() + "/" + this.templatePosition().asLong() + "/" + this.getRotation().name();
        return UUID.nameUUIDFromBytes((room + "/" + role).getBytes(StandardCharsets.UTF_8));
    }
}

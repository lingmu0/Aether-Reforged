package net.xuwu.aetherreforged.worldgen.structure;

import com.aetherteam.aether.block.AetherBlocks;
import com.aetherteam.aether.block.dungeon.DoorwayBlock;
import com.aetherteam.aether.blockentity.TreasureChestBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Shared chunk-safe structure placement helpers for all three remastered Aether dungeons.
 */
public final class DungeonBuildHelper {
    private DungeonBuildHelper() {}

    public static void setBlock(WorldGenLevel level, BoundingBox chunkBox, BlockPos pos, BlockState state) {
        if (chunkBox.isInside(pos)) {
            level.setBlock(pos, state, 2);
        }
    }

    public static void fillBox(WorldGenLevel level, BoundingBox chunkBox,
                               int minX, int minY, int minZ,
                               int maxX, int maxY, int maxZ,
                               BlockState state) {
        int x0 = Math.max(minX, chunkBox.minX());
        int y0 = Math.max(minY, chunkBox.minY());
        int z0 = Math.max(minZ, chunkBox.minZ());
        int x1 = Math.min(maxX, chunkBox.maxX());
        int y1 = Math.min(maxY, chunkBox.maxY());
        int z1 = Math.min(maxZ, chunkBox.maxZ());
        if (x0 > x1 || y0 > y1 || z0 > z1) {
            return;
        }
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = y0; y <= y1; y++) {
            for (int z = z0; z <= z1; z++) {
                for (int x = x0; x <= x1; x++) {
                    cursor.set(x, y, z);
                    level.setBlock(cursor, state, 2);
                }
            }
        }
    }

    public static void placeLootChest(WorldGenLevel level, BoundingBox chunkBox, BlockPos pos,
                                      Direction facing, net.minecraft.resources.ResourceLocation lootTable, RandomSource random) {
        if (!chunkBox.isInside(pos)) {
            return;
        }
        level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), 2);
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof ChestBlockEntity chest) {
            chest.setLootTable(lootTable, random.nextLong());
        }
    }

    public static void placeTreasureChest(WorldGenLevel level, BoundingBox chunkBox, BlockPos pos,
                                          String dungeonKind, net.minecraft.resources.ResourceLocation lootTable, RandomSource random) {
        if (!chunkBox.isInside(pos)) {
            return;
        }
        level.setBlock(pos, AetherBlocks.TREASURE_CHEST.get().defaultBlockState(), 2);
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof TreasureChestBlockEntity chest) {
            chest.setKind(new ResourceLocation("aether", dungeonKind));
            chest.setLocked(true);
            chest.setLootTable(lootTable, random.nextLong());
        }
    }

    public static void spawnEntityIfInChunk(WorldGenLevel level, BoundingBox chunkBox, BlockPos anchorPos, Entity entity) {
        if (chunkBox.isInside(anchorPos)) {
            level.addFreshEntityWithPassengers(entity);
        }
    }

    public static BlockState invisibleDoorway(BlockState doorwayDefault) {
        return doorwayDefault.hasProperty(DoorwayBlock.INVISIBLE)
                ? doorwayDefault.setValue(DoorwayBlock.INVISIBLE, true)
                : doorwayDefault;
    }

    public static BlockState sealedDoorway(BlockState doorwayDefault) {
        return doorwayDefault.hasProperty(DoorwayBlock.INVISIBLE)
                ? doorwayDefault.setValue(DoorwayBlock.INVISIBLE, false)
                : doorwayDefault;
    }
}

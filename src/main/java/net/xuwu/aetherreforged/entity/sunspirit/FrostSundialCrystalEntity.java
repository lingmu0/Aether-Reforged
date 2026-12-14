package net.xuwu.aetherreforged.entity.sunspirit;

import com.aetherteam.aether.block.AetherBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/** Legacy ID only. Migrate the old pillar when its crystal's chunk is first ticked. */
public class FrostSundialCrystalEntity extends Entity {
    public FrostSundialCrystalEntity(EntityType<? extends FrostSundialCrystalEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public void tick() {
        if (level().isClientSide()) return;
        BlockPos top = blockPosition().below();
        var base = level().getBlockState(top.below(2));
        // Check the exact old crystal anchor and all three blocks. Never scan for loose ice.
        if (position().distanceToSqr(top.getX() + 0.5, top.getY() + 1.1, top.getZ() + 0.5) < 1.0e-6
                && (base.is(AetherBlocks.LOCKED_LIGHT_HELLFIRE_STONE.get())
                    || base.is(AetherBlocks.LIGHT_HELLFIRE_STONE.get()))
                && level().getBlockState(top).is(Blocks.PACKED_ICE)
                && level().getBlockState(top.below()).is(Blocks.PACKED_ICE)) {
            for (int i = 0; i < 3; i++) level().removeBlock(top.below(i), false);
        }
        discard();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}

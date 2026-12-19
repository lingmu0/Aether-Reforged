package net.xuwu.aetherreforged.worldgen.lunar;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.xuwu.aetherreforged.core.ModRegistries;

public class AstralRiftBlockEntity extends BlockEntity {
    private boolean partsVerified = false;
    private int checkTimer = 0;

    public AstralRiftBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistries.ASTRAL_RIFT_BE.get(), pos, state);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(getBlockPos()).inflate(4.5, 5.0, 4.5);
    }

    public boolean isReturnRift() {
        return getBlockState().getBlock() instanceof AstralRiftBlock rift && rift.isReturnRift();
    }

    /**
     * Automatically ensures the 2 invisible upper hitbox blocks (PART=1, PART=2) exist above the rift base,
     * including in already-generated worlds upgraded from older single-block saves.
     */
    public static void serverTick(Level level, BlockPos pos, BlockState state, AstralRiftBlockEntity be) {
        if (!be.partsVerified || ++be.checkTimer >= 40) {
            be.partsVerified = true;
            be.checkTimer = 0;
            if (state.getBlock() instanceof AstralRiftBlock rift && state.getValue(AstralRiftBlock.PART) == 0) {
                rift.ensureUpperParts(level, pos);
            }
        }
    }
}

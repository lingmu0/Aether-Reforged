package net.xuwu.aetherreforged.worldgen.lunar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class StarStationBlock extends TransparentBlock {
    public StarStationBlock() {
        super(Properties.of().noOcclusion().strength(-1, 3600000).lightLevel(s -> 12)
                .isSuffocating((s,l,p) -> false).isViewBlocking((s,l,p) -> false)
                .sound(SoundType.AMETHYST).noLootTable());
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                               Player player, InteractionHand hand, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp) StarTrials.use(sp, pos);
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp) StarTrials.use(sp, pos);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}

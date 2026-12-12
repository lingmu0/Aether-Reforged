package net.xuwu.aetherreforged.worldgen.sanctum;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Glowing Solar Return Pedestal manifested in the Solar Sanctum upon defeating the Legendary Sun Spirit.
 * Right-clicking cleanly returns the player back to their Gold Dungeon vault rim in The Aether.
 */
public class SolarSanctumReturnBlock extends Block {
    public SolarSanctumReturnBlock(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            SolarSanctumManager.returnToAether(serverPlayer);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(2) == 0) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double r = 0.45 + random.nextDouble() * 0.35;
            level.addParticle(
                    ParticleTypes.END_ROD,
                    pos.getX() + 0.5 + Math.cos(angle) * r,
                    pos.getY() + 1.1 + random.nextDouble() * 0.6,
                    pos.getZ() + 0.5 + Math.sin(angle) * r,
                    0.0, 0.04, 0.0
            );
        }
    }
}

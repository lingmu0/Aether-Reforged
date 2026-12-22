package net.xuwu.aetherreforged.worldgen.lunar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

/**
 * Radiant golden-white Daylight Barrier sealing the Diamond Acropolis entrance during daytime.
 * Solid & impassable during the day; automatically parts into translucent starlight motes at night.
 */
public class DaylightBarrierBlock extends BaseEntityBlock {
    public static final MapCodec<DaylightBarrierBlock> CODEC = simpleCodec(DaylightBarrierBlock::new);

    public DaylightBarrierBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DaylightBarrierBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    private static boolean isSealed(BlockGetter getter, BlockPos pos) {
        if (!(getter instanceof Level level)) return true;
        if (AetherTimeHelper.isNight(level)) return false;
        if (getter.getBlockEntity(pos) instanceof DaylightBarrierBlockEntity be && be.isDomeAnchor()) {
            return !StarTrials.view(level, be.getDomeCenter().subtract(StarCircuit.DOME)).open();
        }
        return true;
    }

    private static boolean isDomeAnchor(BlockGetter getter, BlockPos pos) {
        return getter.getBlockEntity(pos) instanceof DaylightBarrierBlockEntity be && be.isDomeAnchor();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (isDomeAnchor(level, pos)) {
            return Shapes.block();
        }
        if (context instanceof EntityCollisionContext ecc && ecc.getEntity() instanceof Player p && p.isCreative()) {
            return Shapes.empty();
        }
        return isSealed(level, pos) ? Shapes.block() : Shapes.empty();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (isDomeAnchor(level, pos)) {
            return Shapes.block();
        }
        return isSealed(level, pos) ? Shapes.block() : Shapes.empty();
    }

    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (isSealed(level, pos)) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.aether_reforged.diamond_daylight_sealed"), true);
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.85F, 1.35F);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!level.isClientSide() && entity instanceof Player player && !player.isCreative() && isSealed(level, pos)) {
            if (level.getGameTime() % 20L == 0L) {
                player.displayClientMessage(Component.translatable("message.aether_reforged.diamond_daylight_sealed"), true);
            }
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (isDomeAnchor(level, pos)) return;
        boolean night = AetherTimeHelper.isNight(level);
        if (night) {
            if (random.nextInt(14) == 0) {
                level.addParticle(ParticleTypes.END_ROD,
                        pos.getX() + random.nextDouble(),
                        pos.getY() + random.nextDouble(),
                        pos.getZ() + random.nextDouble(),
                        0.0, 0.015, 0.0);
            }
        } else if (random.nextInt(5) == 0) {
            level.addParticle(ParticleTypes.WAX_ON,
                    pos.getX() + random.nextDouble(),
                    pos.getY() + random.nextDouble(),
                    pos.getZ() + random.nextDouble(),
                    0.0, 0.025, 0.0);
        }
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }
}

package net.xuwu.aetherreforged.worldgen.lunar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Walkable invisible mirror shallow-water floor collision block for the Lunar Expanse dimension.
 * Visual rendering (animated ripples, shimmering moonlight path, and real-time planar reflections) is
 * driven seamlessly by LunarMirrorWaterRenderer so there is zero blocky tiling or depth occlusion.
 */
public class LunarMirrorSurfaceBlock extends Block {
    public LunarMirrorSurfaceBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        super.stepOn(level, pos, state, entity);
        if (level.isClientSide()) {
            int slot = LunarExpanseManager.nearestSlotIndex(pos.getX());
            BlockPos exit = new BlockPos(LunarExpanseManager.slotOriginX(slot), LunarExpanseManager.PLAYER_SPAWN_Y, 0);
            if (level.getBlockState(exit).is(net.xuwu.aetherreforged.core.ModRegistries.LUNAR_RETURN_RIFT.get())) return;
            Vec3 v = entity.getDeltaMovement();
            double speedSq = v.x * v.x + v.z * v.z;
            RandomSource r = level.getRandom();
            if (speedSq > 0.0020 && r.nextInt(2) == 0) {
                level.addParticle(ParticleTypes.SPLASH,
                        entity.getX() + (r.nextDouble() - 0.5) * 0.45,
                        pos.getY() + 1.03,
                        entity.getZ() + (r.nextDouble() - 0.5) * 0.45,
                        (r.nextDouble() - 0.5) * 0.06, 0.045, (r.nextDouble() - 0.5) * 0.06);
                if (r.nextInt(4) == 0) {
                    level.addParticle(ParticleTypes.END_ROD,
                            entity.getX() + (r.nextDouble() - 0.5) * 0.4,
                            pos.getY() + 1.04,
                            entity.getZ() + (r.nextDouble() - 0.5) * 0.4,
                            0.0, 0.015, 0.0);
                }
            }
        }
    }
}

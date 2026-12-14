package net.xuwu.aetherreforged.worldgen.sanctum;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.xuwu.aetherreforged.core.ModRegistries;

import javax.annotation.Nullable;

/**
 * Invisible, walk-through center portal anchor placed at the mouth of the Gold Dungeon North Vault pit.
 * Pairs with SolarSanctumPortalBlockEntity and SolarPortalRenderer to create an Immersive-Portals-style
 * see-through 3D volcanic pit with zero-loading-screen mid-fall dimension transfer.
 */
public class SolarSanctumPortalBlock extends Block implements EntityBlock {
    public static final BooleanProperty SEALED = BooleanProperty.create("sealed");

    public SolarSanctumPortalBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(SEALED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SEALED);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SolarSanctumPortalBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide() || type != ModRegistries.SOLAR_SANCTUM_PORTAL_BE.get()) {
            return null;
        }
        return (lvl, p, st, be) -> SolarSanctumPortalBlockEntity.serverTick(lvl, p, st, (SolarSanctumPortalBlockEntity) be);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(SEALED) && random.nextInt(3) == 0) {
            double ang = random.nextDouble() * Math.PI * 2.0;
            double rad = random.nextDouble() * 2.8;
            double x = pos.getX() + 0.5 + Math.cos(ang) * rad;
            double y = pos.getY() + 0.1;
            double z = pos.getZ() + 0.5 + Math.sin(ang) * rad;
            level.addParticle(ParticleTypes.FLAME, x, y, z, 0.0, 0.09 + random.nextDouble() * 0.05, 0.0);
        }
    }
}

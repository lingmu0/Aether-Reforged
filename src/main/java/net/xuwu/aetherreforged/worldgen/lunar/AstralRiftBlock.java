package net.xuwu.aetherreforged.worldgen.lunar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.xuwu.aetherreforged.core.ModRegistries;

import javax.annotation.Nullable;

/**
 * Slightly parted 3-block-tall spatial rift floating in the center of the Diamond Acropolis Sanctuary Hall
 * (or as the Return Rift in the Lunar Expanse):
 * - Uses PART = 0 (base, owns BlockEntity & renderer), 1 (middle eye-level), 2 (upper) so every block
 *   keeps its VoxelShape strictly inside [0..1]³ and Minecraft's raycast hits reliably from ANY height or angle!
 * - Right-clicking any part (empty hand or holding any item except Rematch Token) triggers the seamless
 *   3D-to-fullscreen Rift Expansion into Lunar Expanse.
 */
public class AstralRiftBlock extends BaseEntityBlock {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 2);

    public static final MapCodec<AstralRiftBlock> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Codec.BOOL.optionalFieldOf("return_rift", false).forGetter(b -> b.returnRift),
            propertiesCodec()
    ).apply(inst, AstralRiftBlock::new));

    // Strictly <= 1.0 in every axis so Minecraft's voxel DDA raycast NEVER skips a cell!
    private static final VoxelShape SHAPE_LOWER = Shapes.box(0.06, 0.15, 0.06, 0.94, 1.0, 0.94);
    private static final VoxelShape SHAPE_MIDDLE = Shapes.block();
    private static final VoxelShape SHAPE_UPPER = Shapes.box(0.06, 0.0, 0.06, 0.94, 0.95, 0.94);

    private final boolean returnRift;

    public AstralRiftBlock(boolean returnRift, Properties properties) {
        super(properties);
        this.returnRift = returnRift;
        this.registerDefaultState(this.stateDefinition.any().setValue(PART, 0));
    }

    public boolean isReturnRift() {
        return returnRift;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == 0 ? new AstralRiftBlockEntity(pos, state) : null;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide() || state.getValue(PART) != 0) {
            return null;
        }
        return createTickerHelper(type, ModRegistries.ASTRAL_RIFT_BE.get(), AstralRiftBlockEntity::serverTick);
    }

    public void ensureUpperParts(Level level, BlockPos basePos) {
        if (level.isClientSide()) return;
        for (int p = 1; p <= 2; p++) {
            BlockPos target = basePos.above(p);
            BlockState existing = level.getBlockState(target);
            if (existing.isAir() || (existing.is(this) && existing.getValue(PART) != p)) {
                level.setBlock(target, this.defaultBlockState().setValue(PART, p), Block.UPDATE_ALL);
            }
        }
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide() && state.getValue(PART) == 0) {
            ensureUpperParts(level, pos);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide()) {
            int part = state.getValue(PART);
            BlockPos base = pos.below(part);
            for (int p = 0; p <= 2; p++) {
                if (p == part) continue;
                BlockPos other = base.above(p);
                BlockState otherState = level.getBlockState(other);
                if (otherState.is(this) && otherState.getValue(PART) == p) {
                    level.setBlock(other, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(PART)) {
            case 1 -> SHAPE_MIDDLE;
            case 2 -> SHAPE_UPPER;
            default -> SHAPE_LOWER;
        };
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        // Allow Rematch Token to run its own arena-reset item interaction even while looking at the rift
        if (stack.is(ModRegistries.REMATCH_TOKEN.get())) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        InteractionResult res = triggerRift(state, level, pos, player);
        return res.consumesAction()
                ? ItemInteractionResult.sidedSuccess(level.isClientSide())
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return triggerRift(state, level, pos, player);
    }

    private InteractionResult triggerRift(BlockState state, Level level, BlockPos pos, Player player) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        BlockPos basePos = pos.below(state.getValue(PART));
        if (returnRift) {
            LunarExpanseManager.beginRiftReturn(serverPlayer, basePos);
            return InteractionResult.CONSUME;
        }
        LunarExpanseManager.beginRiftEntry(serverPlayer, basePos);
        return InteractionResult.CONSUME;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        // Non-pixel feathered spatial tear renders its own smooth celestial shimmer without blocky vanilla square particles.
    }
}

package net.xuwu.aetherreforged.worldgen.lunar;

import com.aetherteam.aether.block.dungeon.TrappedBlock;
import com.aetherteam.aether.client.AetherSoundEvents;
import com.aetherteam.aether.entity.AetherEntityTypes;
import com.aetherteam.aether.event.AetherEventDispatch;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.core.ModRegistries;
import org.jetbrains.annotations.Nullable;

/** Aether trap semantics, with room for a full-size flying Zephyr above the Acropolis. */
public final class TrappedAstralStoneBlock extends TrappedBlock {
    private final boolean luminous;

    public TrappedAstralStoneBlock(Properties properties, boolean luminous) {
        super(() -> occupant(luminous), () -> (luminous ? ModRegistries.LIGHT_ASTRAL_DIAMOND_STONE
                : ModRegistries.ASTRAL_DIAMOND_STONE).get().defaultBlockState(), properties);
        this.luminous = luminous;
    }

    private static EntityType<? extends Mob> occupant(boolean luminous) {
        return luminous ? AetherEntityTypes.ZEPHYR.get() : AetherEntityTypes.COCKATRICE.get();
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (!(level instanceof ServerLevel server) || !(entity instanceof Player player)
                || player.isSpectator() || !player.isAlive() || !server.getBlockState(pos).is(this)
                || !AetherEventDispatch.onTriggerTrap(player, server, pos, state)) return;

        EntityType<? extends Mob> type = occupant(luminous);
        BlockPos spawn = findSpawn(server, pos, player, type);
        if (spawn == null) return;
        Mob mob = type.create(server, null, null, spawn, MobSpawnType.TRIGGERED, false, false);
        if (mob == null || !server.getBlockState(pos).is(this)) return;

        // Consume before the join event so a second step cannot trigger the same stone twice.
        BlockState facade = getFacadeBlock();
        if (!server.setBlockAndUpdate(pos, facade)) return;
        if (!server.addFreshEntity(mob)) {
            if (server.getBlockState(pos) == facade) server.setBlockAndUpdate(pos, state);
            return;
        }
        server.playSound(null, pos, AetherSoundEvents.BLOCK_DUNGEON_TRAP_TRIGGER.get(),
                SoundSource.BLOCKS, 0.5F, 0.9F + server.random.nextFloat() * 0.1F);
    }

    @Nullable
    private BlockPos findSpawn(ServerLevel level, BlockPos pos, Player player, EntityType<?> type) {
        BlockPos center = pos.above(luminous ? 5 : 1);
        Direction front = player.getDirection();
        Direction[] directions = {front, front.getClockWise(), front.getCounterClockWise(), front.getOpposite()};
        for (int distance = 3; distance >= 2; distance--) {
            for (Direction direction : directions) {
                BlockPos candidate = center.relative(direction, distance);
                if (clear(level, candidate, player, type)) return candidate;
            }
        }
        // Only the airborne trap can safely use the column directly above the player.
        return luminous && clear(level, center, player, type) ? center : null;
    }

    private boolean clear(ServerLevel level, BlockPos feet, Player player, EntityType<?> type) {
        Vec3 base = Vec3.atBottomCenterOf(feet);
        AABB body = type.getDimensions().makeBoundingBox(base);
        // Leave a half-block flight margin. The ground mob must fit a one-block-wide passage.
        AABB space = luminous ? body.inflate(0.5) : body;
        int radius = Mth.ceil(space.getXsize() * 0.5) + 1;
        if (space.minY < level.getMinBuildHeight() || space.maxY > level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(space) || !level.isAreaLoaded(feet, radius)) return false;
        if (!luminous) {
            BlockPos floor = feet.below();
            BlockState support = level.getBlockState(floor);
            if (!support.isFaceSturdy(level, floor, Direction.UP) || type.isBlockDangerous(support)) return false;
        }
        if (!level.noCollision(space) || level.containsAnyLiquid(space)
                || !level.getEntitiesOfClass(LivingEntity.class, space, e -> e.isAlive() && !e.isSpectator()).isEmpty()) {
            return false;
        }
        return level.clip(new ClipContext(player.getEyePosition(), body.getCenter(), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }
}

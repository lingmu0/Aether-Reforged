package net.xuwu.aetherreforged.worldgen.sanctum;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.xuwu.aetherreforged.core.ModRegistries;

import java.util.List;

/**
 * Center anchor BlockEntity for a Gold Dungeon's Immersive-Portal-style volcanic descent pit.
 * - Server: monitors falling players crossing the exact visual portal plane
 *   and initiates zero-seam mid-fall transfer into aether_reforged:solar_sanctum.
 * - Client: registers this pit's center BlockPos with SolarPortalRenderer for live stencil 3D rendering!
 */
public class SolarSanctumPortalBlockEntity extends BlockEntity {
    private static final int PREWARM_DISTANCE = 20;
    private static final int PREWARM_CHECK_INTERVAL = 10;
    private long nextWarmupCheck;

    public SolarSanctumPortalBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistries.SOLAR_SANCTUM_PORTAL_BE.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (this.level != null && this.level.isClientSide()) {
            net.xuwu.aetherreforged.client.vfx.SolarPortalClientHooks.registerPortal(this.worldPosition);
        }
    }

    @Override
    public void setRemoved() {
        if (this.level != null && this.level.isClientSide()) {
            net.xuwu.aetherreforged.client.vfx.SolarPortalClientHooks.unregisterPortal(this.worldPosition);
        }
        super.setRemoved();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SolarSanctumPortalBlockEntity be) {
        if (!(level instanceof ServerLevel source) || SolarSanctumManager.isInSolarSanctum(source)) {
            return;
        }
        // Wait until the hitbox is below the plane. The matching destination opening is clear
        // through this whole band, even where the original chimney narrows just above it.
        double cx = pos.getX() + 0.5;
        double cz = pos.getZ() + 0.5;
        double portalY = pos.getY();
        if (source.getGameTime() >= be.nextWarmupCheck) {
            be.nextWarmupCheck = source.getGameTime() + PREWARM_CHECK_INTERVAL;
            if (source.getNearestPlayer(cx, portalY, cz, PREWARM_DISTANCE,
                    player -> player.isAlive() && !player.isSpectator()) != null) {
                SolarSanctumManager.prewarmSlotForDungeon(source, pos);
            }
        }
        double halfWidth = SolarSanctumManager.PIT_RADIUS + 0.5;
        AABB pitZone = new AABB(cx - halfWidth, portalY - SolarSanctumManager.PIT_DEPTH - 0.5, cz - halfWidth,
                cx + halfWidth, portalY, cz + halfWidth);
        List<ServerPlayer> falling = level.getEntitiesOfClass(ServerPlayer.class, pitZone,
                p -> p.isAlive() && !p.isSpectator() && p.getBoundingBox().maxY <= portalY
                        && SolarSanctumManager.isPitOpeningBlock(p.getBlockX() - pos.getX(), p.getBlockZ() - pos.getZ()));
        for (ServerPlayer player : falling) {
            SolarSanctumManager.handlePitPortalEntry(player, pos);
        }
    }
}

package net.xuwu.aetherreforged.worldgen.lunar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks active colossal city-shrouding Daylight Barrier Domes for every loaded Diamond Acropolis.
 * Multiple embedded anchor BlockEntities across the floating city share one canonical domeCenter so
 * approaching from any direction immediately loads and renders ONE seamless golden dome shrouding
 * the entire floating metropolis during daytime, dissolving cleanly at night.
 */
public final class DaylightDomeManager {
    public static final int DOME_OFFSET_X = 0;
    public static final int DOME_OFFSET_Y = 14;
    public static final int DOME_OFFSET_Z = -2;

    public static final double RADIUS_X = 98.0;
    public static final double RADIUS_Y_UP = 56.0;
    public static final double RADIUS_Y_DOWN = 40.0;
    public static final double RADIUS_Z = 104.0;

    private static final Object LOCK = new Object();
    private static final class Domes {
        final Map<BlockPos, Integer> anchors = new HashMap<>();
        Set<BlockPos> snapshot = Set.of();
    }

    private static final Map<Level, Domes> ACTIVE_DOMES = new IdentityHashMap<>();
    private static final Map<UUID, Long> LAST_NOTIFY_TICK = new ConcurrentHashMap<>();

    private DaylightDomeManager() {}

    public static void registerAnchor(Level level, BlockPos domeCenter) {
        if (level == null || domeCenter == null) return;
        BlockPos key = domeCenter.immutable();
        synchronized (LOCK) {
            Domes domes = ACTIVE_DOMES.computeIfAbsent(level, k -> new Domes());
            if (domes.anchors.merge(key, 1, Integer::sum) == 1) {
                domes.snapshot = Set.copyOf(domes.anchors.keySet());
            }
        }
    }

    public static void unregisterAnchor(Level level, BlockPos domeCenter) {
        if (level == null || domeCenter == null) return;
        synchronized (LOCK) {
            Domes domes = ACTIVE_DOMES.get(level);
            if (domes == null) return;
            Map<BlockPos, Integer> map = domes.anchors;
            Integer count = map.get(domeCenter);
            if (count == null) return;
            if (count <= 1) {
                map.remove(domeCenter);
                domes.snapshot = Set.copyOf(map.keySet());
            } else {
                map.put(domeCenter, count - 1);
            }
            if (map.isEmpty()) {
                ACTIVE_DOMES.remove(level);
            }
        }
    }

    public static Collection<BlockPos> getActiveDomes(Level level) {
        if (level == null) return Collections.emptyList();
        synchronized (LOCK) {
            Domes domes = ACTIVE_DOMES.get(level);
            return domes == null ? Collections.emptyList() : domes.snapshot;
        }
    }

    public static void clearLevel(Level level) {
        if (level == null) return;
        synchronized (LOCK) {
            ACTIVE_DOMES.remove(level);
        }
    }

    /**
     * Normalized squared distance inside the city dome ellipsoid (<= 1.0 means inside the shrouded city).
     */
    public static double normalizedDistSq(double dx, double dy, double dz) {
        double ry = dy >= 0.0 ? RADIUS_Y_UP : RADIUS_Y_DOWN;
        double nx = dx / RADIUS_X;
        double ny = dy / ry;
        double nz = dz / RADIUS_Z;
        return nx * nx + ny * ny + nz * nz;
    }

    public static boolean isInsideDome(double dx, double dy, double dz) {
        return normalizedDistSq(dx, dy, dz) < 1.0;
    }

    public static boolean isInsideDome(BlockPos domeCenter, double x, double y, double z) {
        return isInsideDome(x - (domeCenter.getX() + 0.5), y - domeCenter.getY(), z - (domeCenter.getZ() + 0.5));
    }

    /**
     * Projects any point inside the dome cleanly onto the outer boundary shell (norm = 1.016).
     */
    public static Vec3 pushOutOfDome(BlockPos domeCenter, double px, double py, double pz) {
        double cx = domeCenter.getX() + 0.5;
        double cy = domeCenter.getY();
        double cz = domeCenter.getZ() + 0.5;
        double dx = px - cx;
        double dy = py - cy;
        double dz = pz - cz;
        double ry = dy >= 0.0 ? RADIUS_Y_UP : RADIUS_Y_DOWN;

        double nx = dx / RADIUS_X;
        double ny = dy / ry;
        double nz = dz / RADIUS_Z;
        double norm = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (norm < 1.0e-4) {
            // Directly at dead center -> expel southward toward the grand front approach
            return new Vec3(cx, cy + 2.0, cz - RADIUS_Z * 1.02);
        }
        double targetNorm = 1.016;
        double scale = targetNorm / norm;
        return new Vec3(cx + dx * scale, cy + dy * scale, cz + dz * scale);
    }

    public static Vec3 outwardNormal(BlockPos domeCenter, double px, double py, double pz) {
        double dx = px - (domeCenter.getX() + 0.5);
        double dy = py - domeCenter.getY();
        double dz = pz - (domeCenter.getZ() + 0.5);
        double ry = dy >= 0.0 ? RADIUS_Y_UP : RADIUS_Y_DOWN;
        Vec3 grad = new Vec3(dx / (RADIUS_X * RADIUS_X), dy / (ry * ry), dz / (RADIUS_Z * RADIUS_Z));
        double len = grad.length();
        return len < 1.0e-6 ? new Vec3(0.0, 0.0, -1.0) : grad.scale(1.0 / len);
    }

    // Keep tracking the anchors for trial effects and deferred chunk unlocks after the dome is gone.
    private static boolean sealed(Level level, BlockPos center) {
        return !StarTrials.view(level, center.subtract(StarCircuit.DOME)).open();
    }

    public static boolean isInsideActiveDaytimeDome(Level level, BlockPos pos) {
        if (level == null || AetherTimeHelper.isNight(level)) return false;
        Collection<BlockPos> domes = getActiveDomes(level);
        if (domes.isEmpty()) return false;
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 0.5;
        double z = pos.getZ() + 0.5;
        for (BlockPos center : domes) {
            if (isInsideDome(center, x, y, z) && sealed(level, center)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        Player player = event.player;
        if (player.isCreative() || player.isSpectator() || !player.isAlive()) return;
        Level level = player.level();
        if (AetherTimeHelper.isNight(level)) return;

        Collection<BlockPos> domes = getActiveDomes(level);
        if (domes.isEmpty()) return;

        double px = player.getX();
        double py = player.getY() + player.getBbHeight() * 0.5;
        double pz = player.getZ();

        for (BlockPos center : domes) {
            if (!isInsideDome(center, px, py, pz) || !sealed(level, center)) continue;

            Vec3 pushed = pushOutOfDome(center, px, py, pz);
            double targetFootY = pushed.y - player.getBbHeight() * 0.5;
            Vec3 normal = outwardNormal(center, px, py, pz);
            Vec3 vel = player.getDeltaMovement();
            double inward = vel.dot(normal);
            Vec3 nextVel = inward < 0.0 ? vel.subtract(normal.scale(inward)) : vel;
            nextVel = nextVel.add(normal.scale(0.18));

            player.fallDistance = 0.0F;
            player.setDeltaMovement(nextVel);
            player.hurtMarked = true;

            if (player instanceof ServerPlayer sp) {
                sp.teleportTo(pushed.x, targetFootY, pushed.z);
                sp.setDeltaMovement(nextVel);
                sp.hurtMarked = true;
                long now = level.getGameTime();
                Long prev = LAST_NOTIFY_TICK.get(sp.getUUID());
                if (prev == null || now - prev >= 18L) {
                    LAST_NOTIFY_TICK.put(sp.getUUID(), now);
                    sp.displayClientMessage(Component.translatable("message.aether_reforged.diamond_daylight_sealed"), true);
                    if (level instanceof ServerLevel sl) {
                        sl.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, 1.35F);
                        sl.sendParticles(ParticleTypes.WAX_ON, pushed.x, pushed.y, pushed.z, 18, 0.75, 0.85, 0.75, 0.04);
                        sl.sendParticles(ParticleTypes.END_ROD, pushed.x, pushed.y, pushed.z, 8, 0.55, 0.65, 0.55, 0.03);
                    }
                }
            } else {
                player.setPos(pushed.x, targetFootY, pushed.z);
            }
            return;
        }
    }

    @SubscribeEvent
    public static void onEnderTeleport(EntityTeleportEvent event) {
        if (!(event instanceof EntityTeleportEvent.EnderPearl || event instanceof EntityTeleportEvent.ChorusFruit)) {
            return;
        }
        if (!(event.getEntity() instanceof Player player) || player.isCreative() || player.isSpectator()) {
            return;
        }
        Level level = player.level();
        if (level.isClientSide() || AetherTimeHelper.isNight(level)) return;

        for (BlockPos center : getActiveDomes(level)) {
            if (isInsideDome(center, event.getTargetX(), event.getTargetY(), event.getTargetZ()) && sealed(level, center)) {
                event.setCanceled(true);
                player.displayClientMessage(Component.translatable("message.aether_reforged.diamond_daylight_sealed"), true);
                level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, 1.35F);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level level) {
            clearLevel(level);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        synchronized (LOCK) {
            ACTIVE_DOMES.clear();
        }
        LAST_NOTIFY_TICK.clear();
    }
}

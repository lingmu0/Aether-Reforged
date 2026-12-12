package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Renders whimravager-style non-destructive 3D earthquake block waves (arena floor blocks physically rising
 * and tilting outward ring-by-ring) plus tumbling uprooted floor debris chunks on impact.
 */
public final class BlockShockwaveRenderer {
    private static final double MIN_VISIBLE_LIFT = 0.015;
    private static final double MAX_TILT = Math.toRadians(30.0);
    private static final float BLOCK_INFLATE = 1.015F;

    private static final List<ActiveWave> WAVES = new ArrayList<>();
    private static final List<DebrisChunk> DEBRIS = new ArrayList<>();

    private BlockShockwaveRenderer() {}

    public static void start(Vec3 origin, double startRadius, double maxRadius, double speed,
                             double peakHeight, int debrisCount, int argbColor) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        double sr = Math.max(0.8, startRadius);
        double mr = Math.max(sr + 2.0, maxRadius);
        double sp = Math.max(0.2, speed);
        double ph = Math.max(0.4, peakHeight);
        int durationTicks = Mth.ceil((mr - sr + 9.0) / sp);
        List<SurfaceColumn> columns = mapSurface(level, origin, sr, mr);
        WAVES.add(new ActiveWave(level, origin, sr, mr, sp, ph, durationTicks, level.getGameTime(), argbColor, columns));

        // Spawn uprooted tumbling floor block debris bursting out from impact center!
        if (debrisCount > 0) {
            spawnFloorDebris(level, origin, Math.min(48 - DEBRIS.size(), Math.min(16, debrisCount)));
        }
    }

    private static List<SurfaceColumn> mapSurface(ClientLevel level, Vec3 origin, double startRadius, double maxRadius) {
        List<SurfaceColumn> cols = new ArrayList<>();
        int rInt = Mth.ceil(maxRadius);
        int ox = Mth.floor(origin.x);
        int oy = Mth.floor(origin.y);
        int oz = Mth.floor(origin.z);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int dx = -rInt; dx <= rInt; dx++) {
            for (int dz = -rInt; dz <= rInt; dz++) {
                int bx = ox + dx;
                int bz = oz + dz;
                double rx = (bx + 0.5) - origin.x;
                double rz = (bz + 0.5) - origin.z;
                double dist = Math.hypot(rx, rz);
                if (dist < startRadius - 0.5 || dist > maxRadius) {
                    continue;
                }
                for (int by = oy + 2; by >= oy - 4; by--) {
                    cursor.set(bx, by, bz);
                    BlockState state = level.getBlockState(cursor);
                    if (state.isAir() || state.getCollisionShape(level, cursor).isEmpty()) {
                        if (!state.getFluidState().isEmpty()) {
                            break;
                        }
                        continue;
                    }
                    if (state.getRenderShape() != RenderShape.MODEL || !state.getFluidState().isEmpty()) {
                        break;
                    }
                    float nx = (float) (rx / Math.max(0.001, dist));
                    float nz = (float) (rz / Math.max(0.001, dist));
                    // Tangent axis perpendicular to radial direction so positive tilt leans outward away from center
                    cols.add(new SurfaceColumn(cursor.immutable(), state, dist, nz, -nx));
                    break;
                }
            }
        }
        return cols;
    }

    private static void spawnFloorDebris(ClientLevel level, Vec3 origin, int count) {
        RandomSource rand = level.random;
        BlockPos centerFloor = BlockPos.containing(origin.x, origin.y - 0.35, origin.z);
        BlockState fallback = level.getBlockState(centerFloor);
        if (fallback.isAir() || fallback.getRenderShape() != RenderShape.MODEL) {
            fallback = level.getBlockState(centerFloor.below());
        }
        if (fallback.isAir() || fallback.getRenderShape() != RenderShape.MODEL) {
            return;
        }

        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2.0 * i) / count + (rand.nextDouble() - 0.5) * 0.38;
            double radialOffset = 0.7 + rand.nextDouble() * 2.4;
            double sx = origin.x + Math.cos(angle) * radialOffset;
            double sz = origin.z + Math.sin(angle) * radialOffset;
            BlockPos samplePos = BlockPos.containing(sx, origin.y - 0.35, sz);
            BlockState sampleState = level.getBlockState(samplePos);
            if (sampleState.isAir() || sampleState.getRenderShape() != RenderShape.MODEL) {
                sampleState = fallback;
            }
            float size = 0.28F + rand.nextFloat() * 0.38F;
            double outSpeed = 0.14 + rand.nextDouble() * 0.24;
            double upSpeed = 0.30 + rand.nextDouble() * 0.34;
            Vec3 vel = new Vec3(Math.cos(angle) * outSpeed, upSpeed, Math.sin(angle) * outSpeed);
            Vector3f axis = new Vector3f(
                    (float) (rand.nextDouble() - 0.5),
                    (float) (rand.nextDouble() - 0.5),
                    (float) (rand.nextDouble() - 0.5));
            if (axis.lengthSquared() < 0.001F) {
                axis.set(1.0F, 0.0F, 0.0F);
            } else {
                axis.normalize();
            }
            float spinSpeed = (rand.nextBoolean() ? 1.0F : -1.0F) * (0.14F + rand.nextFloat() * 0.22F);
            DEBRIS.add(new DebrisChunk(
                    level, sampleState,
                    new Vec3(sx, origin.y + 0.2, sz), vel,
                    origin.y, size, axis, spinSpeed, 28 + rand.nextInt(16)));
        }
    }

    public static void clientTick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.isPaused()) {
            if (level == null) {
                clearAll();
            }
            return;
        }
        long gameTime = level.getGameTime();
        Iterator<ActiveWave> wit = WAVES.iterator();
        while (wit.hasNext()) {
            ActiveWave w = wit.next();
            double age = gameTime - w.startGameTime;
            if (w.level != level || age > w.durationTicks) {
                wit.remove();
                continue;
            }
            tickWaveParticles(level, w, age);
        }

        DEBRIS.removeIf(d -> d.level != level || !d.tick());
    }

    private static void tickWaveParticles(ClientLevel level, ActiveWave w, double age) {
        double crest = w.crestRadius(age);
        if (crest > w.maxRadius + 0.6) {
            return;
        }
        RandomSource rand = level.random;
        int samples = Mth.clamp((int) (crest * 1.25), 5, 16);
        var bp = new BlockPos.MutableBlockPos();
        for (int i = 0; i < samples; i++) {
            double ang = (Math.PI * 2.0 * i) / samples + rand.nextDouble() * 0.25;
            double px = w.origin.x + Math.cos(ang) * crest;
            double pz = w.origin.z + Math.sin(ang) * crest;
            bp.set(px, w.origin.y - 0.35, pz);
            BlockState bs = level.getBlockState(bp);
            if (!bs.isAir() && rand.nextFloat() < 0.45F) {
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, bs),
                        px, w.origin.y + 0.45, pz,
                        Math.cos(ang) * 0.08, 0.16 + rand.nextDouble() * 0.12, Math.sin(ang) * 0.08);
            }
            if (rand.nextFloat() < 0.55F) {
                level.addParticle(w.crestGlow, px, w.origin.y + 0.35, pz, 0.0, 0.08, 0.0);
            }
        }
        if (((int) age) % 5 == 0 && age <= w.durationTicks * 0.65) {
            level.playLocalSound(w.origin.x, w.origin.y, w.origin.z,
                    SoundEvents.STONE_BREAK, SoundSource.HOSTILE, 0.9F, 0.72F + rand.nextFloat() * 0.18F, false);
        }
    }

    public static void clearAll() {
        WAVES.clear();
        DEBRIS.clear();
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        if (WAVES.isEmpty() && DEBRIS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
        BlockRenderDispatcher blockRenderer = mc.getBlockRenderer();
        long gameTime = level.getGameTime();

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);

        // 1. Render expanding ring-by-ring lifted & tilted arena floor blocks
        for (ActiveWave wave : WAVES) {
            if (wave.level != level) {
                continue;
            }
            if (wave.origin.distanceToSqr(cam) > 96.0 * 96.0) {
                continue;
            }
            double age = (gameTime - wave.startGameTime) + partialTick;
            if (age < 0.0 || age > wave.durationTicks) {
                continue;
            }
            for (SurfaceColumn col : wave.columns) {
                double lift = wave.lift(col.dist, age);
                if (lift <= MIN_VISIBLE_LIFT) {
                    continue;
                }
                double tilt = wave.tilt(col.dist, age);
                int light = LevelRenderer.getLightColor(level, col.pos.above());
                poseStack.pushPose();
                poseStack.translate(col.pos.getX() + 0.5, col.pos.getY() + 0.5 + lift, col.pos.getZ() + 0.5);
                if (Math.abs(tilt) > 0.002) {
                    poseStack.mulPose(new Quaternionf(new AxisAngle4f((float) tilt, col.tangentX, 0.0F, col.tangentZ)));
                }
                poseStack.scale(BLOCK_INFLATE, BLOCK_INFLATE, BLOCK_INFLATE);
                poseStack.translate(-0.5, -0.5, -0.5);
                blockRenderer.renderSingleBlock(col.state, poseStack, bufferSource, light, OverlayTexture.NO_OVERLAY);
                poseStack.popPose();
            }
        }

        // 2. Render uprooted tumbling 3D floor debris chunks
        for (DebrisChunk d : DEBRIS) {
            if (d.level != level) {
                continue;
            }
            float lifeFrac = (d.age + partialTick) / d.maxAge;
            float scale = d.size;
            if (lifeFrac > 0.72F) {
                scale *= Mth.clamp((1.0F - lifeFrac) / 0.28F, 0.0F, 1.0F);
            }
            if (scale <= 0.02F) {
                continue;
            }
            double rx = Mth.lerp(partialTick, d.prevPos.x, d.pos.x);
            double ry = Mth.lerp(partialTick, d.prevPos.y, d.pos.y);
            double rz = Mth.lerp(partialTick, d.prevPos.z, d.pos.z);
            float ang = d.angle + d.spinSpeed * partialTick;
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(rx, ry + 0.3, rz));
            poseStack.pushPose();
            poseStack.translate(rx, ry, rz);
            poseStack.mulPose(new Quaternionf(new AxisAngle4f(ang, d.spinAxis.x, d.spinAxis.y, d.spinAxis.z)));
            poseStack.scale(scale, scale, scale);
            poseStack.translate(-0.5, -0.5, -0.5);
            blockRenderer.renderSingleBlock(d.state, poseStack, bufferSource, light, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        }

        poseStack.popPose();
        bufferSource.endBatch();
    }

    private record SurfaceColumn(BlockPos pos, BlockState state, double dist, float tangentX, float tangentZ) {}

    private static final class ActiveWave {
        final ClientLevel level;
        final Vec3 origin;
        final double startRadius;
        final double maxRadius;
        final double speed;
        final double peakHeight;
        final int durationTicks;
        final long startGameTime;
        final DustParticleOptions crestGlow;
        final List<SurfaceColumn> columns;

        ActiveWave(ClientLevel level, Vec3 origin, double startRadius, double maxRadius, double speed,
                   double peakHeight, int durationTicks, long startGameTime, int argb, List<SurfaceColumn> columns) {
            this.level = level;
            this.origin = origin;
            this.startRadius = startRadius;
            this.maxRadius = maxRadius;
            this.speed = speed;
            this.peakHeight = peakHeight;
            this.durationTicks = durationTicks;
            this.startGameTime = startGameTime;
            this.crestGlow = new DustParticleOptions(new Vector3f(((argb >>> 16) & 255) / 255F,
                    ((argb >>> 8) & 255) / 255F, (argb & 255) / 255F), 1.15F);
            this.columns = columns;
        }

        double crestRadius(double age) {
            return startRadius + speed * age;
        }

        double lift(double dist, double age) {
            if (dist < startRadius - 0.5 || dist > maxRadius || age > durationTicks) {
                return 0.0;
            }
            double behind = crestRadius(age) - dist;
            if (behind <= 0.0) {
                return 0.0;
            }
            double waveSin = Math.sin(Math.PI * behind / 3.0);
            if (waveSin <= 0.0) {
                return 0.0;
            }
            double normDist = Mth.clamp((dist - startRadius) / Math.max(0.1, maxRadius - startRadius), 0.0, 1.0);
            double edgeT = Mth.clamp((1.0 - normDist) / 0.25, 0.0, 1.0);
            double edgeFade = edgeT * edgeT * (3.0 - 2.0 * edgeT);
            double trailDecay = Math.min(1.0, Math.exp(-(behind - 1.5) / 3.5));
            double timeFade = Mth.clamp((1.0 - age / durationTicks) / 0.3, 0.0, 1.0);
            return peakHeight * waveSin * edgeFade * trailDecay * timeFade;
        }

        double tilt(double dist, double age) {
            double eps = 0.25;
            double slope = (lift(dist + eps, age) - lift(dist - eps, age)) / (2.0 * eps);
            return Mth.clamp(-0.5 * Math.atan(slope), -MAX_TILT, MAX_TILT);
        }
    }

    private static final class DebrisChunk {
        final ClientLevel level;
        final BlockState state;
        Vec3 prevPos;
        Vec3 pos;
        Vec3 vel;
        final double floorY;
        final float size;
        final Vector3f spinAxis;
        float spinSpeed;
        float angle;
        int age;
        final int maxAge;

        DebrisChunk(ClientLevel level, BlockState state, Vec3 pos, Vec3 vel, double floorY,
                    float size, Vector3f spinAxis, float spinSpeed, int maxAge) {
            this.level = level;
            this.state = state;
            this.prevPos = pos;
            this.pos = pos;
            this.vel = vel;
            this.floorY = floorY;
            this.size = size;
            this.spinAxis = spinAxis;
            this.spinSpeed = spinSpeed;
            this.maxAge = maxAge;
        }

        boolean tick() {
            age++;
            if (age >= maxAge) {
                return false;
            }
            prevPos = pos;
            vel = new Vec3(vel.x * 0.96, vel.y - 0.055, vel.z * 0.96);
            Vec3 next = pos.add(vel);
            double minY = floorY + size * 0.5;
            if (next.y < minY) {
                next = new Vec3(next.x, minY, next.z);
                if (Math.abs(vel.y) > 0.10) {
                    vel = new Vec3(vel.x * 0.65, -vel.y * 0.36, vel.z * 0.65);
                    spinSpeed *= 0.65F;
                } else {
                    vel = new Vec3(vel.x * 0.72, 0.0, vel.z * 0.72);
                    spinSpeed *= 0.4F;
                }
            }
            pos = next;
            angle += spinSpeed;
            return true;
        }
    }
}

package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.xuwu.aetherreforged.network.ModNetworking;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders glowing additive 3D ground telegraphs (circles, charge rails, shockwaves, cross sigils, sweeping beams)
 * and smooth damped camera shake for boss impacts.
 */
public final class TelegraphRenderer {
    private static final List<ActiveTelegraph> TELEGRAPHS = new ArrayList<>();
    private static float shakeIntensity = 0.0F;
    private static int shakeTicksRemaining = 0;
    private static int shakeDurationMax = 1;
    private static float ambientShake = 0.0F;
    private static int ambientShakeHold = 0;

    private TelegraphRenderer() {}

    /**
     * Requests a gentle continuous screen rumble (e.g. during Excalibur charge) that stops immediately when unrefreshed.
     */
    public static void requestAmbientShake(float intensity) {
        if (intensity > ambientShake) {
            ambientShake = Math.min(0.65F, intensity);
        }
        ambientShakeHold = 2;
    }

    /**
     * Applies an additive velocity impulse directly on the local client player so sustained gravitational pulls
     * work smoothly without overwriting sprinting or jumping momentum.
     */
    public static void applyPlayerImpulse(double dx, double dy, double dz) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.isAlive() && !mc.player.isSpectator() && !mc.player.getAbilities().flying) {
            // Ground friction (~0.546) dampens horizontal speed much faster than air drag (~0.91);
            // scale mid-air horizontal impulse down so jumping players feel consistent pull instead of slingshotting.
            double hScale = mc.player.onGround() ? 1.0 : 0.36;
            mc.player.push(dx * hScale, dy, dz * hScale);
        }
    }

    public static void addTelegraph(ModNetworking.ArenaTelegraphPayload payload) {
        ModNetworking.TelegraphKind kind = ModNetworking.TelegraphKind.byId(payload.kindId());
        if (kind == ModNetworking.TelegraphKind.CAMERA_SHAKE) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                double dist = mc.player.position().distanceTo(new Vec3(payload.x(), payload.y(), payload.z()));
                float falloff = (float) Math.max(0.0, 1.0 - dist / 42.0);
                float scaled = payload.radius() * falloff;
                if (scaled > shakeIntensity || shakeTicksRemaining <= 0) {
                    shakeIntensity = Math.min(2.2F, scaled);
                    shakeDurationMax = Math.max(1, payload.durationTicks());
                    shakeTicksRemaining = shakeDurationMax;
                }
            }
            return;
        }
        if (kind == ModNetworking.TelegraphKind.BLOCK_SHOCKWAVE) {
            BlockShockwaveRenderer.start(
                    new Vec3(payload.x(), payload.y(), payload.z()),
                    payload.endX(), payload.radius(), payload.endZ(), payload.endY(),
                    payload.durationTicks(), payload.argbColor());
            return;
        }
        if (kind == ModNetworking.TelegraphKind.EXCALIBUR_SLASH) {
            ValkyrieVfxRenderer.addExcaliburSlash(
                    new Vec3(payload.x(), payload.y(), payload.z()),
                    new Vec3(payload.endX(), payload.endY(), payload.endZ()),
                    payload.radius(), payload.durationTicks());
            ExcaliburImpactFrame.trigger(21);
            return;
        }
        if (kind == ModNetworking.TelegraphKind.CROSS_SANCTUM_GRID) {
            ValkyrieVfxRenderer.addCrossSanctumGrid(
                    new Vec3(payload.x(), payload.y(), payload.z()),
                    payload.endX(), payload.endY(), (int) Math.round(payload.endZ()),
                    payload.radius(), payload.durationTicks());
            return;
        }
        if (kind == ModNetworking.TelegraphKind.VALKYRIE_SLASH_ARC) {
            ValkyrieVfxRenderer.addValkyrieSlash(
                    new Vec3(payload.x(), payload.y(), payload.z()),
                    new Vec3(payload.endX(), payload.endY(), payload.endZ()),
                    payload.radius(), payload.durationTicks(), payload.argbColor());
            return;
        }
        if (kind == ModNetworking.TelegraphKind.GUARD_SHARDS
                || kind == ModNetworking.TelegraphKind.GUARD_WAVE
                || kind == ModNetworking.TelegraphKind.LUNAR_MARK
                || kind == ModNetworking.TelegraphKind.LUNAR_WAVE
                || kind == ModNetworking.TelegraphKind.LUNAR_RAY
                || kind == ModNetworking.TelegraphKind.LUNAR_BITS
                || kind == ModNetworking.TelegraphKind.LUNAR_RIFT_GATE
                || kind == ModNetworking.TelegraphKind.LUNAR_FRACTURE_SLASH
                || kind == ModNetworking.TelegraphKind.LUNAR_COMET_BEAM
                || kind == ModNetworking.TelegraphKind.LUNAR_ERUPTION_PILLAR
                || kind == ModNetworking.TelegraphKind.LUNAR_SPIRIT_AVATAR
                || kind == ModNetworking.TelegraphKind.LUNAR_AFTERIMAGE
                || kind == ModNetworking.TelegraphKind.LUNAR_FROST_SPIRE
                || kind == ModNetworking.TelegraphKind.LUNAR_STAR_LIGHTNING
                || kind == ModNetworking.TelegraphKind.LUNAR_TWIN_IMPACT
                || kind == ModNetworking.TelegraphKind.LUNAR_ROTATING_CAGE
                || kind == ModNetworking.TelegraphKind.LUNAR_CHECKER_GRID) {
            CataclysmLunarVfx.add(kind,
                    new Vec3(payload.x(), payload.y(), payload.z()),
                    new Vec3(payload.endX(), payload.endY(), payload.endZ()),
                    payload.radius(), payload.durationTicks(), payload.argbColor());
            return;
        }
        TELEGRAPHS.add(new ActiveTelegraph(
                kind,
                new Vec3(payload.x(), payload.y(), payload.z()),
                new Vec3(payload.endX(), payload.endY(), payload.endZ()),
                payload.radius(),
                Math.max(1, payload.durationTicks()),
                payload.argbColor()
        ));
    }

    public static void clientTick() {
        if (Minecraft.getInstance().isPaused()) return;
        if (shakeTicksRemaining > 0) {
            shakeTicksRemaining--;
            if (shakeTicksRemaining == 0) {
                shakeIntensity = 0.0F;
            }
        }
        if (ambientShakeHold > 0) {
            ambientShakeHold--;
            if (ambientShakeHold == 0) {
                ambientShake = 0.0F;
            }
        } else {
            ambientShake = 0.0F;
        }
        TELEGRAPHS.removeIf(t -> ++t.age >= t.duration);
    }

    public static void clearAll() {
        TELEGRAPHS.clear();
        shakeIntensity = 0.0F;
        shakeTicksRemaining = 0;
        ambientShake = 0.0F;
        ambientShakeHold = 0;
    }

    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        float impactAmp = 0.0F;
        if (shakeTicksRemaining > 0 && shakeIntensity > 0.001F) {
            float progress = (float) shakeTicksRemaining / (float) shakeDurationMax;
            impactAmp = shakeIntensity * progress * 2.2F;
        }
        float totalAmp = Math.max(impactAmp, ambientShake * 1.35F);
        if (totalAmp <= 0.001F) {
            return;
        }
        double time = (Minecraft.getInstance().level != null ? Minecraft.getInstance().level.getGameTime() : 0L) + event.getPartialTick();
        float yawOffset = (float) (Math.sin(time * 2.9) * totalAmp);
        float pitchOffset = (float) (Math.cos(time * 3.5) * totalAmp * 0.82F);
        float rollOffset = (float) (Math.sin(time * 2.2) * totalAmp * 0.58F);
        event.setYaw(event.getYaw() + yawOffset);
        event.setPitch(event.getPitch() + pitchOffset);
        event.setRoll(event.getRoll() + rollOffset);
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || TELEGRAPHS.isEmpty()
                || LunarShaderCompat.isRenderingShadowPass()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.lightning());
        float partialTick = event.getPartialTick();

        Matrix4f mat = poseStack.last().pose();

        for (ActiveTelegraph t : TELEGRAPHS) {
            float progress = Math.min(1.0F, (t.age + partialTick) / t.duration);
            float alpha = (((t.argb >>> 24) & 0xFF) / 255.0F) * (1.0F - progress * 0.45F);
            float r = ((t.argb >>> 16) & 0xFF) / 255.0F;
            float g = ((t.argb >>> 8) & 0xFF) / 255.0F;
            float b = (t.argb & 0xFF) / 255.0F;
            Vec3 relStart = t.start.subtract(cam);
            Vec3 relEnd = t.end.subtract(cam);

            switch (t.kind) {
                case SOLAR_MARK -> {
                    Vec3 floor = relStart.add(0, 0.10, 0);
                    float outer = t.radius;
                    float border = Math.max(0.28F, Math.min(0.65F, outer * 0.09F));
                    float fillR = Math.max(0.12F, outer * progress);
                    drawRing(consumer, mat, floor.x, floor.y, floor.z, outer, Math.max(0.05F, outer - border), 40, r, g, b, Math.min(1.0F, alpha * 1.1F));
                    drawRing(consumer, mat, floor.x, floor.y - 0.02, floor.z, fillR, 0.02F, 36, r, g, b, alpha * 0.24F);
                    drawRing(consumer, mat, floor.x, floor.y + 0.02, floor.z, fillR, Math.max(0.04F, fillR - 0.24F), 36, 1.0F, 0.95F, 0.58F, alpha * 0.92F);
                    GuardSkillVfx.floorRing(consumer, mat, floor.add(0, 0.03, 0), outer, alpha * 0.85F, t.argb & 0xFFFFFF);
                }
                case SOLAR_WAVE -> {
                    Vec3 floor = relStart.add(0, 0.14, 0);
                    float radius = (float) (t.end.x + (t.radius - t.end.x) * progress);
                    float band = Math.max(0.55F, Math.min(1.25F, radius * 0.14F));
                    drawRing(consumer, mat, floor.x, floor.y, floor.z, radius, Math.max(0.08F, radius - band), 44, r, g, b, Math.min(1.0F, alpha * 1.15F));
                    drawRing(consumer, mat, floor.x, floor.y + 0.18, floor.z, radius * 0.96F, Math.max(0.05F, radius * 0.96F - band * 0.45F), 44, 1.0F, 0.94F, 0.56F, alpha * 0.95F);
                    GuardSkillVfx.floorRing(consumer, mat, floor.add(0, 0.06, 0), radius, alpha * 0.9F, t.argb & 0xFFFFFF);
                    GuardSkillVfx.floorRing(consumer, mat, floor.add(0, 0.22, 0), radius * 0.92, alpha * 0.8F, 0xFFF194);
                }
                case SOLAR_RAY -> SolarVoxelFx.ray(consumer, mat, relStart, relEnd, t.radius, r, g, b, alpha);
                case SOLAR_BITS -> SolarVoxelFx.burst(consumer, mat, relStart, t.radius, r, g, b, progress);
                case CIRCLE -> {
                    drawRing(consumer, mat, relStart.x, relStart.y + 0.08, relStart.z, t.radius, t.radius * 0.85F, 36, r, g, b, alpha);
                    float inner = t.radius * progress;
                    drawRing(consumer, mat, relStart.x, relStart.y + 0.09, relStart.z, inner, Math.max(0.05F, inner - 0.18F), 32, r, g, b, alpha * 0.9F);
                }
                case SHOCKWAVE_RING -> {
                    float outer = Math.max(0.6F, t.radius * progress);
                    float inner = Math.max(0.1F, outer - 0.85F);
                    drawRing(consumer, mat, relStart.x, relStart.y + 0.14, relStart.z, outer, inner, 44, r, g, b, alpha);
                }
                case CHARGE_LANE -> drawLane(consumer, mat, relStart, relEnd, t.radius, r, g, b, alpha);
                case CROSS_SIGIL -> {
                    double y = relStart.y + 0.09;
                    float len = t.radius;
                    drawFlatRibbon(consumer, mat, relStart.x - len, y, relStart.z, relStart.x + len, y, relStart.z, 0.35F, r, g, b, alpha);
                    drawFlatRibbon(consumer, mat, relStart.x, y, relStart.z - len, relStart.x, y, relStart.z + len, 0.35F, r, g, b, alpha);
                    drawRing(consumer, mat, relStart.x, y + 0.01, relStart.z, len * 0.55F, len * 0.45F, 24, r, g, b, alpha);
                }
                case LASER_BEAM -> drawBeam(consumer, mat, relStart, relEnd, t.radius, r, g, b, alpha);
                default -> {}
            }
        }

        bufferSource.endBatch(RenderType.lightning());
    }

    private static void drawRing(VertexConsumer vc, Matrix4f mat, double cx, double cy, double cz,
                                 float outerR, float innerR, int segments, float r, float g, float b, float a) {
        for (int i = 0; i < segments; i++) {
            double a0 = (Math.PI * 2.0 * i) / segments;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segments;
            float ox0 = (float) (cx + Math.cos(a0) * outerR);
            float oz0 = (float) (cz + Math.sin(a0) * outerR);
            float ox1 = (float) (cx + Math.cos(a1) * outerR);
            float oz1 = (float) (cz + Math.sin(a1) * outerR);
            float ix0 = (float) (cx + Math.cos(a0) * innerR);
            float iz0 = (float) (cz + Math.sin(a0) * innerR);
            float ix1 = (float) (cx + Math.cos(a1) * innerR);
            float iz1 = (float) (cz + Math.sin(a1) * innerR);
            float fy = (float) cy;
            vc.vertex(mat, ix0, fy, iz0).color(r, g, b, a).endVertex();
            vc.vertex(mat, ix1, fy, iz1).color(r, g, b, a).endVertex();
            vc.vertex(mat, ox1, fy, oz1).color(r, g, b, a).endVertex();
            vc.vertex(mat, ox0, fy, oz0).color(r, g, b, a).endVertex();
        }
    }

    private static void drawLane(VertexConsumer vc, Matrix4f mat, Vec3 start, Vec3 end,
                                 float halfWidth, float r, float g, float b, float a) {
        double y = Math.min(start.y, end.y) + 0.08;
        drawFlatRibbon(vc, mat, start.x, y, start.z, end.x, y, end.z, halfWidth, r, g, b, a * 0.7F);
        drawFlatRibbon(vc, mat, start.x, y + 0.02, start.z, end.x, y + 0.02, end.z, halfWidth * 0.2F, 1.0F, 1.0F, 1.0F, a);
    }

    private static void drawFlatRibbon(VertexConsumer vc, Matrix4f mat,
                                       double x0, double y0, double z0,
                                       double x1, double y1, double z1,
                                       float halfWidth, float r, float g, float b, float a) {
        double dx = x1 - x0;
        double dz = z1 - z0;
        double len = Math.hypot(dx, dz);
        if (len < 1.0e-5) {
            return;
        }
        double px = (-dz / len) * halfWidth;
        double pz = (dx / len) * halfWidth;
        vc.vertex(mat, (float) (x0 - px), (float) y0, (float) (z0 - pz)).color(r, g, b, a).endVertex();
        vc.vertex(mat, (float) (x0 + px), (float) y0, (float) (z0 + pz)).color(r, g, b, a).endVertex();
        vc.vertex(mat, (float) (x1 + px), (float) y1, (float) (z1 + pz)).color(r, g, b, a).endVertex();
        vc.vertex(mat, (float) (x1 - px), (float) y1, (float) (z1 - pz)).color(r, g, b, a).endVertex();
    }

    private static void drawBeam(VertexConsumer vc, Matrix4f mat, Vec3 start, Vec3 end,
                                 float halfWidth, float r, float g, float b, float a) {
        Vec3 dir = end.subtract(start);
        if (dir.lengthSqr() < 1.0e-6) {
            return;
        }
        Vec3 norm = dir.normalize();
        Vec3 side = norm.cross(new Vec3(0.0, 1.0, 0.0));
        if (side.lengthSqr() < 1.0e-4) {
            side = new Vec3(1.0, 0.0, 0.0);
        } else {
            side = side.normalize();
        }
        Vec3 up = side.cross(norm).normalize();
        drawBeamPlane(vc, mat, start, end, side.scale(halfWidth), r, g, b, a);
        drawBeamPlane(vc, mat, start, end, up.scale(halfWidth), r, g, b, a);
        drawBeamPlane(vc, mat, start, end, side.scale(halfWidth * 0.42), 1.0F, 0.98F, 0.92F, Math.min(1.0F, a * 1.25F));
        drawBeamPlane(vc, mat, start, end, up.scale(halfWidth * 0.42), 1.0F, 0.98F, 0.92F, Math.min(1.0F, a * 1.25F));
    }

    private static void drawBeamPlane(VertexConsumer vc, Matrix4f mat, Vec3 s, Vec3 e, Vec3 offset,
                                      float r, float g, float b, float a) {
        Vec3 s0 = s.subtract(offset);
        Vec3 s1 = s.add(offset);
        Vec3 e1 = e.add(offset);
        Vec3 e0 = e.subtract(offset);
        vc.vertex(mat, (float) s0.x, (float) s0.y, (float) s0.z).color(r, g, b, a).endVertex();
        vc.vertex(mat, (float) s1.x, (float) s1.y, (float) s1.z).color(r, g, b, a).endVertex();
        vc.vertex(mat, (float) e1.x, (float) e1.y, (float) e1.z).color(r, g, b, a).endVertex();
        vc.vertex(mat, (float) e0.x, (float) e0.y, (float) e0.z).color(r, g, b, a).endVertex();
    }

    private static final class ActiveTelegraph {
        final ModNetworking.TelegraphKind kind;
        final Vec3 start;
        final Vec3 end;
        final float radius;
        final int duration;
        final int argb;
        int age;

        ActiveTelegraph(ModNetworking.TelegraphKind kind, Vec3 start, Vec3 end, float radius, int duration, int argb) {
            this.kind = kind;
            this.start = start;
            this.end = end;
            this.radius = radius;
            this.duration = duration;
            this.argb = argb;
        }
    }
}

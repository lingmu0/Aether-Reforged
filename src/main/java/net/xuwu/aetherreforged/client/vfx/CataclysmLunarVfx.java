package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.xuwu.aetherreforged.network.ModNetworking;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Pure "The Illusioner"-Inspired Cosmic Geometry &amp; Plasma VFX Engine for
 * 「传奇月灵 · 苍夜星主（Astral Lunaris）」:
 * <ul>
 *   <li>Screen-space AA razor-thin glowing Vector Rings ({@link LunarSpellShaders#MODE_VECTOR_RING})</li>
 *   <li>Crisp 4-pointed diamond Star-Flares &amp; Cross-Needles ({@link LunarSpellShaders#MODE_STAR_FLARE})</li>
 *   <li>Silky color-gradient 3D motion ribbons, razor lasers &amp; crackling plasma lightning arcs</li>
 *   <li>Dual-layer shader Minecraft Cube cores &amp; crackling starfield cosmic spatial rifts</li>
 * </ul>
 */
public final class CataclysmLunarVfx {
    private static final List<ActiveFx> EFFECTS = new ArrayList<>();
    private static final Random RNG = new Random();

    // Signature Illusioner Cosmic Palette
    public static final float CYAN_R = 0.24F, CYAN_G = 0.90F, CYAN_B = 1.00F;
    public static final float COBALT_R = 0.24F, COBALT_G = 0.48F, COBALT_B = 1.00F;
    public static final float VIOLET_R = 0.74F, VIOLET_G = 0.26F, VIOLET_B = 1.00F;
    public static final float MAGENTA_R = 0.96F, MAGENTA_G = 0.34F, MAGENTA_B = 1.00F;

    private CataclysmLunarVfx() {}

    public static void add(ModNetworking.TelegraphKind kind, Vec3 start, Vec3 end,
                           float radius, int durationTicks, int argb) {
        if (kind == ModNetworking.TelegraphKind.LUNAR_FROST_SPIRE) {
            return;
        }
        if (kind == ModNetworking.TelegraphKind.LUNAR_COMET_BEAM) {
            boolean charging = radius <= 0.40F;
            if (!charging) {
                // Immediately terminate lingering charge-up orb/guide beam the instant the live mega-beam ignites!
                EFFECTS.removeIf(e -> e.kind == kind && e.radius <= 0.40F);
            }
            for (ActiveFx existing : EFFECTS) {
                if (existing.kind == kind && (existing.radius <= 0.40F) == charging) {
                    existing.updateTarget(start, end, radius, Math.max(2, durationTicks));
                    return;
                }
            }
        }
        if (EFFECTS.size() > 160) {
            EFFECTS.remove(0);
        }
        ActiveFx fx = new ActiveFx(kind, start, end, radius, Math.max(2, durationTicks), argb);
        EFFECTS.add(fx);
        emitSpawnChoreography(fx);
    }

    public static void clientTick() {
        if (Minecraft.getInstance().isPaused()) return;
        for (int i = EFFECTS.size() - 1; i >= 0; i--) {
            ActiveFx fx = EFFECTS.get(i);
            emitLiveChoreography(fx);
            if (++fx.age >= fx.duration) {
                EFFECTS.remove(i);
            }
        }
        LunarRibbonTrails.clientTick();
        LunarIllusionerParticles.clientTick();
    }

    public static void clearAll() {
        EFFECTS.clear();
        LunarRibbonTrails.clearAll();
        LunarIllusionerParticles.clearAll();
        LunarEldenParticles.clearAll();
        LunarVoxelParticles.clearAll();
    }

    // =========================================================================
    // 1. Spawn & Live Illusioner Star-Spark / Needle-Streak Choreography
    // =========================================================================
    private static void emitSpawnChoreography(ActiveFx fx) {
        boolean p2 = LunarVoxelFx.isPhase2Color(fx.argb);
        float pr = p2 ? VIOLET_R : CYAN_R;
        float pg = p2 ? VIOLET_G : CYAN_G;
        float pb = 1.00F;

        switch (fx.kind) {
            case LUNAR_BITS -> {
                LunarIllusionerParticles.spawnRing(fx.start, fx.radius * 0.25F, fx.radius * 1.45F, 13,
                        pr, pg, pb, 0.90F, 0.35F, 0.25F);
                LunarIllusionerParticles.spawnRing(fx.start, fx.radius * 0.18F, fx.radius * 1.15F, 11,
                        p2 ? CYAN_R : VIOLET_R, p2 ? CYAN_G : VIOLET_G, 1.0F, 0.78F, -0.42F, 0.38F);
                int count = Mth.clamp((int) (fx.radius * 5.0F), 12, 26);
                for (int i = 0; i < count; i++) {
                    Vec3 dir = randomSphereDir();
                    double spd = 0.22 + RNG.nextDouble() * (0.34 + fx.radius * 0.05);
                    boolean alt = (i % 3 == 0);
                    float cr = alt ? (p2 ? CYAN_R : MAGENTA_R) : pr;
                    float cg = alt ? (p2 ? CYAN_G : MAGENTA_G) : pg;
                    if (i % 2 == 0) {
                        LunarIllusionerParticles.spawnNeedle(fx.start, dir.scale(spd),
                                0.055F + RNG.nextFloat() * 0.035F, 5.2F, 10 + RNG.nextInt(7),
                                cr, cg, 1.0F, 0.94F, 0.88F, 0.0F);
                    } else {
                        LunarIllusionerParticles.spawnStar(fx.start, dir.scale(spd * 0.75),
                                0.24F + RNG.nextFloat() * 0.16F, 0.02F, 12 + RNG.nextInt(8),
                                cr, cg, 1.0F, 0.92F, 0.90F, 0.0F);
                    }
                }
            }
            case LUNAR_WAVE -> {
                LunarMirrorWaterRenderer.spawnImpactRipple(fx.start.x, fx.start.z, fx.radius > 24.0F ? 1.95F : 1.55F);
                LunarIllusionerParticles.spawnRing(fx.start.add(0, 0.12, 0), 0.8F, fx.radius * 1.04F, fx.duration,
                        pr, pg, pb, 0.88F, 0, 0);
                for (int i = 0; i < 16; i++) {
                    double ang = RNG.nextDouble() * Mth.TWO_PI;
                    double spd = 0.28 + RNG.nextDouble() * 0.36;
                    LunarIllusionerParticles.spawnNeedle(
                            fx.start.add(Math.cos(ang) * 0.8, 0.24, Math.sin(ang) * 0.8),
                            new Vec3(Math.cos(ang) * spd, 0.08 + RNG.nextDouble() * 0.16, Math.sin(ang) * spd),
                            0.055F, 5.0F, 12 + RNG.nextInt(6), pr, pg, pb, 0.92F, 0.90F, -0.006F);
                }
            }
            case LUNAR_ERUPTION_PILLAR -> {
                LunarMirrorWaterRenderer.spawnImpactRipple(fx.start.x, fx.start.z, 1.90F);
                LunarIllusionerParticles.spawnRing(fx.start.add(0, 0.12, 0), 0.9F, fx.radius * 1.55F, 18,
                        MAGENTA_R, MAGENTA_G, 1.0F, 0.92F, 0, 0);
                LunarIllusionerParticles.spawnRing(fx.start.add(0, 0.18, 0), 0.5F, fx.radius * 1.15F, 14,
                        CYAN_R, CYAN_G, 1.0F, 0.82F, 0, 0);
                for (int i = 0; i < 24; i++) {
                    double ang = RNG.nextDouble() * Mth.TWO_PI;
                    double rad = RNG.nextDouble() * fx.radius * 0.65;
                    Vec3 p = fx.start.add(Math.cos(ang) * rad, 0.25 + RNG.nextDouble() * 1.4, Math.sin(ang) * rad);
                    Vec3 v = new Vec3(Math.cos(ang) * 0.14, 0.45 + RNG.nextDouble() * 0.65, Math.sin(ang) * 0.14);
                    boolean cy = (i % 3 == 0);
                    LunarIllusionerParticles.spawnNeedle(p, v, 0.06F, 5.4F, 14 + RNG.nextInt(8),
                            cy ? CYAN_R : MAGENTA_R, cy ? CYAN_G : MAGENTA_G, 1.0F, 0.95F, 0.92F, -0.008F);
                }
            }
            case LUNAR_RIFT_GATE -> {
                for (int i = 0; i < 12; i++) {
                    Vec3 dir = randomSphereDir();
                    LunarIllusionerParticles.spawnStar(fx.start.add(dir.scale(0.55)), dir.scale(0.09),
                            0.22F, 0.02F, 14 + RNG.nextInt(8), pr, pg, pb, 0.92F, 0.93F, 0.002F);
                }
            }
            case LUNAR_AFTERIMAGE -> {
                LunarIllusionerParticles.spawnRing(fx.start.add(0, 1.4, 0), 0.6F, 3.2F, 14,
                        VIOLET_R, VIOLET_G, 1.0F, 0.88F, 0.55F, 0.28F);
                LunarIllusionerParticles.spawnRing(fx.start.add(0, 1.4, 0), 0.4F, 2.5F, 12,
                        CYAN_R, CYAN_G, 1.0F, 0.82F, -0.45F, -0.35F);
                for (int i = 0; i < 14; i++) {
                    Vec3 off = new Vec3((RNG.nextDouble() - 0.5) * 1.6, 0.4 + RNG.nextDouble() * 2.4, (RNG.nextDouble() - 0.5) * 1.6);
                    LunarIllusionerParticles.spawnStar(fx.start.add(off), new Vec3(0, 0.06 + RNG.nextDouble() * 0.06, 0),
                            0.24F, 0.02F, 16, i % 2 == 0 ? CYAN_R : VIOLET_R, i % 2 == 0 ? CYAN_G : VIOLET_G,
                            1.0F, 0.90F, 0.94F, 0.0F);
                }
            }
            case LUNAR_TWIN_IMPACT -> {
                int style = Math.round((float) fx.end.y);
                float cr = style == 0 ? CYAN_R : (style == 1 ? VIOLET_R : MAGENTA_R);
                float cg = style == 0 ? CYAN_G : (style == 1 ? VIOLET_G : MAGENTA_G);
                LunarMirrorWaterRenderer.spawnImpactRipple(fx.start.x, fx.start.z, 2.0F);
                LunarIllusionerParticles.spawnRing(fx.start.add(0, 0.14, 0), 1.4F, 9.5F, 18,
                        cr, cg, 1.0F, 0.95F, 0, 0);
                LunarIllusionerParticles.spawnRing(fx.start.add(0, 1.2, 0), 1.2F, 7.5F, 15,
                        style == 0 ? COBALT_R : CYAN_R, style == 0 ? COBALT_G : CYAN_G, 1.0F, 0.86F, 0.45F, 0.25F);
                for (int i = 0; i < 28; i++) {
                    double ang = RNG.nextDouble() * Mth.TWO_PI;
                    double spd = 0.34 + RNG.nextDouble() * 0.56;
                    Vec3 vel = new Vec3(Math.cos(ang) * spd, 0.22 + RNG.nextDouble() * 0.48, Math.sin(ang) * spd);
                    boolean alt = (i % 3 == 0);
                    LunarIllusionerParticles.spawnNeedle(fx.start.add(0, 0.5, 0), vel,
                            0.065F, 5.4F, 14 + RNG.nextInt(8),
                            alt ? CYAN_R : cr, alt ? CYAN_G : cg, 1.0F, 0.95F, 0.91F, -0.012F);
                }
            }
            default -> {}
        }
    }

    private static void emitLiveChoreography(ActiveFx fx) {
        float progress = Mth.clamp((float) fx.age / fx.duration, 0.0F, 1.0F);
        boolean p2 = LunarVoxelFx.isPhase2Color(fx.argb);
        float pr = p2 ? VIOLET_R : CYAN_R;
        float pg = p2 ? VIOLET_G : CYAN_G;
        float pb = 1.00F;

        switch (fx.kind) {
            case LUNAR_MARK -> {
                boolean gravityPull = fx.end.y > fx.start.y + 0.5;
                if (fx.age % 3 == 0) {
                    int n = fx.radius > 14.0F ? 3 : 2;
                    for (int i = 0; i < n; i++) {
                        double ang = RNG.nextDouble() * Mth.TWO_PI;
                        Vec3 p = fx.start.add(Math.cos(ang) * fx.radius, 0.14, Math.sin(ang) * fx.radius);
                        LunarIllusionerParticles.spawnStar(p, new Vec3(0, 0.07 + RNG.nextDouble() * 0.06, 0),
                                0.18F, 0.02F, 12, pr, pg, pb, 0.85F, 0.95F, 0.0F);
                    }
                }
                if (gravityPull) {
                    for (int i = 0; i < 5; i++) {
                        double ang = RNG.nextDouble() * Mth.TWO_PI;
                        double dist = fx.radius * (0.35 + RNG.nextDouble() * 0.85);
                        Vec3 spawnP = fx.start.add(Math.cos(ang) * dist, 0.18 + RNG.nextDouble() * 0.55, Math.sin(ang) * dist);
                        Vec3 inward = new Vec3(-Math.cos(ang) * 0.85 - Math.sin(ang) * 0.35, 0.02,
                                -Math.sin(ang) * 0.85 + Math.cos(ang) * 0.35).scale(0.55 + RNG.nextDouble() * 0.40);
                        LunarIllusionerParticles.spawnNeedle(spawnP, inward, 0.048F, 4.6F, 10,
                                i % 2 == 0 ? CYAN_R : VIOLET_R, i % 2 == 0 ? CYAN_G : VIOLET_G, 1.0F, 0.92F, 0.96F, 0.0F);
                    }
                }
            }
            case LUNAR_WAVE -> {
                float eased = 1.0F - (1.0F - progress) * (1.0F - progress);
                float startR = (float) Math.max(0.0, fx.end.y - fx.start.y);
                float curR = Math.max(0.95F, Mth.lerp(eased, startR, fx.radius));
                int count = fx.radius > 16.0F ? 6 : 4;
                for (int i = 0; i < count; i++) {
                    double ang = RNG.nextDouble() * Mth.TWO_PI;
                    Vec3 p = fx.start.add(Math.cos(ang) * curR, 0.24 + RNG.nextDouble() * 0.45, Math.sin(ang) * curR);
                    Vec3 v = new Vec3(Math.cos(ang) * 0.24, 0.10 + RNG.nextDouble() * 0.14, Math.sin(ang) * 0.24);
                    if (i % 2 == 0) {
                        LunarIllusionerParticles.spawnNeedle(p, v, 0.045F, 4.4F, 9, pr, pg, pb, 0.92F, 0.91F, -0.008F);
                    } else {
                        LunarIllusionerParticles.spawnStar(p, v.scale(0.6), 0.22F, 0.02F, 10,
                                p2 ? MAGENTA_R : CYAN_R, p2 ? MAGENTA_G : CYAN_G, 1.0F, 0.88F, 0.92F, 0.0F);
                    }
                }
            }
            case LUNAR_RAY -> {
                if (fx.radius > 0.22F) {
                    Vec3 d = fx.end.subtract(fx.start);
                    Vec3 dir = d.lengthSqr() > 0.01 ? d.normalize() : new Vec3(0, 0, 1);
                    for (int i = 0; i < 3; i++) {
                        Vec3 p = fx.start.add(d.scale(RNG.nextDouble())).add(randomSphereDir().scale(fx.radius * 0.65));
                        LunarIllusionerParticles.spawnNeedle(p, dir.scale(0.48), 0.042F, 4.4F, 7,
                                i == 0 ? CYAN_R : pr, i == 0 ? CYAN_G : pg, 1.0F, 0.92F, 0.90F, 0.0F);
                    }
                }
            }
            case LUNAR_COMET_BEAM -> {
                Vec3 d = fx.end.subtract(fx.start);
                Vec3 dir = d.lengthSqr() > 0.01 ? d.normalize() : new Vec3(0, 0, 1);
                if (fx.radius <= 0.40F) {
                    for (int i = 0; i < 4; i++) {
                        Vec3 off = randomSphereDir().scale(2.4 + RNG.nextDouble() * 2.6);
                        LunarIllusionerParticles.spawnNeedle(fx.start.add(off), off.scale(-0.18),
                                0.048F, 4.8F, 8, i % 2 == 0 ? CYAN_R : MAGENTA_R, i % 2 == 0 ? CYAN_G : MAGENTA_G,
                                1.0F, 0.94F, 0.94F, 0.0F);
                    }
                } else {
                    for (int i = 0; i < 8; i++) {
                        Vec3 p = fx.start.add(d.scale(RNG.nextDouble())).add(randomSphereDir().scale(fx.radius * 1.1));
                        boolean alt = (i % 2 == 0);
                        if (i % 3 == 0) {
                            LunarIllusionerParticles.spawnStar(p, dir.scale(0.55), 0.30F, 0.03F, 8,
                                    alt ? CYAN_R : MAGENTA_R, alt ? CYAN_G : MAGENTA_G, 1.0F, 0.94F, 0.93F, 0.0F);
                        } else {
                            LunarIllusionerParticles.spawnNeedle(p, dir.scale(0.85 + RNG.nextDouble() * 0.45),
                                    0.055F, 5.2F, 7, alt ? CYAN_R : VIOLET_R, alt ? CYAN_G : VIOLET_G, 1.0F,
                                    0.94F, 0.94F, 0.0F);
                        }
                    }
                }
            }
            case LUNAR_RIFT_GATE -> {
                if (fx.age % 2 == 0) {
                    Vec3 off = randomSphereDir().scale(1.1 * fx.radius);
                    LunarIllusionerParticles.spawnStar(fx.start.add(off), off.scale(-0.06),
                            0.18F, 0.02F, 12, pr, pg, pb, 0.88F, 0.95F, 0.0F);
                }
            }
            case LUNAR_FRACTURE_SLASH -> {
                if (fx.age == Math.round(fx.duration * 0.62F)) {
                    Vec3 d = fx.end.subtract(fx.start);
                    Vec3 mid = fx.start.lerp(fx.end, 0.5);
                    LunarIllusionerParticles.spawnRing(mid, 0.6F, fx.radius * 2.4F, 12,
                            MAGENTA_R, MAGENTA_G, 1.0F, 0.92F, 0.4F, 0.2F);
                    for (int k = 0; k < 16; k++) {
                        Vec3 p = fx.start.add(d.scale(RNG.nextDouble()));
                        LunarIllusionerParticles.spawnNeedle(p, randomSphereDir().scale(0.32).add(0, 0.16, 0),
                                0.052F, 5.0F, 11, k % 2 == 0 ? MAGENTA_R : CYAN_R, k % 2 == 0 ? MAGENTA_G : CYAN_G,
                                1.0F, 0.95F, 0.90F, 0.0F);
                    }
                }
            }
            case LUNAR_STAR_LIGHTNING -> {
                int strikeTick = 14;
                if (fx.age < strikeTick && fx.age % 2 == 0) {
                    double ang = RNG.nextDouble() * Mth.TWO_PI;
                    Vec3 p = fx.start.add(Math.cos(ang) * fx.radius * 0.85, 0.16, Math.sin(ang) * fx.radius * 0.85);
                    LunarIllusionerParticles.spawnNeedle(p, new Vec3(0, 0.32 + RNG.nextDouble() * 0.25, 0),
                            0.042F, 4.2F, 8, VIOLET_R, VIOLET_G, 1.0F, 0.90F, 0.94F, 0.0F);
                } else if (fx.age == strikeTick) {
                    LunarMirrorWaterRenderer.spawnImpactRipple(fx.start.x, fx.start.z, 1.70F);
                    LunarIllusionerParticles.spawnRing(fx.start.add(0, 0.14, 0), 0.55F, fx.radius * 1.75F, 14,
                            MAGENTA_R, MAGENTA_G, 1.0F, 0.95F, 0, 0);
                    LunarIllusionerParticles.spawnRing(fx.start.add(0, 0.22, 0), 0.35F, fx.radius * 1.30F, 11,
                            CYAN_R, CYAN_G, 1.0F, 0.86F, 0, 0);
                    for (int i = 0; i < 18; i++) {
                        double ang = RNG.nextDouble() * Mth.TWO_PI;
                        Vec3 vel = new Vec3(Math.cos(ang) * (0.24 + RNG.nextDouble() * 0.42),
                                0.26 + RNG.nextDouble() * 0.55, Math.sin(ang) * (0.24 + RNG.nextDouble() * 0.42));
                        boolean cy = (i % 3 == 0);
                        LunarIllusionerParticles.spawnNeedle(fx.start.add(0, 0.4, 0), vel,
                                0.056F, 5.2F, 12 + RNG.nextInt(6),
                                cy ? CYAN_R : MAGENTA_R, cy ? CYAN_G : MAGENTA_G, 1.0F, 0.96F, 0.90F, -0.014F);
                    }
                }
            }
            case LUNAR_ROTATING_CAGE -> {
                double baseAngle = fx.end.x;
                double angVel = fx.end.y;
                int spokes = Math.max(1, Math.round((float) fx.end.z));
                double curAngle = baseAngle + fx.age * angVel;
                if (fx.age % 2 == 0) {
                    for (int k = 0; k < spokes; k++) {
                        double a = curAngle + k * (Mth.TWO_PI / spokes);
                        double dist = 3.5 + RNG.nextDouble() * (fx.radius - 5.0);
                        Vec3 p = fx.start.add(Math.cos(a) * dist, (RNG.nextDouble() - 0.5) * 0.35, Math.sin(a) * dist);
                        LunarIllusionerParticles.spawnStar(p, new Vec3(-Math.sin(a) * 0.16, 0.05, Math.cos(a) * 0.16),
                                0.20F, 0.02F, 9, k % 2 == 0 ? VIOLET_R : CYAN_R, k % 2 == 0 ? VIOLET_G : CYAN_G,
                                1.0F, 0.88F, 0.92F, 0.0F);
                    }
                }
            }
            case LUNAR_TWIN_IMPACT -> {
                int style = Math.round((float) fx.end.y);
                float cr = style == 0 ? CYAN_R : (style == 1 ? VIOLET_R : MAGENTA_R);
                float cg = style == 0 ? CYAN_G : (style == 1 ? VIOLET_G : MAGENTA_G);
                float curR = Math.max(1.2F, fx.radius * progress);
                for (int i = 0; i < 8; i++) {
                    double ang = RNG.nextDouble() * Mth.TWO_PI;
                    Vec3 p = fx.start.add(Math.cos(ang) * curR, 0.28 + RNG.nextDouble() * 0.45, Math.sin(ang) * curR);
                    Vec3 v = new Vec3(Math.cos(ang) * 0.26, 0.14 + RNG.nextDouble() * 0.18, Math.sin(ang) * 0.26);
                    if (i % 2 == 0) {
                        LunarIllusionerParticles.spawnNeedle(p, v, 0.050F, 4.6F, 10, cr, cg, 1.0F, 0.92F, 0.91F, -0.010F);
                    } else {
                        LunarIllusionerParticles.spawnStar(p, v.scale(0.55), 0.24F, 0.02F, 10,
                                style == 2 ? CYAN_R : cr, style == 2 ? CYAN_G : cg, 1.0F, 0.88F, 0.92F, 0.0F);
                    }
                }
            }
            case LUNAR_CHECKER_GRID -> {
                double gridYaw = fx.end.x;
                double cellSize = fx.end.y;
                int parity = fx.end.z >= 0.0 ? 0 : 1;
                int warnTicks = Math.max(4, Math.round((float) Math.abs(fx.end.z)));
                int dim = Math.max(3, Math.round(fx.radius));
                int half = dim / 2;
                double cos = Math.cos(gridYaw), sin = Math.sin(gridYaw);

                if (fx.age < warnTicks && fx.age % 3 == 0) {
                    for (int n = 0; n < 4; n++) {
                        int ix = RNG.nextInt(dim) - half;
                        int iz = RNG.nextInt(dim) - half;
                        if (Math.floorMod(ix + iz, 2) != parity) continue;
                        double lx = ix * cellSize + (RNG.nextDouble() - 0.5) * cellSize * 0.65;
                        double lz = iz * cellSize + (RNG.nextDouble() - 0.5) * cellSize * 0.65;
                        Vec3 p = fx.start.add(lx * cos - lz * sin, 0.14, lx * sin + lz * cos);
                        LunarIllusionerParticles.spawnStar(p, new Vec3(0, 0.09 + RNG.nextDouble() * 0.08, 0),
                                0.20F, 0.02F, 10, pr, pg, pb, 0.86F, 0.94F, 0.0F);
                    }
                } else if (fx.age == warnTicks) {
                    LunarMirrorWaterRenderer.spawnImpactRipple(fx.start.x, fx.start.z, 1.65F);
                    for (int ix = -half; ix <= half; ix++) {
                        for (int iz = -half; iz <= half; iz++) {
                            if (Math.floorMod(ix + iz, 2) != parity) continue;
                            double lx = ix * cellSize;
                            double lz = iz * cellSize;
                            Vec3 cellCenter = fx.start.add(lx * cos - lz * sin, 0.18, lx * sin + lz * cos);
                            for (int s = 0; s < 3; s++) {
                                Vec3 off = new Vec3((RNG.nextDouble() - 0.5) * cellSize * 0.6, 0.1, (RNG.nextDouble() - 0.5) * cellSize * 0.6);
                                boolean alt = (s == 0);
                                LunarIllusionerParticles.spawnNeedle(cellCenter.add(off),
                                        new Vec3(0, 0.42 + RNG.nextDouble() * 0.48, 0),
                                        0.048F, 5.2F, 10 + RNG.nextInt(5),
                                        alt ? (p2 ? CYAN_R : MAGENTA_R) : pr,
                                        alt ? (p2 ? CYAN_G : MAGENTA_G) : pg,
                                        1.0F, 0.92F, 0.92F, -0.008F);
                            }
                        }
                    }
                }
            }
            default -> {}
        }
    }

    private static Vec3 randomSphereDir() {
        double u = RNG.nextDouble() * 2.0 - 1.0;
        double a = RNG.nextDouble() * Mth.TWO_PI;
        double s = Math.sqrt(Math.max(0.0, 1.0 - u * u));
        return new Vec3(s * Math.cos(a), u, s * Math.sin(a));
    }

    // =========================================================================
    // 2. Main Illusioner GPU Multi-Pass Render Pipeline
    // =========================================================================
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        if (LunarShaderCompat.isRenderingShadowPass() || LunarShaderCompat.shouldDeferToAfterLevel()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        renderAll(mc.level, event.getCamera(), pt, event.getPoseStack());
    }

    /** Renders all active world-space Lunar spell VFX, curved silk ribbons & Illusioner GPU particles. */
    public static void renderAll(ClientLevel level, Camera camera, float pt, PoseStack ps) {
        Vec3 cam = camera.getPosition();
        float time = (level.getGameTime() & 0xFFFFL) + pt;
        float timeSec = time * 0.05F;
        Matrix4f worldMat = ps.last().pose();

        if (!EFFECTS.isEmpty()) {
            List<Consumer<BufferBuilder>> alphaCrystalDraws = new ArrayList<>();
            List<Consumer<BufferBuilder>> alphaMoonInnerDraws = new ArrayList<>();
            List<Consumer<BufferBuilder>> alphaMoonOuterDraws = new ArrayList<>();
            List<Consumer<BufferBuilder>> alphaRiftDraws = new ArrayList<>();
            List<Consumer<BufferBuilder>> guardDraws = new ArrayList<>();
            List<Consumer<BufferBuilder>> addRingDraws = new ArrayList<>();
            List<Consumer<BufferBuilder>> addRibbonDraws = new ArrayList<>();
            List<Consumer<BufferBuilder>> addFlareDraws = new ArrayList<>();

            for (ActiveFx fx : EFFECTS) {
                float progress = Mth.clamp((fx.age + pt) / fx.duration, 0.0F, 1.0F);
                float baseA = ((fx.argb >>> 24) & 0xFF) / 255.0F;
                boolean p2 = LunarVoxelFx.isPhase2Color(fx.argb);
                Vec3 relStart = fx.interpStart(pt).subtract(cam);
                Vec3 relEnd = fx.interpEnd(pt).subtract(cam);

                switch (fx.kind) {
                    case GUARD_SHARDS, GUARD_WAVE -> guardDraws.add(buf -> GuardianStateVfx.burst(
                            new GuardianVoxels(buf, worldMat), relStart, fx.kind, fx.radius, progress, fx.argb));
                    case LUNAR_MARK -> queueMark(addRingDraws, addRibbonDraws, addFlareDraws, worldMat, relStart, fx, baseA, progress, time, p2);
                    case LUNAR_WAVE -> queueWave(addRingDraws, addRibbonDraws, worldMat, relStart, fx, baseA, progress, time, p2);
                    case LUNAR_RAY -> queueRay(addRingDraws, addRibbonDraws, addFlareDraws, worldMat, relStart, relEnd, fx.radius, baseA, progress, time, p2);
                    case LUNAR_BITS -> queueBurst(addRingDraws, addFlareDraws, worldMat, relStart, fx.radius, baseA, progress, time, p2);
                    case LUNAR_RIFT_GATE -> queueRiftGate(alphaRiftDraws, addRingDraws, addRibbonDraws, addFlareDraws, ps, cam, fx, baseA, progress, time, p2);
                    case LUNAR_FRACTURE_SLASH -> queueFractureSlash(addRingDraws, addRibbonDraws, addFlareDraws, worldMat, relStart, relEnd, fx.radius, baseA, progress, time);
                    case LUNAR_COMET_BEAM -> queueCometAzur(alphaMoonInnerDraws, alphaMoonOuterDraws, addRingDraws, addRibbonDraws, addFlareDraws, worldMat, relStart, relEnd, fx.radius, baseA, progress, time);
                    case LUNAR_ERUPTION_PILLAR -> queueEruptionPillar(addRingDraws, addRibbonDraws, addFlareDraws, worldMat, relStart, fx.radius, baseA, progress, time);
                    case LUNAR_AFTERIMAGE -> queueSeatedAfterimage(alphaCrystalDraws, addRingDraws, addRibbonDraws, addFlareDraws, ps, cam, fx, baseA, progress, time);
                    case LUNAR_STAR_LIGHTNING -> queueStarLightning(addRingDraws, addRibbonDraws, addFlareDraws, worldMat, relStart, relEnd, fx, baseA, fx.age + pt, time);
                    case LUNAR_TWIN_IMPACT -> queueTwinImpact(addRingDraws, addRibbonDraws, addFlareDraws, worldMat, relStart, fx, baseA, progress, time);
                    case LUNAR_ROTATING_CAGE -> queueRotatingCage(alphaCrystalDraws, addRingDraws, addRibbonDraws, addFlareDraws, worldMat, relStart, fx, baseA, fx.age + pt, progress, time);
                    case LUNAR_CHECKER_GRID -> queueCheckerGrid(addRingDraws, addRibbonDraws, addFlareDraws, worldMat, relStart, fx, baseA, fx.age + pt, time, p2);
                    default -> {}
                }
            }

            RenderSystem.enableBlend();
            RenderSystem.enableDepthTest();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            try {
                // PASS 1A: Solid Depth-Masked Dark-Astral Crystals & Inner Shader Moon Cubes
                RenderSystem.defaultBlendFunc();
                RenderSystem.depthMask(true);
                RenderSystem.disableCull();
                flushShaderList(alphaCrystalDraws, LunarSpellShaders.MODE_CRYSTAL_PRISM, timeSec, 0.92F);
                RenderSystem.enableCull();
                flushShaderList(alphaMoonInnerDraws, LunarSpellShaders.MODE_MOON_CUBE_INNER, timeSec, 0.90F);

                // PASS 1B: Translucent Outer Moon Cube Shells & Deep Starfield Spatial Rifts
                RenderSystem.depthMask(false);
                flushShaderList(guardDraws, LunarSpellShaders.MODE_GUARD_VOXEL, timeSec, 1);
                RenderSystem.disableCull();
                flushShaderList(alphaMoonOuterDraws, LunarSpellShaders.MODE_MOON_CUBE_OUTER, timeSec, 0.92F);
                flushShaderList(alphaRiftDraws, LunarSpellShaders.MODE_PLASMA_RIFT, timeSec, 0.96F);

                // PASS 2: Additive Razor-Thin Vector Rings, Silky Plasma Ribbons/Lasers & 4-Pointed Star-Flares
                RenderSystem.blendFuncSeparate(
                        GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                        GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
                flushShaderList(addRingDraws, LunarSpellShaders.MODE_VECTOR_RING, timeSec, 0.86F);
                flushShaderList(addRibbonDraws, LunarSpellShaders.MODE_SILK_RIBBON, timeSec, 0.84F);
                flushShaderList(addFlareDraws, LunarSpellShaders.MODE_STAR_FLARE, timeSec, 0.90F);
            } finally {
                RenderSystem.defaultBlendFunc();
                RenderSystem.enableCull();
                RenderSystem.depthMask(true);
                RenderSystem.disableBlend();
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }

        // PASS 3: Live Curved Color-Gradient Motion Ribbons & Illusioner Star-Spark GPU Particles!
        LunarRibbonTrails.render(ps, camera, pt, timeSec);
        LunarIllusionerParticles.render(ps, camera, pt, timeSec);
    }

    private static void flushShaderList(List<Consumer<BufferBuilder>> list, float mode, float timeSec, float intensity) {
        if (list.isEmpty()) return;
        LunarSpellShaders.bind(mode, timeSec, intensity);
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Consumer<BufferBuilder> fn : list) {
            fn.accept(buf);
        }
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    // =========================================================================
    // 1. LUNAR_MARK
    // =========================================================================
    private static void queueMark(List<Consumer<BufferBuilder>> addRing,
                                  List<Consumer<BufferBuilder>> addRibbon,
                                  List<Consumer<BufferBuilder>> addFlare,
                                  Matrix4f worldMat, Vec3 center, ActiveFx fx,
                                  float baseA, float progress, float time, boolean p2) {
        float fade = baseA * (progress > 0.85F ? (1.0F - (progress - 0.85F) / 0.15F) : 1.0F);
        if (fade <= 0.02F) return;
        float r = p2 ? VIOLET_R : CYAN_R;
        float g = p2 ? VIOLET_G : CYAN_G;
        boolean gravityPull = fx.end.y > fx.start.y + 0.5;
        float rad = fx.radius;

        addRing.add(buf -> {
            Matrix4f mOuter = new Matrix4f(worldMat).translate((float) center.x, (float) center.y + 0.08F, (float) center.z);
            LunarVoxelMeshes.vectorRingQuad(buf, mOuter, rad, r, g, 1.0F, fade * 0.92F);
            if (gravityPull) {
                for (int k = 0; k < 2; k++) {
                    float cyc = (progress * 2.4F + k * 0.5F) % 1.0F;
                    float curR = Math.max(0.6F, rad * (1.0F - cyc * 0.88F));
                    float cycA = fade * Mth.sin(cyc * Mth.PI) * 0.88F;
                    LunarVoxelMeshes.vectorRingQuad(buf, mOuter, curR,
                            k == 0 ? CYAN_R : MAGENTA_R, k == 0 ? CYAN_G : MAGENTA_G, 1.0F, cycA);
                }
            } else {
                float curR = Math.max(0.4F, rad * (1.0F - 0.82F * progress));
                LunarVoxelMeshes.vectorRingQuad(buf, mOuter, curR,
                        p2 ? MAGENTA_R : 0.72F, p2 ? MAGENTA_G : 0.96F, 1.0F, fade * 0.84F);
            }
        });

        if (gravityPull) {
            addRibbon.add(buf -> {
                int streams = 8;
                int segs = 10;
                Vec3[] pts = new Vec3[segs];
                for (int s = 0; s < streams; s++) {
                    float baseAng = s * (Mth.TWO_PI / streams) + time * 0.06F;
                    for (int i = 0; i < segs; i++) {
                        float f = i / (float) (segs - 1);
                        float curR = Mth.lerp(f, 0.9F, rad * 0.96F);
                        float ang = baseAng + f * 1.15F;
                        float yy = 0.14F + (1.0F - f) * 0.45F;
                        pts[i] = center.add(Math.cos(ang) * curR, yy, Math.sin(ang) * curR);
                    }
                    LunarRibbonTrails.emitGradientRibbonRel(buf, worldMat, pts, 0.16F, 0.03F,
                            MAGENTA_R, MAGENTA_G, 1.0F,
                            VIOLET_R, VIOLET_G, 1.0F,
                            CYAN_R, CYAN_G, 1.0F,
                            fade * 0.72F, 0.0F);
                }
            });
            addFlare.add(buf -> LunarVoxelMeshes.starFlareBillboard(buf, worldMat,
                    (float) center.x, (float) center.y + 0.55F, (float) center.z,
                    1.65F + 0.35F * Mth.sin(time * 0.4F), time * 0.04F,
                    p2 ? MAGENTA_R : CYAN_R, p2 ? MAGENTA_G : CYAN_G, 1.0F, fade * 0.78F));
        } else {
            addFlare.add(buf -> LunarVoxelMeshes.starFlareBillboard(buf, worldMat,
                    (float) center.x, (float) center.y + 0.25F, (float) center.z,
                    Math.min(1.4F, rad * 0.25F), time * 0.03F, r, g, 1.0F, fade * 0.65F));
        }
    }

    // =========================================================================
    // 2. LUNAR_WAVE
    // =========================================================================
    private static void queueWave(List<Consumer<BufferBuilder>> addRing,
                                  List<Consumer<BufferBuilder>> addRibbon,
                                  Matrix4f worldMat, Vec3 center, ActiveFx fx,
                                  float baseA, float progress, float time, boolean p2) {
        float fade = (1.0F - progress * progress) * baseA;
        if (fade <= 0.02F) return;
        float eased = 1.0F - (1.0F - progress) * (1.0F - progress);
        float maxR = fx.radius;
        float startR = (float) Math.max(0.0, fx.end.y - fx.start.y);
        float curR = Math.max(0.9F, Mth.lerp(eased, startR, maxR));
        float r = p2 ? VIOLET_R : CYAN_R;
        float g = p2 ? VIOLET_G : CYAN_G;
        float wallH = (maxR > 18.0F ? 1.15F : 0.90F) * (1.0F - progress * 0.30F);

        addRibbon.add(buf -> LunarVoxelMeshes.tidalWaveWall(buf, worldMat, center.x, center.y + 0.04, center.z,
                curR, wallH, 0.95F, 44, r, g, 1.0F, fade * 0.76F));
        addRing.add(buf -> {
            Matrix4f crestM = new Matrix4f(worldMat).translate((float) center.x, (float) center.y + wallH, (float) center.z);
            LunarVoxelMeshes.vectorRingQuad(buf, crestM, curR, p2 ? MAGENTA_R : CYAN_R, p2 ? MAGENTA_G : CYAN_G, 1.0F, fade * 0.95F);
            Matrix4f baseM = new Matrix4f(worldMat).translate((float) center.x, (float) center.y + 0.08F, (float) center.z);
            LunarVoxelMeshes.vectorRingQuad(buf, baseM, curR * 1.03F, CYAN_R, CYAN_G, 1.0F, fade * 0.72F);
            if (curR > 3.2F) {
                LunarVoxelMeshes.vectorRingQuad(buf, baseM, curR * 0.84F,
                        p2 ? CYAN_R : COBALT_R, p2 ? CYAN_G : COBALT_G, 1.0F, fade * 0.56F);
            }
        });
    }

    // =========================================================================
    // 3. LUNAR_RAY
    // =========================================================================
    private static void queueRay(List<Consumer<BufferBuilder>> addRing,
                                 List<Consumer<BufferBuilder>> addRibbon,
                                 List<Consumer<BufferBuilder>> addFlare,
                                 Matrix4f worldMat, Vec3 start, Vec3 end, float radius,
                                 float baseA, float progress, float time, boolean p2) {
        Vec3 d = end.subtract(start);
        float len = (float) d.length();
        if (len < 0.1F) return;
        Matrix4f axis = LunarVoxelFx.axisMatrix(worldMat, start, d, len);
        boolean warn = radius <= 0.22F;
        float fade = (warn ? (0.45F + 0.55F * Mth.sin(progress * Mth.PI)) : (1.0F - progress * progress)) * baseA;
        if (fade <= 0.02F) return;

        float r = p2 ? MAGENTA_R : CYAN_R;
        float g = p2 ? MAGENTA_G : CYAN_G;
        float vRep = Math.max(2.0F, len * 0.28F);

        if (warn) {
            addRibbon.add(buf -> LunarVoxelMeshes.laserBeamPlanes(buf, axis, 0, len, 0.09F, 0.07F, 2,
                    time * 0.2F, 0, vRep, r, g, 1.0F, fade * 0.78F));
            addRing.add(buf -> {
                Matrix4f m0 = new Matrix4f(axis).translate(0, 0, 0.25F).rotateX(Mth.HALF_PI);
                LunarVoxelMeshes.vectorRingQuad(buf, m0, 0.65F, r, g, 1.0F, fade * 0.90F);
            });
            addFlare.add(buf -> LunarVoxelMeshes.starFlareBillboard(buf, worldMat,
                    (float) start.x, (float) start.y, (float) start.z, 0.72F, time * 0.08F, r, g, 1.0F, fade * 0.82F));
            return;
        }

        float beamR = Math.max(0.28F, radius * 0.92F);
        addRibbon.add(buf -> {
            LunarVoxelMeshes.laserBeamPlanes(buf, axis, 0, len, beamR * 0.52F, beamR * 0.44F, 3,
                    time * 0.18F, 0, vRep * 1.4F, r, g, 1.0F, fade * 0.96F);
            LunarVoxelMeshes.laserBeamPlanes(buf, axis, 0, len, beamR * 1.15F, beamR * 1.02F, 3,
                    -time * 0.14F + 0.52F, 0, vRep, p2 ? VIOLET_R : COBALT_R, p2 ? VIOLET_G : COBALT_G, 1.0F, fade * 0.48F);
            LunarVoxelMeshes.helicalRibbon(buf, axis, 0.3F, len, beamR * 1.12F, beamR * 0.96F,
                    Math.max(0.08F, radius * 0.18F), Math.max(2.5F, len * 0.16F), -time * 0.55F, 28,
                    p2 ? CYAN_R : VIOLET_R, p2 ? CYAN_G : VIOLET_G, 1.0F, fade * 0.78F);
        });
        addRing.add(buf -> {
            Matrix4f m0 = new Matrix4f(axis).translate(0, 0, 0.30F).rotateX(Mth.HALF_PI);
            LunarVoxelMeshes.vectorRingQuad(buf, m0, beamR * 1.65F, r, g, 1.0F, fade * 0.92F);
            Matrix4f m1 = new Matrix4f(axis).translate(0, 0, 0.95F).rotateX(Mth.HALF_PI);
            LunarVoxelMeshes.vectorRingQuad(buf, m1, beamR * 1.18F, CYAN_R, CYAN_G, 1.0F, fade * 0.78F);
        });
        addFlare.add(buf -> {
            LunarVoxelMeshes.starFlareBillboard(buf, worldMat, (float) start.x, (float) start.y, (float) start.z,
                    beamR * 2.1F, time * 0.08F, r, g, 1.0F, fade * 0.94F);
            LunarVoxelMeshes.starFlareBillboard(buf, worldMat, (float) end.x, (float) end.y, (float) end.z,
                    beamR * 1.75F, -time * 0.09F, CYAN_R, CYAN_G, 1.0F, fade * 0.85F);
        });
    }

    // =========================================================================
    // 4. LUNAR_BITS: Restored Pure Illusioner 4-Pointed Diamond Star-Flare + Dual Vector Rings!
    // =========================================================================
    private static void queueBurst(List<Consumer<BufferBuilder>> addRing,
                                   List<Consumer<BufferBuilder>> addFlare,
                                   Matrix4f worldMat, Vec3 center, float radius,
                                   float baseA, float progress, float time, boolean p2) {
        float fade = (1.0F - progress * progress) * baseA;
        if (fade <= 0.02F) return;
        float r = p2 ? MAGENTA_R : CYAN_R;
        float g = p2 ? MAGENTA_G : CYAN_G;
        float ease = 1.0F - (1.0F - progress) * (1.0F - progress);

        addRing.add(buf -> {
            Matrix4f r1 = new Matrix4f(worldMat).translate((float) center.x, (float) center.y, (float) center.z)
                    .rotateX(0.42F).rotateZ(0.28F);
            LunarVoxelMeshes.vectorRingQuad(buf, r1, radius * (0.35F + 1.15F * ease), r, g, 1.0F, fade * 0.95F);
            Matrix4f r2 = new Matrix4f(worldMat).translate((float) center.x, (float) center.y, (float) center.z)
                    .rotateX(-0.55F).rotateZ(-0.36F);
            LunarVoxelMeshes.vectorRingQuad(buf, r2, radius * (0.25F + 0.85F * ease),
                    p2 ? CYAN_R : VIOLET_R, p2 ? CYAN_G : VIOLET_G, 1.0F, fade * 0.84F);
        });
        addFlare.add(buf -> LunarVoxelMeshes.starFlareBillboard(buf, worldMat,
                (float) center.x, (float) center.y, (float) center.z,
                radius * (1.15F - 0.35F * progress), time * 0.06F, r, g, 1.0F, fade * 0.98F));
    }

    // =========================================================================
    // 5. LUNAR_RIFT_GATE
    // =========================================================================
    private static Matrix4f riftGateMatrix(PoseStack ps, Vec3 cam, ActiveFx fx) {
        Vec3 rel = fx.start.subtract(cam);
        Vec3 aim = fx.end.subtract(fx.start);
        float yaw = aim.lengthSqr() > 1e-4 ? (float) Math.atan2(aim.x, aim.z) : 0.0F;
        ps.pushPose();
        ps.translate(rel.x, rel.y, rel.z);
        ps.mulPose(Axis.YP.rotation(yaw));
        Matrix4f m = new Matrix4f(ps.last().pose());
        ps.popPose();
        return m;
    }

    private static float riftOpenEnvelope(float progress) {
        if (progress < 0.18F) return Mth.sin((progress / 0.18F) * Mth.HALF_PI);
        if (progress > 0.82F) return Mth.sin(((1.0F - progress) / 0.18F) * Mth.HALF_PI);
        return 1.0F;
    }

    private static void queueRiftGate(List<Consumer<BufferBuilder>> alphaRift,
                                      List<Consumer<BufferBuilder>> addRing,
                                      List<Consumer<BufferBuilder>> addRibbon,
                                      List<Consumer<BufferBuilder>> addFlare,
                                      PoseStack ps, Vec3 cam, ActiveFx fx,
                                      float baseA, float progress, float time, boolean p2) {
        float env = riftOpenEnvelope(progress);
        if (env <= 0.03F) return;
        Matrix4f gateM = riftGateMatrix(ps, cam, fx);
        float scale = Math.max(0.85F, fx.radius) * env;
        float a = baseA * env;
        float r = p2 ? VIOLET_R : CYAN_R;
        float g = p2 ? VIOLET_G : CYAN_G;

        alphaRift.add(buf -> LunarVoxelMeshes.plasmaRiftQuad(buf, gateM, 1.35F * scale, 2.35F * scale, r, g, 1.0F, a));
        addRing.add(buf -> {
            Matrix4f rm = new Matrix4f(gateM).rotateX(Mth.HALF_PI).rotateZ(0.28F * Mth.sin(time * 0.06F));
            LunarVoxelMeshes.vectorRingQuad(buf, rm, 1.85F * scale, r, g, 1.0F, a * 0.88F);
            Matrix4f rm2 = new Matrix4f(gateM).translate(0, 0, 0.25F * scale).rotateX(Mth.HALF_PI);
            LunarVoxelMeshes.vectorRingQuad(buf, rm2, 1.25F * scale,
                    p2 ? CYAN_R : MAGENTA_R, p2 ? CYAN_G : MAGENTA_G, 1.0F, a * 0.72F);
        });

        Vec3 rel = fx.start.subtract(cam);
        addFlare.add(buf -> {
            LunarVoxelMeshes.starFlareBillboard(buf, ps.last().pose(),
                    (float) rel.x, (float) rel.y + 2.15F * scale, (float) rel.z, 0.82F * scale, time * 0.05F,
                    CYAN_R, CYAN_G, 1.0F, a * 0.90F);
            LunarVoxelMeshes.starFlareBillboard(buf, ps.last().pose(),
                    (float) rel.x, (float) rel.y - 2.15F * scale, (float) rel.z, 0.82F * scale, -time * 0.05F,
                    CYAN_R, CYAN_G, 1.0F, a * 0.90F);
        });

        Vec3 aim = fx.end.subtract(fx.start);
        if (aim.lengthSqr() > 4.0 && progress < 0.60F) {
            Matrix4f worldM = new Matrix4f(ps.last().pose());
            queueRay(addRing, addRibbon, addFlare, worldM, rel, fx.end.subtract(cam), 0.14F, a * 0.80F, progress, time, p2);
        }
    }

    // =========================================================================
    // 6. LUNAR_FRACTURE_SLASH
    // =========================================================================
    private static void queueFractureSlash(List<Consumer<BufferBuilder>> addRing,
                                           List<Consumer<BufferBuilder>> addRibbon,
                                           List<Consumer<BufferBuilder>> addFlare,
                                           Matrix4f worldMat, Vec3 start, Vec3 end,
                                           float width, float baseA, float progress, float time) {
        Vec3 d = end.subtract(start);
        float len = (float) d.length();
        if (len < 0.1F) return;
        Matrix4f axis = LunarVoxelFx.axisMatrix(worldMat, start, d, len);
        float rupturePoint = 0.62F;

        if (progress < rupturePoint) {
            float build = Mth.clamp(progress / 0.18F, 0.0F, 1.0F);
            Vec3 curEnd = start.lerp(end, build);
            int seed = (int) (start.x * 13 + end.z * 29) + ((int) (time * 0.6F)) * 11;
            addRibbon.add(buf -> {
                LunarVoxelMeshes.laserBeamPlanes(buf, axis, 0, len * build, 0.11F, 0.09F, 2,
                        time * 0.15F, 0, len * 0.35F, MAGENTA_R, MAGENTA_G, 1.0F, baseA * 0.86F);
                LunarVoxelMeshes.plasmaLightningArc(buf, worldMat, start, curEnd, 0.14F, 10, 0.38F, seed, false,
                        MAGENTA_R, MAGENTA_G, 1.0F, CYAN_R, CYAN_G, 1.0F, baseA * 0.82F);
            });
            Vec3 mid = start.lerp(end, 0.5);
            addRing.add(buf -> {
                Matrix4f rm = new Matrix4f(worldMat).translate((float) mid.x, (float) mid.y, (float) mid.z)
                        .rotateX(0.45F).rotateZ(-0.32F);
                LunarVoxelMeshes.vectorRingQuad(buf, rm, width * (1.25F - 0.55F * (progress / rupturePoint)),
                        VIOLET_R, VIOLET_G, 1.0F, baseA * 0.88F);
            });
            addFlare.add(buf -> {
                LunarVoxelMeshes.starFlareBillboard(buf, worldMat, (float) start.x, (float) start.y, (float) start.z,
                        0.85F, time * 0.08F, CYAN_R, CYAN_G, 1.0F, baseA * 0.88F);
                LunarVoxelMeshes.starFlareBillboard(buf, worldMat, (float) curEnd.x, (float) curEnd.y, (float) curEnd.z,
                        0.85F, -time * 0.08F, MAGENTA_R, MAGENTA_G, 1.0F, baseA * 0.88F);
            });
        } else {
            float rt = (progress - rupturePoint) / (1.0F - rupturePoint);
            float fade = (1.0F - rt * rt) * baseA;
            float rad = Math.max(0.22F, width * 0.36F) * (1.0F - rt * 0.35F);
            float surgeH = width * (1.35F + 2.2F * Mth.sin(rt * Mth.HALF_PI));
            addRibbon.add(buf -> {
                LunarVoxelMeshes.laserBeamPlanes(buf, axis, -0.4F, len + 0.4F, rad, rad * 0.85F, 3,
                        time * 0.28F, 0, len * 0.45F, MAGENTA_R, MAGENTA_G, 1.0F, fade * 0.96F);
                LunarVoxelMeshes.helicalRibbon(buf, axis, 0, len, rad * 1.25F, rad * 1.05F,
                        rad * 0.35F, 3.0F, time * 0.65F, 26, CYAN_R, CYAN_G, 1.0F, fade * 0.88F);
                LunarVoxelFx.quad(buf, false, axis,
                        0, -surgeH * 0.20F, 0,   0.05F, 0,
                        0, -surgeH * 0.20F, len, 0.05F, len * 0.3F,
                        0,  surgeH,         len, 0.95F, len * 0.3F,
                        0,  surgeH,         0,   0.95F, 0,
                        VIOLET_R, VIOLET_G, 1.0F, fade * 0.85F, 1, 0, 0);
            });
            addFlare.add(buf -> {
                LunarVoxelMeshes.starFlareBillboard(buf, worldMat, (float) start.x, (float) start.y, (float) start.z,
                        width * 2.1F, time * 0.12F, MAGENTA_R, MAGENTA_G, 1.0F, fade);
                LunarVoxelMeshes.starFlareBillboard(buf, worldMat, (float) end.x, (float) end.y, (float) end.z,
                        width * 2.1F, -time * 0.12F, CYAN_R, CYAN_G, 1.0F, fade);
            });
        }
    }

    // =========================================================================
    // 7. LUNAR_COMET_BEAM
    // =========================================================================
    private static void queueCometAzur(List<Consumer<BufferBuilder>> alphaMoonInner,
                                       List<Consumer<BufferBuilder>> alphaMoonOuter,
                                       List<Consumer<BufferBuilder>> addRing,
                                       List<Consumer<BufferBuilder>> addRibbon,
                                       List<Consumer<BufferBuilder>> addFlare,
                                       Matrix4f worldMat, Vec3 start, Vec3 end,
                                       float radius, float baseA, float progress, float time) {
        Vec3 d = end.subtract(start);
        float len = (float) d.length();
        if (len < 0.1F) return;
        Matrix4f axis = LunarVoxelFx.axisMatrix(worldMat, start, d, len);
        float fade = baseA * (progress > 0.75F ? (1.0F - (progress - 0.75F) / 0.25F) : 1.0F);
        if (fade <= 0.02F) return;

        boolean charging = radius <= 0.40F;
        if (charging) {
            float chargeR = 1.0F + progress * 2.4F;
            alphaMoonInner.add(buf -> {
                Matrix4f cm = new Matrix4f(axis).translate(0, 0, 0.45F).rotateY(time * 0.14F).rotateX(time * 0.10F);
                LunarVoxelMeshes.voxelMoonCube(buf, cm, chargeR * 0.26F, 0.26F, 0.14F, 0.84F, fade * 0.96F);
            });
            alphaMoonOuter.add(buf -> {
                Matrix4f cm = new Matrix4f(axis).translate(0, 0, 0.45F).rotateY(-time * 0.10F).rotateZ(time * 0.09F);
                LunarVoxelMeshes.voxelMoonCube(buf, cm, chargeR * 0.38F, CYAN_R, CYAN_G, 1.0F, fade * 0.90F);
            });
            addRing.add(buf -> {
                Matrix4f r1 = new Matrix4f(axis).translate(0, 0, 0.40F).rotateX(Mth.HALF_PI);
                LunarVoxelMeshes.vectorRingQuad(buf, r1, chargeR * 1.15F, CYAN_R, CYAN_G, 1.0F, fade * 0.95F);
                Matrix4f r2 = new Matrix4f(axis).translate(0, 0, 1.05F).rotateX(Mth.HALF_PI).rotateY(0.35F * Mth.sin(time * 0.15F));
                LunarVoxelMeshes.vectorRingQuad(buf, r2, chargeR * 0.72F, MAGENTA_R, MAGENTA_G, 1.0F, fade * 0.90F);
                Matrix4f r3 = new Matrix4f(axis).translate(0, 0, 0.40F).rotateX(0.65F).rotateZ(time * 0.12F);
                LunarVoxelMeshes.vectorRingQuad(buf, r3, chargeR * 0.96F, VIOLET_R, VIOLET_G, 1.0F, fade * 0.80F);
            });
            addRibbon.add(buf -> LunarVoxelMeshes.laserBeamPlanes(buf, axis, 0, len, 0.12F, 0.08F, 2,
                    time * 0.20F, 0, len * 0.30F, CYAN_R, CYAN_G, 1.0F, fade * 0.86F));
            addFlare.add(buf -> LunarVoxelMeshes.starFlareBillboard(buf, worldMat,
                    (float) start.x, (float) start.y, (float) start.z, chargeR * 1.35F, time * 0.10F,
                    MAGENTA_R, MAGENTA_G, 1.0F, fade * 0.94F));
            return;
        }

        float pulse = 1.0F + 0.07F * Mth.sin(time * 0.85F);
        float outerR = radius * 1.55F * pulse;
        float midR = radius * 0.98F * pulse;
        float coreR = radius * 0.54F;
        float vRep = Math.max(4.0F, len * 0.30F);

        alphaMoonInner.add(buf -> {
            Matrix4f cm = new Matrix4f(axis).translate(0, 0, 0.50F).rotateY(time * 0.18F).rotateX(time * 0.12F);
            LunarVoxelMeshes.voxelMoonCube(buf, cm, outerR * 0.36F, 0.22F, 0.14F, 0.78F, fade * 0.95F);
        });
        alphaMoonOuter.add(buf -> {
            Matrix4f cm = new Matrix4f(axis).translate(0, 0, 0.50F).rotateY(-time * 0.13F).rotateZ(time * 0.11F);
            LunarVoxelMeshes.voxelMoonCube(buf, cm, outerR * 0.52F, CYAN_R, CYAN_G, 1.0F, fade * 0.88F);
        });
        addRibbon.add(buf -> {
            LunarVoxelMeshes.laserBeamPlanes(buf, axis, 0, len, coreR, coreR * 0.92F, 3,
                    time * 0.22F, 0, vRep * 1.6F, 0.88F, 0.96F, 1.0F, fade * 0.96F);
            LunarVoxelMeshes.laserBeamPlanes(buf, axis, 0, len, midR, midR * 1.06F, 3,
                    -time * 0.16F + 0.52F, 0, vRep, CYAN_R, CYAN_G, 1.0F, fade * 0.68F);
            LunarVoxelMeshes.laserBeamPlanes(buf, axis, 0, len, outerR, outerR * 1.15F, 3,
                    time * 0.12F + 1.04F, 0, vRep * 0.75F, VIOLET_R, VIOLET_G, 1.0F, fade * 0.44F);
            LunarVoxelMeshes.helicalRibbon(buf, axis, 0.5F, len, outerR * 1.05F, outerR * 1.24F,
                    radius * 0.24F, 5.5F, -time * 0.58F, 48, CYAN_R, CYAN_G, 1.0F, fade * 0.88F);
            LunarVoxelMeshes.helicalRibbon(buf, axis, 0.5F, len, outerR * 1.18F, outerR * 1.38F,
                    radius * 0.22F, -4.5F, time * 0.48F + Mth.PI, 44, MAGENTA_R, MAGENTA_G, 1.0F, fade * 0.86F);
        });
        addRing.add(buf -> {
            Matrix4f m0 = new Matrix4f(axis).translate(0, 0, 0.42F).rotateX(Mth.HALF_PI);
            LunarVoxelMeshes.vectorRingQuad(buf, m0, outerR * 1.95F, MAGENTA_R, MAGENTA_G, 1.0F, fade * 0.95F);
            Matrix4f m1 = new Matrix4f(axis).translate(0, 0, 1.55F).rotateX(Mth.HALF_PI);
            LunarVoxelMeshes.vectorRingQuad(buf, m1, outerR * 1.48F, CYAN_R, CYAN_G, 1.0F, fade * 0.92F);
            for (int k = 0; k < 6; k++) {
                float z = 1.4F + ((time * 1.65F + k * 7.5F) % Math.min(len, 45.0F));
                float colR = outerR * (1.52F - (z / Math.max(12.0F, len)) * 0.32F);
                Matrix4f rm = new Matrix4f(axis).translate(0, 0, z).rotateX(Mth.HALF_PI);
                LunarVoxelMeshes.vectorRingQuad(buf, rm, colR,
                        k % 2 == 0 ? CYAN_R : MAGENTA_R, k % 2 == 0 ? CYAN_G : MAGENTA_G, 1.0F, fade * 0.86F);
            }
        });
        addFlare.add(buf -> LunarVoxelMeshes.starFlareBillboard(buf, worldMat,
                (float) start.x, (float) start.y, (float) start.z, outerR * 2.25F, time * 0.09F,
                CYAN_R, CYAN_G, 1.0F, fade * 0.95F));
    }

    // =========================================================================
    // 8. LUNAR_ERUPTION_PILLAR
    // =========================================================================
    private static void queueEruptionPillar(List<Consumer<BufferBuilder>> addRing,
                                            List<Consumer<BufferBuilder>> addRibbon,
                                            List<Consumer<BufferBuilder>> addFlare,
                                            Matrix4f worldMat, Vec3 base, float radius,
                                            float baseA, float progress, float time) {
        float rise = Mth.clamp(progress / 0.16F, 0.0F, 1.0F);
        float fade = (progress > 0.25F ? (1.0F - (progress - 0.25F) / 0.75F) : 1.0F) * baseA;
        if (fade <= 0.02F) return;

        float h = (17.0F + radius * 1.4F) * (0.35F + 0.65F * rise);
        float w = radius * (0.56F + 0.34F * (1.0F - progress * 0.40F));
        Matrix4f upAxis = new Matrix4f(worldMat).translate((float) base.x, (float) base.y, (float) base.z).rotateX(-Mth.HALF_PI);
        float vRep = Math.max(2.5F, h * 0.26F);

        addRibbon.add(buf -> {
            LunarVoxelMeshes.laserBeamPlanes(buf, upAxis, 0, h * 0.96F, w * 0.55F, w * 0.26F, 3,
                    time * 0.20F, 0, vRep * 1.4F, MAGENTA_R, MAGENTA_G, 1.0F, fade * 0.96F);
            LunarVoxelMeshes.laserBeamPlanes(buf, upAxis, 0, h, w * 1.10F, w * 0.64F, 3,
                    -time * 0.14F + 0.52F, 0, vRep, VIOLET_R, VIOLET_G, 1.0F, fade * 0.58F);
            LunarVoxelMeshes.helicalRibbon(buf, upAxis, 0.2F, h * 0.95F, w * 1.18F, w * 0.72F,
                    w * 0.22F, 3.2F, -time * 0.45F, 32, CYAN_R, CYAN_G, 1.0F, fade * 0.88F);
            LunarVoxelMeshes.helicalRibbon(buf, upAxis, 0.2F, h * 0.92F, w * 1.02F, w * 0.58F,
                    w * 0.18F, -2.6F, time * 0.38F + Mth.PI, 28, MAGENTA_R, MAGENTA_G, 1.0F, fade * 0.82F);
        });
        addRing.add(buf -> {
            Matrix4f bm = new Matrix4f(worldMat).translate((float) base.x, (float) base.y + 0.10F, (float) base.z);
            LunarVoxelMeshes.vectorRingQuad(buf, bm, radius * (1.05F + 0.45F * progress), MAGENTA_R, MAGENTA_G, 1.0F, fade * 0.92F);
            LunarVoxelMeshes.vectorRingQuad(buf, bm, radius * (0.72F + 0.28F * progress), CYAN_R, CYAN_G, 1.0F, fade * 0.82F);
            for (int k = 0; k < 4; k++) {
                float yOff = ((progress * 1.8F + k / 4.0F) % 1.0F) * h;
                float rK = w * (1.45F - (yOff / h) * 0.48F);
                Matrix4f rm = new Matrix4f(worldMat).translate((float) base.x, (float) base.y + yOff, (float) base.z);
                LunarVoxelMeshes.vectorRingQuad(buf, rm, rK,
                        k % 2 == 0 ? CYAN_R : MAGENTA_R, k % 2 == 0 ? CYAN_G : MAGENTA_G, 1.0F, fade * 0.88F);
            }
        });
        addFlare.add(buf -> LunarVoxelMeshes.starFlareBillboard(buf, worldMat,
                (float) base.x, (float) base.y + 0.85F, (float) base.z, radius * 1.45F, time * 0.08F,
                MAGENTA_R, MAGENTA_G, 1.0F, fade * 0.94F));
    }

    // =========================================================================
    // 9. LUNAR_AFTERIMAGE
    // =========================================================================
    private static void queueSeatedAfterimage(List<Consumer<BufferBuilder>> alphaCrystal,
                                              List<Consumer<BufferBuilder>> addRing,
                                              List<Consumer<BufferBuilder>> addRibbon,
                                              List<Consumer<BufferBuilder>> addFlare,
                                              PoseStack ps, Vec3 cam, ActiveFx fx,
                                              float baseA, float progress, float time) {
        float fade = (1.0F - progress) * (1.0F - progress) * baseA;
        if (fade <= 0.02F) return;

        Vec3 rel = fx.start.subtract(cam);
        ps.pushPose();
        ps.translate(rel.x, rel.y, rel.z);
        ps.mulPose(Axis.YP.rotationDegrees(-fx.radius));
        Matrix4f m = new Matrix4f(ps.last().pose());
        ps.popPose();

        alphaCrystal.add(buf -> {
            Matrix4f bodyM = new Matrix4f(m).translate(0, 1.80F, 0).rotateY(time * 0.08F);
            LunarVoxelMeshes.octaCrystal(buf, bodyM, 0.46F, 1.15F, 0.46F, 0.34F, 0.22F, 0.92F, fade * 0.65F);
        });
        addRibbon.add(buf -> {
            Matrix4f cm = new Matrix4f(m).translate(0, 2.05F, 0.15F).rotateX(Mth.HALF_PI).rotateZ(Mth.HALF_PI);
            LunarVoxelMeshes.voxelCrescentBlade(buf, cm, 1.95F + progress * 0.35F, 0.56F, 0.14F,
                    Mth.PI * 1.18F, 16, CYAN_R, CYAN_G, 1.0F, fade * 0.90F);
        });
        addRing.add(buf -> {
            Matrix4f rm = new Matrix4f(m).translate(0, 0.12F, 0);
            LunarVoxelMeshes.vectorRingQuad(buf, rm, 2.1F + progress * 1.2F, VIOLET_R, VIOLET_G, 1.0F, fade * 0.90F);
            Matrix4f rm2 = new Matrix4f(m).translate(0, 1.80F, 0).rotateX(0.52F).rotateZ(0.32F);
            LunarVoxelMeshes.vectorRingQuad(buf, rm2, 1.5F + progress * 0.9F, CYAN_R, CYAN_G, 1.0F, fade * 0.80F);
        });
        addFlare.add(buf -> LunarVoxelMeshes.starFlareBillboard(buf, ps.last().pose(),
                (float) rel.x, (float) rel.y + 1.80F, (float) rel.z, 1.45F * (1.0F - progress * 0.4F), time * 0.08F,
                MAGENTA_R, MAGENTA_G, 1.0F, fade * 0.88F));
    }

    // =========================================================================
    // 10. LUNAR_STAR_LIGHTNING: Restored Pure Illusioner Plasma Lightning + 4-Pointed Starburst!
    // =========================================================================
    private static void queueStarLightning(List<Consumer<BufferBuilder>> addRing,
                                           List<Consumer<BufferBuilder>> addRibbon,
                                           List<Consumer<BufferBuilder>> addFlare,
                                           Matrix4f worldMat, Vec3 base, Vec3 prevBase, ActiveFx fx,
                                           float baseA, float agePt, float time) {
        float strikeTick = 14.0F;
        float r = fx.radius;

        if (agePt < strikeTick) {
            float wp = Mth.clamp(agePt / strikeTick, 0.0F, 1.0F);
            addRing.add(buf -> {
                Matrix4f bm = new Matrix4f(worldMat).translate((float) base.x, (float) base.y + 0.09F, (float) base.z);
                LunarVoxelMeshes.vectorRingQuad(buf, bm, r, VIOLET_R, VIOLET_G, 1.0F, baseA * (0.55F + 0.45F * wp));
                LunarVoxelMeshes.vectorRingQuad(buf, bm, Math.max(0.25F, r * (1.0F - 0.80F * wp)),
                        CYAN_R, CYAN_G, 1.0F, baseA * 0.88F);
            });
            int seed = (int) (fx.start.x * 19 + fx.start.z * 37) + ((int) (time * 0.65F)) * 13;
            addRibbon.add(buf -> LunarVoxelMeshes.plasmaLightningArc(buf, worldMat,
                    base.add(0, 26.0, 0), base, 0.08F + 0.06F * wp, 12, 0.55F, seed, false,
                    CYAN_R, CYAN_G, 1.0F, VIOLET_R, VIOLET_G, 1.0F, baseA * (0.28F + 0.55F * wp)));
            addFlare.add(buf -> LunarVoxelMeshes.starFlareBillboard(buf, worldMat,
                    (float) base.x, (float) base.y + 0.25F, (float) base.z,
                    0.55F + 0.70F * wp, time * 0.12F, MAGENTA_R, MAGENTA_G, 1.0F, baseA * (0.45F + 0.55F * wp)));
        } else {
            float et = Mth.clamp((agePt - strikeTick) / Math.max(2.0F, fx.duration - strikeTick), 0.0F, 1.0F);
            float fade = (1.0F - et * et) * baseA;
            if (fade <= 0.02F) return;

            int animSeed = (int) (fx.start.x * 23 + fx.start.z * 41) + ((int) (time * 0.85F)) * 17;
            float mainW = 0.46F * (1.0F - et * 0.45F);

            addRibbon.add(buf -> {
                LunarVoxelMeshes.plasmaLightningArc(buf, worldMat,
                        base.add(0, 28.0, 0), base, mainW, 16, 1.25F, animSeed, true,
                        MAGENTA_R, MAGENTA_G, 1.0F, CYAN_R, CYAN_G, 1.0F, fade * 0.98F);
                LunarVoxelMeshes.plasmaLightningArc(buf, worldMat,
                        base.add(0, 28.0, 0), base, mainW * 0.52F, 14, 1.45F, animSeed + 101, false,
                        CYAN_R, CYAN_G, 1.0F, VIOLET_R, VIOLET_G, 1.0F, fade * 0.86F);

                if (fx.end.distanceToSqr(fx.start) > 1.0) {
                    Vec3 a = prevBase.add(0, 1.35, 0);
                    Vec3 b = base.add(0, 1.35, 0);
                    LunarVoxelMeshes.plasmaLightningArc(buf, worldMat, a, b, mainW * 0.56F, 12, 0.80F, animSeed + 7, false,
                            CYAN_R, CYAN_G, 1.0F, MAGENTA_R, MAGENTA_G, 1.0F, fade * 0.92F);
                }
            });
            addRing.add(buf -> {
                Matrix4f bm = new Matrix4f(worldMat).translate((float) base.x, (float) base.y + 0.12F, (float) base.z);
                LunarVoxelMeshes.vectorRingQuad(buf, bm, r * (0.90F + 0.72F * et), MAGENTA_R, MAGENTA_G, 1.0F, fade * 0.95F);
                LunarVoxelMeshes.vectorRingQuad(buf, bm, r * (0.55F + 0.50F * et), CYAN_R, CYAN_G, 1.0F, fade * 0.85F);
            });
            addFlare.add(buf -> LunarVoxelMeshes.starFlareBillboard(buf, worldMat,
                    (float) base.x, (float) base.y + 0.75F, (float) base.z,
                    r * (1.25F - 0.35F * et), time * 0.14F, MAGENTA_R, MAGENTA_G, 1.0F, fade * 0.98F));
        }
    }

    // =========================================================================
    // 11. LUNAR_TWIN_IMPACT
    // =========================================================================
    private static void queueTwinImpact(List<Consumer<BufferBuilder>> addRing,
                                        List<Consumer<BufferBuilder>> addRibbon,
                                        List<Consumer<BufferBuilder>> addFlare,
                                        Matrix4f worldMat, Vec3 center, ActiveFx fx,
                                        float baseA, float progress, float time) {
        int style = Math.round((float) fx.end.y);
        float cr = style == 0 ? CYAN_R : (style == 1 ? VIOLET_R : MAGENTA_R);
        float cg = style == 0 ? CYAN_G : (style == 1 ? VIOLET_G : MAGENTA_G);

        float fade = (progress > 0.82F ? (1.0F - (progress - 0.82F) / 0.18F) : 1.0F) * baseA;
        if (fade <= 0.02F) return;

        float curR = Math.max(1.2F, fx.radius * progress);
        float wallH = (style == 2 ? 1.22F : 1.02F) * (1.0F - progress * 0.14F);

        if (progress < 0.45F) {
            float cFade = (1.0F - progress / 0.45F) * baseA;
            addFlare.add(buf -> LunarVoxelMeshes.starFlareBillboard(buf, worldMat,
                    (float) center.x, (float) center.y + 1.4F, (float) center.z,
                    5.2F + progress * 3.0F, time * 0.05F, cr, cg, 1.0F, cFade * 0.95F));
        }

        addRibbon.add(buf -> LunarVoxelMeshes.tidalWaveWall(buf, worldMat, center.x, center.y + 0.04, center.z,
                curR, wallH, 1.05F, 48, cr, cg, 1.0F, fade * 0.78F));

        addRing.add(buf -> {
            Matrix4f crestM = new Matrix4f(worldMat).translate((float) center.x, (float) center.y + wallH, (float) center.z);
            LunarVoxelMeshes.vectorRingQuad(buf, crestM, curR, cr, cg, 1.0F, fade * 0.96F);
            Matrix4f baseM = new Matrix4f(worldMat).translate((float) center.x, (float) center.y + 0.09F, (float) center.z);
            LunarVoxelMeshes.vectorRingQuad(buf, baseM, curR * 1.03F,
                    style == 0 ? COBALT_R : CYAN_R, style == 0 ? COBALT_G : CYAN_G, 1.0F, fade * 0.84F);
            if (style == 2 && curR > 2.5F) {
                LunarVoxelMeshes.vectorRingQuad(buf, baseM, curR * 0.92F, CYAN_R, CYAN_G, 1.0F, fade * 0.82F);
            }
        });
    }

    // =========================================================================
    // 12. LUNAR_ROTATING_CAGE
    // =========================================================================
    private static void queueRotatingCage(List<Consumer<BufferBuilder>> alphaCrystal,
                                          List<Consumer<BufferBuilder>> addRing,
                                          List<Consumer<BufferBuilder>> addRibbon,
                                          List<Consumer<BufferBuilder>> addFlare,
                                          Matrix4f worldMat, Vec3 hub, ActiveFx fx,
                                          float baseA, float agePt, float progress, float time) {
        float env = progress < 0.08F ? (progress / 0.08F)
                : (progress > 0.88F ? (1.0F - (progress - 0.88F) / 0.12F) : 1.0F);
        float fade = baseA * env;
        if (fade <= 0.02F) return;

        double baseAngle = fx.end.x;
        double angVel = fx.end.y;
        int spokes = Math.max(1, Math.round((float) fx.end.z));
        float len = fx.radius;
        double curAngle = baseAngle + agePt * angVel;

        alphaCrystal.add(buf -> {
            Matrix4f hm = new Matrix4f(worldMat).translate((float) hub.x, (float) hub.y, (float) hub.z).rotateY((float) -curAngle);
            LunarVoxelMeshes.octaCrystal(buf, hm, 0.72F, 1.85F, 0.72F, 0.24F, 0.18F, 0.92F, fade * 0.94F);
        });
        addRing.add(buf -> {
            Matrix4f r1 = new Matrix4f(worldMat).translate((float) hub.x, (float) hub.y, (float) hub.z)
                    .rotateX(0.45F).rotateY((float) -curAngle * 1.4F);
            LunarVoxelMeshes.vectorRingQuad(buf, r1, 2.15F, MAGENTA_R, MAGENTA_G, 1.0F, fade * 0.92F);
            Matrix4f r2 = new Matrix4f(worldMat).translate((float) hub.x, (float) hub.y - 1.02F, (float) hub.z);
            LunarVoxelMeshes.vectorRingQuad(buf, r2, 3.85F, CYAN_R, CYAN_G, 1.0F, fade * 0.84F);
            LunarVoxelMeshes.vectorRingQuad(buf, r2, 2.20F, VIOLET_R, VIOLET_G, 1.0F, fade * 0.74F);
        });
        addFlare.add(buf -> LunarVoxelMeshes.starFlareBillboard(buf, worldMat,
                (float) hub.x, (float) hub.y, (float) hub.z, 2.4F, (float) curAngle, MAGENTA_R, MAGENTA_G, 1.0F, fade * 0.95F));

        float vRep = Math.max(4.0F, len * 0.26F);
        addRibbon.add(buf -> {
            for (int k = 0; k < spokes; k++) {
                double a = curAngle + k * (Mth.TWO_PI / spokes);
                Vec3 dir = new Vec3(Math.cos(a) * len, 0.0, Math.sin(a) * len);
                Matrix4f axis = LunarVoxelFx.axisMatrix(worldMat, hub, dir, len);
                boolean alt = (k % 2 == 0);
                float sr = alt ? MAGENTA_R : CYAN_R;
                float sg = alt ? MAGENTA_G : CYAN_G;
                LunarVoxelMeshes.laserBeamPlanes(buf, axis, 0.55F, len, 0.30F, 0.26F, 3,
                        time * 0.18F + k, 0, vRep * 1.4F, sr, sg, 1.0F, fade * 0.95F);
                LunarVoxelMeshes.laserBeamPlanes(buf, axis, 0.55F, len, 0.68F, 0.58F, 3,
                        -time * 0.14F + k, 0, vRep, VIOLET_R, VIOLET_G, 1.0F, fade * 0.45F);
                LunarVoxelMeshes.helicalRibbon(buf, axis, 0.8F, len, 0.64F, 0.56F, 0.12F,
                        4.8F, -time * 0.52F + k, 28, alt ? CYAN_R : MAGENTA_R, alt ? CYAN_G : MAGENTA_G, 1.0F, fade * 0.78F);
            }
        });
    }

    // =========================================================================
    // 13. LUNAR_CHECKER_GRID — 镜海星盘 · 棋盘光廊 (Illusioner Luminous Grid + Light Curtains!)
    // =========================================================================
    private static void queueCheckerGrid(List<Consumer<BufferBuilder>> addRing,
                                         List<Consumer<BufferBuilder>> addRibbon,
                                         List<Consumer<BufferBuilder>> addFlare,
                                         Matrix4f worldMat, Vec3 center, ActiveFx fx,
                                         float baseA, float agePt, float time, boolean p2) {
        double gridYaw = fx.end.x;
        float cellSize = (float) fx.end.y;
        int parity = fx.end.z >= 0.0 ? 0 : 1;
        float warnTicks = Math.max(4.0F, (float) Math.abs(fx.end.z));
        int dim = Math.max(3, Math.round(fx.radius));
        int half = dim / 2;
        float halfSpan = dim * 0.5F * cellSize;
        float cos = (float) Math.cos(gridYaw);
        float sin = (float) Math.sin(gridYaw);

        float cr = p2 ? MAGENTA_R : CYAN_R;
        float cg = p2 ? MAGENTA_G : CYAN_G;
        float altR = p2 ? CYAN_R : VIOLET_R;
        float altG = p2 ? CYAN_G : VIOLET_G;

        // Local-to-camera-relative matrix aligned with the rotated checkerboard on the Mirror Sea
        Matrix4f gridM = new Matrix4f(worldMat)
                .translate((float) center.x, (float) center.y + 0.06F, (float) center.z)
                .rotateY((float) -gridYaw);

        if (agePt < warnTicks) {
            float wp = Mth.clamp(agePt / warnTicks, 0.0F, 1.0F);
            float pulse = 0.58F + 0.42F * wp;
            float fade = baseA * pulse;

            // 1. Crisp overall Mirror-Sea star-grid lattice lines (so players immediately see safe vs danger cells!)
            addRibbon.add(buf -> {
                float lineW = 0.075F;
                for (int i = 0; i <= dim; i++) {
                    float off = -halfSpan + i * cellSize;
                    // Horizontal grid line along X
                    LunarVoxelFx.quad(buf, false, gridM,
                            -halfSpan, 0.02F, off - lineW, 0.0F, 0.0F,
                            -halfSpan, 0.02F, off + lineW, 1.0F, 0.0F,
                             halfSpan, 0.02F, off + lineW, 1.0F, dim * 1.4F,
                             halfSpan, 0.02F, off - lineW, 0.0F, dim * 1.4F,
                            altR, altG, 1.0F, fade * 0.56F, 0, 1, 0);
                    // Vertical grid line along Z
                    LunarVoxelFx.quad(buf, false, gridM,
                            off - lineW, 0.02F, -halfSpan, 0.0F, 0.0F,
                            off + lineW, 0.02F, -halfSpan, 1.0F, 0.0F,
                            off + lineW, 0.02F,  halfSpan, 1.0F, dim * 1.4F,
                            off - lineW, 0.02F,  halfSpan, 0.0F, dim * 1.4F,
                            altR, altG, 1.0F, fade * 0.56F, 0, 1, 0);
                }

                // Bright framed danger cells + diagonal warning crosshairs
                float halfC = cellSize * 0.45F;
                float edgeW = 0.14F + 0.08F * wp;
                float diagW = 0.09F + 0.05F * wp;
                for (int ix = -half; ix <= half; ix++) {
                    for (int iz = -half; iz <= half; iz++) {
                        if (Math.floorMod(ix + iz, 2) != parity) continue;
                        float cx = ix * cellSize;
                        float cz = iz * cellSize;
                        emitSquareFrameXZ(buf, gridM, cx, cz, 0.05F, halfC, edgeW, cr, cg, 1.0F, fade * 0.90F);
                        // Subtle translucent rising preview border shimmer right before eruption
                        float prevH = 0.25F + 0.75F * wp * wp;
                        emitSquareCurtainWalls(buf, gridM, cx, cz, halfC, prevH, cr, cg, 1.0F, fade * (0.14F + 0.22F * wp));
                        // Crisp thin X-cross inside danger cell
                        emitFlatLineXZ(buf, gridM, cx - halfC * 0.72F, cz - halfC * 0.72F, cx + halfC * 0.72F, cz + halfC * 0.72F,
                                0.06F, diagW, cr, cg, 1.0F, fade * 0.62F);
                        emitFlatLineXZ(buf, gridM, cx - halfC * 0.72F, cz + halfC * 0.72F, cx + halfC * 0.72F, cz - halfC * 0.72F,
                                0.06F, diagW, cr, cg, 1.0F, fade * 0.62F);
                    }
                }
            });

            // 2. Shrinking concentric Illusioner Vector countdown ring inside every danger cell!
            addRing.add(buf -> {
                float ringR = cellSize * 0.44F * (1.0F - 0.72F * wp);
                for (int ix = -half; ix <= half; ix++) {
                    for (int iz = -half; iz <= half; iz++) {
                        if (Math.floorMod(ix + iz, 2) != parity) continue;
                        Matrix4f cm = new Matrix4f(gridM).translate(ix * cellSize, 0.08F, iz * cellSize);
                        LunarVoxelMeshes.vectorRingQuad(buf, cm, Math.max(0.32F, ringR), cr, cg, 1.0F, fade * 0.88F);
                    }
                }
            });

            // 3. Crisp 4-pointed diamond star-node at each danger cell center!
            addFlare.add(buf -> {
                float fl = (0.45F + 0.55F * wp);
                for (int ix = -half; ix <= half; ix++) {
                    for (int iz = -half; iz <= half; iz++) {
                        if (Math.floorMod(ix + iz, 2) != parity) continue;
                        float lx = ix * cellSize;
                        float lz = iz * cellSize;
                        float wx = (float) center.x + lx * cos - lz * sin;
                        float wz = (float) center.z + lx * sin + lz * cos;
                        LunarVoxelMeshes.starFlareBillboard(buf, worldMat, wx, (float) center.y + 0.24F, wz,
                                fl, time * 0.09F + ix + iz, cr, cg, 1.0F, fade * 0.85F);
                    }
                }
            });
        } else {
            float et = Mth.clamp((agePt - warnTicks) / Math.max(2.0F, fx.duration - warnTicks), 0.0F, 1.0F);
            float rise = Mth.clamp(et / 0.22F, 0.0F, 1.0F);
            float fade = (1.0F - et * et) * baseA;
            if (fade <= 0.02F) return;

            float wallH = 7.4F * (0.28F + 0.72F * rise) * (1.0F - 0.18F * et);
            float halfC = cellSize * 0.47F;

            // 1. Luminous translucent square silk light-curtains + central slender laser column per danger tile!
            addRibbon.add(buf -> {
                for (int ix = -half; ix <= half; ix++) {
                    for (int iz = -half; iz <= half; iz++) {
                        if (Math.floorMod(ix + iz, 2) != parity) continue;
                        float cx = ix * cellSize;
                        float cz = iz * cellSize;
                        emitSquareCurtainWalls(buf, gridM, cx, cz, halfC, wallH, cr, cg, 1.0F, fade * 0.52F);
                        emitSquareFrameXZ(buf, gridM, cx, cz, 0.06F, halfC, 0.22F, cr, cg, 1.0F, fade * 0.94F);
                        Matrix4f colM = new Matrix4f(gridM).translate(cx, 0.0F, cz).rotateX(-Mth.HALF_PI);
                        LunarVoxelMeshes.laserBeamPlanes(buf, colM, 0.0F, wallH * 1.18F,
                                0.42F * (1.0F - 0.45F * et), 0.16F, 2,
                                time * 0.20F + ix * 0.7F + iz, 0.0F, 2.8F,
                                (ix + iz) % 4 == 0 ? altR : cr, (ix + iz) % 4 == 0 ? altG : cg, 1.0F, fade * 0.86F);
                    }
                }
            });

            // 2. Ascending razor Vector Ring sweeping up every erupted tile!
            addRing.add(buf -> {
                float ringY = 0.15F + wallH * (0.15F + 0.85F * et);
                for (int ix = -half; ix <= half; ix++) {
                    for (int iz = -half; iz <= half; iz++) {
                        if (Math.floorMod(ix + iz, 2) != parity) continue;
                        Matrix4f cm = new Matrix4f(gridM).translate(ix * cellSize, ringY, iz * cellSize);
                        LunarVoxelMeshes.vectorRingQuad(buf, cm, halfC * (1.02F - 0.22F * et), altR, altG, 1.0F, fade * 0.90F);
                    }
                }
            });

            // 3. Base starburst flash on eruption
            addFlare.add(buf -> {
                float fl = 1.65F * (1.0F - 0.45F * et);
                for (int ix = -half; ix <= half; ix++) {
                    for (int iz = -half; iz <= half; iz++) {
                        if (Math.floorMod(ix + iz, 2) != parity) continue;
                        float lx = ix * cellSize;
                        float lz = iz * cellSize;
                        float wx = (float) center.x + lx * cos - lz * sin;
                        float wz = (float) center.z + lx * sin + lz * cos;
                        LunarVoxelMeshes.starFlareBillboard(buf, worldMat, wx, (float) center.y + 0.55F, wz,
                                fl, time * 0.12F + ix, cr, cg, 1.0F, fade * 0.92F);
                    }
                }
            });
        }
    }

    private static void emitFlatLineXZ(BufferBuilder buf, Matrix4f m,
                                       float x0, float z0, float x1, float z1,
                                       float y, float halfW,
                                       float r, float g, float b, float a) {
        float dx = x1 - x0, dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dz * dz);
        if (len < 1e-4F) return;
        float nx = (-dz / len) * halfW;
        float nz = (dx / len) * halfW;
        LunarVoxelFx.quad(buf, false, m,
                x0 - nx, y, z0 - nz, 0.0F, 0.0F,
                x0 + nx, y, z0 + nz, 1.0F, 0.0F,
                x1 + nx, y, z1 + nz, 1.0F, len * 0.45F,
                x1 - nx, y, z1 - nz, 0.0F, len * 0.45F,
                r, g, b, a, 0, 1, 0);
    }

    private static void emitSquareFrameXZ(BufferBuilder buf, Matrix4f m,
                                          float cx, float cz, float y, float halfC, float w,
                                          float r, float g, float b, float a) {
        emitFlatLineXZ(buf, m, cx - halfC, cz - halfC, cx + halfC, cz - halfC, y, w, r, g, b, a);
        emitFlatLineXZ(buf, m, cx + halfC, cz - halfC, cx + halfC, cz + halfC, y, w, r, g, b, a);
        emitFlatLineXZ(buf, m, cx + halfC, cz + halfC, cx - halfC, cz + halfC, y, w, r, g, b, a);
        emitFlatLineXZ(buf, m, cx - halfC, cz + halfC, cx - halfC, cz - halfC, y, w, r, g, b, a);
    }

    private static void emitSquareCurtainWalls(BufferBuilder buf, Matrix4f m,
                                               float cx, float cz, float halfC, float height,
                                               float r, float g, float b, float a) {
        if (a <= 0.01F || height <= 0.05F) return;
        float x0 = cx - halfC, x1 = cx + halfC;
        float z0 = cz - halfC, z1 = cz + halfC;
        // UV.x runs vertically (0.50 = bright glowing base crest, 0.02 = soft vanishing top edge in MODE_SILK_RIBBON!)
        float vSpan = Math.max(1.5F, halfC * 0.8F);
        LunarVoxelFx.quad(buf, false, m, x0, 0.0F, z0, 0.50F, 0.0F, x1, 0.0F, z0, 0.50F, vSpan, x1, height, z0, 0.04F, vSpan, x0, height, z0, 0.04F, 0.0F, r, g, b, a, 0, 0, -1);
        LunarVoxelFx.quad(buf, false, m, x1, 0.0F, z1, 0.50F, 0.0F, x0, 0.0F, z1, 0.50F, vSpan, x0, height, z1, 0.04F, vSpan, x1, height, z1, 0.04F, 0.0F, r, g, b, a, 0, 0, 1);
        LunarVoxelFx.quad(buf, false, m, x1, 0.0F, z0, 0.50F, 0.0F, x1, 0.0F, z1, 0.50F, vSpan, x1, height, z1, 0.04F, vSpan, x1, height, z0, 0.04F, 0.0F, r, g, b, a, 1, 0, 0);
        LunarVoxelFx.quad(buf, false, m, x0, 0.0F, z1, 0.50F, 0.0F, x0, 0.0F, z0, 0.50F, vSpan, x0, height, z0, 0.04F, vSpan, x0, height, z1, 0.04F, 0.0F, r, g, b, a, -1, 0, 0);
    }

    private static final class ActiveFx {
        final ModNetworking.TelegraphKind kind;
        Vec3 prevStart, start;
        Vec3 prevEnd, end;
        float radius;
        int duration;
        final int argb;
        int age = 0;

        ActiveFx(ModNetworking.TelegraphKind kind, Vec3 start, Vec3 end, float radius, int duration, int argb) {
            this.kind = kind;
            this.prevStart = this.start = start;
            this.prevEnd = this.end = end;
            this.radius = radius;
            this.duration = duration;
            this.argb = argb;
        }

        void updateTarget(Vec3 newStart, Vec3 newEnd, float newRadius, int newDuration) {
            this.prevStart = this.start;
            this.prevEnd = this.end;
            this.start = newStart;
            this.end = newEnd;
            this.radius = newRadius;
            this.duration = newDuration;
            this.age = 0;
        }

        Vec3 interpStart(float pt) {
            if (kind != ModNetworking.TelegraphKind.LUNAR_COMET_BEAM) return start;
            float f = Mth.clamp((age + pt) / 2.0F, 0.0F, 1.0F);
            return prevStart.lerp(start, f);
        }

        Vec3 interpEnd(float pt) {
            if (kind != ModNetworking.TelegraphKind.LUNAR_COMET_BEAM) return end;
            float f = Mth.clamp((age + pt) / 2.0F, 0.0F, 1.0F);
            return prevEnd.lerp(end, f);
        }
    }
}

package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.xuwu.aetherreforged.combat.RemasteredBossEntity;
import net.xuwu.aetherreforged.network.ModNetworking;
import org.joml.Matrix4f;

/**
 * Renders an unmistakable glowing 3D overhead dizzy/stunned VFX above staggered bosses:
 * - Tilted wobbling dual counter-rotating dizzy halo rings
 * - 4 orbiting volumetric 3D golden 4-pointed stars with trailing comet arcs
 */
public final class BossStunVfxRenderer {
    private BossStunVfxRenderer() {}

    public static void renderStunHalo(RemasteredBossEntity<?> boss, float partialTick,
                                      PoseStack poseStack, MultiBufferSource bufferSource,
                                      float headOffsetY, float orbitRadius) {
        if (!boss.isStaggered() || !boss.isAlive()) {
            return;
        }

        float time = boss.tickCount + partialTick;
        float bob = Mth.sin(time * 0.22F) * 0.055F;

        // Theme-accented ring color + classic bright golden dizzy stars
        float ringR = 1.0F, ringG = 0.86F, ringB = 0.28F;
        if (boss.getBossTheme() == ModNetworking.BossTheme.GOLD || boss.getBossTheme() == ModNetworking.BossTheme.SOLAR_SERVANT) {
            // Frozen eclipse stagger tint for ring while keeping bright golden stars
            ringR = 0.45F; ringG = 0.90F; ringB = 1.0F;
        } else if (boss.getBossTheme() == ModNetworking.BossTheme.BRONZE) {
            ringR = 0.65F; ringG = 0.92F; ringB = 1.0F;
        } else if (boss.getBossTheme() == ModNetworking.BossTheme.DIAMOND) {
            ringR = 0.72F; ringG = 0.56F; ringB = 1.0F;
        }

        VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());

        poseStack.pushPose();
        poseStack.translate(0.0F, headOffsetY + bob, 0.0F);
        // Gentle drunken/dizzy halo wobble
        poseStack.mulPose(Axis.XP.rotationDegrees(Mth.sin(time * 0.14F) * 11.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.cos(time * 0.14F) * 11.0F));

        // 1. Outer wavy golden dizzy ring
        drawWavyRing(vc, poseStack.last().pose(), orbitRadius, 0.045F, 36, time * 0.22F,
                ringR, ringG, ringB, 0.72F);

        // 2. Inner crisp counter-spinning ring
        drawWavyRing(vc, poseStack.last().pose(), orbitRadius * 0.68F, 0.028F, 28, -time * 0.30F,
                1.0F, 0.96F, 0.75F, 0.55F);

        // 3. 4 Orbiting 3D spinning golden dizzy stars + comet tail arcs
        float baseOrbit = time * 0.17F;
        for (int i = 0; i < 4; i++) {
            float angle = baseOrbit + (float) (i * Math.PI * 0.5);
            float sx = Mth.cos(angle) * orbitRadius;
            float sz = Mth.sin(angle) * orbitRadius;
            float sy = Mth.sin(angle * 2.0F + time * 0.22F) * 0.045F;

            // Trailing golden arc behind each star
            drawStarTrail(vc, poseStack.last().pose(), orbitRadius, angle, time * 0.22F,
                    1.0F, 0.88F, 0.30F, 0.65F);

            // Volumetric 3D 4-pointed spinning star
            poseStack.pushPose();
            poseStack.translate(sx, sy, sz);
            poseStack.mulPose(Axis.YP.rotationDegrees(-angle * Mth.RAD_TO_DEG + time * 10.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.sin(time * 0.25F + i) * 20.0F));
            float pulse = 1.0F + Mth.sin(time * 0.45F + i * 1.5F) * 0.14F;
            draw3DStar(vc, poseStack.last().pose(), 0.17F * pulse, 0.048F * pulse, 1.0F, 0.88F, 0.22F, 0.95F);
            draw3DStar(vc, poseStack.last().pose(), 0.095F * pulse, 0.032F * pulse, 1.0F, 1.0F, 0.90F, 1.0F);
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    private static void drawWavyRing(VertexConsumer vc, Matrix4f mat, float radius, float halfWidth,
                                     int segments, float phase, float r, float g, float b, float a) {
        float innerR = Math.max(0.05F, radius - halfWidth);
        float outerR = radius + halfWidth;
        for (int i = 0; i < segments; i++) {
            float a0 = (float) (Math.PI * 2.0 * i / segments);
            float a1 = (float) (Math.PI * 2.0 * (i + 1) / segments);
            float y0 = Mth.sin(a0 * 2.0F + phase) * 0.045F;
            float y1 = Mth.sin(a1 * 2.0F + phase) * 0.045F;

            float ix0 = Mth.cos(a0) * innerR, iz0 = Mth.sin(a0) * innerR;
            float ox0 = Mth.cos(a0) * outerR, oz0 = Mth.sin(a0) * outerR;
            float ix1 = Mth.cos(a1) * innerR, iz1 = Mth.sin(a1) * innerR;
            float ox1 = Mth.cos(a1) * outerR, oz1 = Mth.sin(a1) * outerR;

            quad(vc, mat, ix0, y0, iz0, ox0, y0, oz0, ox1, y1, oz1, ix1, y1, iz1, r, g, b, a);
        }
    }

    private static void drawStarTrail(VertexConsumer vc, Matrix4f mat, float radius, float headAngle, float wavePhase,
                                      float r, float g, float b, float a) {
        int steps = 6;
        float arcSpan = 0.58F;
        for (int s = 0; s < steps; s++) {
            float t0 = (float) s / steps;
            float t1 = (float) (s + 1) / steps;
            float a0 = headAngle - t0 * arcSpan;
            float a1 = headAngle - t1 * arcSpan;
            float w0 = 0.055F * (1.0F - t0);
            float w1 = 0.055F * (1.0F - t1);
            float alpha0 = a * (1.0F - t0);
            float alpha1 = a * (1.0F - t1);

            float y0 = Mth.sin(a0 * 2.0F + wavePhase) * 0.045F;
            float y1 = Mth.sin(a1 * 2.0F + wavePhase) * 0.045F;

            float x0 = Mth.cos(a0) * radius, z0 = Mth.sin(a0) * radius;
            float x1 = Mth.cos(a1) * radius, z1 = Mth.sin(a1) * radius;

            // Vertical ribbon tail visible clearly from side camera angles
            vc.vertex(mat, x0, y0 - w0, z0).color(r, g, b, alpha0).endVertex();
            vc.vertex(mat, x0, y0 + w0, z0).color(r, g, b, alpha0).endVertex();
            vc.vertex(mat, x1, y1 + w1, z1).color(r, g, b, alpha1).endVertex();
            vc.vertex(mat, x1, y1 - w1, z1).color(r, g, b, alpha1).endVertex();
        }
    }

    private static void draw3DStar(VertexConsumer vc, Matrix4f mat, float tip, float waist,
                                   float r, float g, float b, float a) {
        // 3 orthogonal 4-pointed star cross-planes (XY, ZY, XZ) -> crisp 3D star from every viewing angle!
        // XY plane: vertical diamond + horizontal diamond
        quad(vc, mat, 0, tip, 0, waist, 0, 0, 0, -tip, 0, -waist, 0, 0, r, g, b, a);
        quad(vc, mat, tip, 0, 0, 0, waist, 0, -tip, 0, 0, 0, -waist, 0, r, g, b, a);
        // ZY plane: vertical diamond + depth diamond
        quad(vc, mat, 0, tip, 0, 0, 0, waist, 0, -tip, 0, 0, 0, -waist, r, g, b, a);
        quad(vc, mat, 0, 0, tip, 0, waist, 0, 0, 0, -tip, 0, -waist, 0, r, g, b, a);
        // XZ plane: flat horizontal 4-point sparkle
        quad(vc, mat, tip, 0, 0, 0, 0, waist, -tip, 0, 0, 0, 0, -waist, r, g, b, a);
        quad(vc, mat, 0, 0, tip, waist, 0, 0, 0, 0, -tip, -waist, 0, 0, r, g, b, a);
    }

    private static void quad(VertexConsumer vc, Matrix4f m,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             float r, float g, float b, float a) {
        vc.vertex(m, x0, y0, z0).color(r, g, b, a).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, a).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, a).endVertex();
        vc.vertex(m, x3, y3, z3).color(r, g, b, a).endVertex();
    }
}

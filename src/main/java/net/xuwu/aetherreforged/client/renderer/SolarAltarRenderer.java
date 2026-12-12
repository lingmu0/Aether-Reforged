package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.xuwu.aetherreforged.entity.sunspirit.SolarAltar;
import net.xuwu.aetherreforged.entity.sunspirit.SunConstructEntity.Kind;
import org.joml.Matrix4f;

import static net.xuwu.aetherreforged.client.vfx.VoxelLight.drawBox;

final class SolarAltarRenderer {
    private SolarAltarRenderer() {}

    // Local Z is the same horizontal axis used by the server's wall test.
    static void wall(Kind kind, PoseStack pose, MultiBufferSource buffers, float power, float height, float reach, float time) {
        boolean blue = kind == Kind.BARRIER_24;
        boolean warning = kind == Kind.WARNING_LINE;
        if (blue) {
            pose.pushPose();
            pose.scale(1, height, reach);
            SliderModels.renderCentered(SunModels.BARRIER_24, pose, buffers, SliderModels.translucentAtlas(), LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        float r = blue ? 0.18F : 1.0F;
        float g = blue ? 0.80F : warning ? 0.38F : 0.76F;
        float b = blue ? 1.0F : 0.06F;
        float strength = warning ? 0.43F : power;
        float radius = blue ? SolarAltar.BLUE_RADIUS : SolarAltar.CROSS_RADIUS;
        float edge = Math.min(height * 0.12F, 0.055F + strength * 0.095F);

        // Translucent amber preview, then the ivory core and yellow glass outline of the first-phase rays.
        if (!blue) {
            drawBox(vc, m, -0.04F, 0, -reach, 0.04F, height, reach, r, g, b, 0.23F * strength);
            if (!warning) {
                float half = strength * 0.21F;
                drawBox(vc, m, -half, height * 0.5F - half, -reach, half, height * 0.5F + half, reach,
                        1, 0.96F, 0.64F, strength * 0.85F);
            }
        }
        drawBox(vc, m, -radius, 0.01F, -reach, radius, 0.04F, reach, r, g, b, 0.21F * strength);
        for (int i = 0; i < 2; i++) {
            float y = i == 0 ? 0 : height - edge;
            drawBox(vc, m, -edge, y, -reach, edge, y + edge, reach, r, g, b, 0.86F * strength);
            float x = i == 0 ? -radius : radius;
            drawBox(vc, m, x - 0.04F, 0, -reach, x + 0.04F, edge * 0.5F, reach, r, g, b, 0.64F * strength);
        }
        // Separated vertical highlights leave sight lines open to the other side of the arena.
        for (int z = -((int) reach) + 1; z < reach; z += 2) {
            float phase = Mth.frac(time * 0.046F + Math.abs(z) * 0.317F);
            float y = phase * height * 0.74F;
            drawBox(vc, m, -0.06F, y, z - 0.065F, 0.06F, y + height * 0.26F, z + 0.065F,
                    r, g, b, strength * (0.34F + 0.22F * Mth.sin(phase * Mth.PI)));
        }
    }

    static void emitters(PoseStack pose, MultiBufferSource buffers, boolean blue, float time) {
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        pose.pushPose();
        pose.scale(1 / 16.0F, 1 / 16.0F, 1 / 16.0F);
        pose.translate(0, -8, 0);
        float pulse = 0.72F + 0.16F * Mth.sin(time * 0.17F);
        float r = blue ? 0.14F : 1, b = blue ? 1 : 0.17F;
        for (int side = 0; side < 4; side++) {
            Matrix4f m = pose.last().pose();
            for (int tier = 0; tier < 2; tier++) {
                float y = 2.1F + tier * 13;
                drawBox(vc, m, -0.46F, y - 0.46F, 9.48F, 0.46F, y + 0.46F, 9.62F, r, 0.85F, b, pulse);
                float fill = 2.7F + 1.8F * Mth.sin(time * 0.14F + tier * 1.4F);
                drawBox(vc, m, -0.29F, y + 1.3F, 9.01F, 0.29F, y + 1.3F + fill, 9.07F, 0.19F, 0.76F, 1, 0.5F);
            }
            drawBox(vc, m, -0.39F, 26.1F, 8.7F, 0.39F, 28, 8.82F, r, 0.92F, b, pulse);
            pose.mulPose(Axis.YP.rotationDegrees(90));
        }
        pose.popPose();
    }
}

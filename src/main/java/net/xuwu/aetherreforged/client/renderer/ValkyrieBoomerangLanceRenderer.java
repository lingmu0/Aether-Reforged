package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.client.model.RemasteredValkyrieQueenModel;
import net.xuwu.aetherreforged.entity.valkyrie.RemasteredValkyrieQueenEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieBoomerangLanceEntity;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.texture.AutoGlowingTexture;

/**
 * 3D Radiant Golden-Silver Renderer for the Valkyrie Queen's Boomerang Lance.
 * Draws the sculpted flying/planted Valkyrie Lance, vertical planted lightning pillar,
 * pulsing shock rings, and live telekinetic golden energy tether connecting back to the Queen!
 */
public class ValkyrieBoomerangLanceRenderer extends EntityRenderer<ValkyrieBoomerangLanceEntity> {
    private static final double LANCE_MIDPOINT = (10.0 + 67.0) / 2.0;

    public ValkyrieBoomerangLanceRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public boolean shouldRender(ValkyrieBoomerangLanceEntity entity, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(ValkyrieBoomerangLanceEntity entity, float yaw, float partialTick,
                       PoseStack pose, MultiBufferSource buffer, int packedLight) {
        float time = entity.tickCount + partialTick;
        int phase = entity.getPhase();
        float lYaw = entity.getLanceYaw();
        float lPitch = entity.getLancePitch();
        boolean planted = phase == ValkyrieBoomerangLanceEntity.PHASE_PLANTED;
        Entity owner = entity.level().getEntity(entity.getOwnerEntityId());

        pose.pushPose();
        if (!planted) pose.translate(0.0, 0.35, 0.0);
        pose.mulPose(Axis.YP.rotationDegrees(-lYaw));
        pose.mulPose(Axis.XP.rotationDegrees(lPitch));
        if (planted) {
            // Keep the tip just inside the impact point even with the planted tilt.
            pose.translate(0, 0, -1.62);
        } else {
            pose.mulPose(Axis.ZP.rotationDegrees(time * 28.0F));
        }

        boolean rendered = owner instanceof RemasteredValkyrieQueenEntity queen && drawLance(queen, pose, buffer);
        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        if (!rendered) {
            // The projectile can arrive before its owner starts tracking on the client.
            drawTaperedBlade(vc, m, 0.14F, -1.78F, 1.78F, 1.0F, 0.99F, 0.92F, 0.98F);
        }
        if (!planted) {
            drawTaperedBlade(vc, m, 0.38F, -1.75F, 1.65F, 1.0F, 0.90F, 0.36F, 0.22F);
        }
        pose.popPose();

        // 2. When planted in ground: vertical crackling golden lightning column + pulsing shock ring + recall tether!
        if (planted) {
            Matrix4f wm = pose.last().pose();
            float pulse = 0.65F + 0.35F * Mth.sin(time * 0.65F);

            // Vertical golden lightning pillar rising from planted spear
            drawVerticalCylinder(vc, wm, 0.24F, 0.12F, 5.2F, 12, 1.0F, 0.99F, 0.88F, 0.75F * pulse);
            drawVerticalCylinder(vc, wm, 0.58F, 0.30F, 5.6F, 12, 1.0F, 0.82F, 0.24F, 0.36F * pulse);

            // Expanding periodic warning shock rings at ground level (r = 0.6 -> 3.0)
            float ringPhase = (time % 11.0F) / 11.0F;
            float ringR = Mth.lerp(ringPhase, 0.5F, 3.0F);
            float ringAlpha = (1.0F - ringPhase) * 0.72F;
            drawFlatRing(vc, wm, 0.08F, ringR, Math.max(0.1F, ringR - 0.18F), 24, 1.0F, 0.88F, 0.32F, ringAlpha);
            // Outer danger perimeter subtle ring at r = 2.85
            drawFlatRing(vc, wm, 0.06F, 2.90F, 2.76F, 28, 1.0F, 0.76F, 0.22F, 0.36F);

            // Live glowing telekinetic energy tether connecting planted spear to the Queen's outstretched hand!
            if (owner != null && owner.isAlive()) {
                Vec3 end = owner.getPosition(partialTick).subtract(entity.getPosition(partialTick)).add(0.0, 2.15, 0.0);
                drawEnergyTether(vc, wm, new Vec3(0.0, 2.25, 0.0), end, time);
            }
        }
    }

    private boolean drawLance(RemasteredValkyrieQueenEntity queen, PoseStack pose, MultiBufferSource buffer) {
        if (!(entityRenderDispatcher.getRenderer(queen) instanceof RemasteredValkyrieQueenRenderer renderer)) {
            return false;
        }
        var model = renderer.getGeoModel();
        GeoBone lance = model.getBakedModel(model.getModelResource(queen)).getBone("lance").orElse(null);
        if (lance == null) return false;

        // Use the same cubes and phase texture, without applying the hand pose or advancing the queen's animation.
        ResourceLocation texture = model.getTextureResource(queen);
        // GeckoLib moves the emissive pixels out of the base texture, even under full light.
        RenderType glow = AutoGlowingTexture.getRenderType(texture);
        pose.pushPose();
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.translate(-lance.getPivotX() / 16, -LANCE_MIDPOINT / 16, -lance.getPivotZ() / 16);
        renderer.renderDetachedLance(pose, lance, buffer.getBuffer(RenderType.entityCutoutNoCull(texture)));
        renderer.renderDetachedLance(pose, lance, buffer.getBuffer(glow));
        pose.popPose();
        return true;
    }

    private static void drawEnergyTether(VertexConsumer vc, Matrix4f m, Vec3 start, Vec3 end, float time) {
        int segs = 12;
        Vec3 diff = end.subtract(start);
        if (diff.lengthSqr() < 0.25) return;
        Vec3 prev = start;
        for (int i = 1; i <= segs; i++) {
            float u = i / (float) segs;
            double sag = Math.sin(u * Math.PI) * 0.45;
            double wave = Math.sin(u * 14.0 - time * 0.85) * 0.11 * Math.sin(u * Math.PI);
            Vec3 p = start.lerp(end, u).add(wave, sag + wave * 0.6, -wave);
            emitRibbon(vc, m, prev, p, 0.055F, 1.0F, 0.99F, 0.88F, 0.82F);
            emitRibbon(vc, m, prev, p, 0.135F, 1.0F, 0.82F, 0.22F, 0.34F);
            prev = p;
        }
    }

    private static void emitRibbon(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, float w,
                                   float r, float g, float bl, float al) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1.0e-6) return;
        Vec3 n = dir.normalize();
        Vec3 side1 = n.cross(new Vec3(0, 1, 0));
        if (side1.lengthSqr() < 1.0e-4) side1 = new Vec3(1, 0, 0);
        side1 = side1.normalize().scale(w);
        Vec3 side2 = n.cross(side1).normalize().scale(w);

        quad(vc, m, a.subtract(side1), a.add(side1), b.add(side1), b.subtract(side1), r, g, bl, al);
        quad(vc, m, a.subtract(side2), a.add(side2), b.add(side2), b.subtract(side2), r, g, bl, al);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Vec3 v0, Vec3 v1, Vec3 v2, Vec3 v3,
                             float r, float g, float b, float a) {
        vc.vertex(m, (float) v0.x, (float) v0.y, (float) v0.z).color(r, g, b, a).endVertex();
        vc.vertex(m, (float) v1.x, (float) v1.y, (float) v1.z).color(r, g, b, a).endVertex();
        vc.vertex(m, (float) v2.x, (float) v2.y, (float) v2.z).color(r, g, b, a).endVertex();
        vc.vertex(m, (float) v3.x, (float) v3.y, (float) v3.z).color(r, g, b, a).endVertex();
    }

    private static void drawTaperedBlade(VertexConsumer vc, Matrix4f m, float halfW, float zBase, float zTip,
                                         float r, float g, float b, float a) {
        Vec3 tip = new Vec3(0, 0, zTip);
        Vec3 t = new Vec3(0, halfW, zBase);
        Vec3 bt = new Vec3(0, -halfW, zBase);
        Vec3 l = new Vec3(-halfW, 0, zBase);
        Vec3 rt = new Vec3(halfW, 0, zBase);
        quad(vc, m, t, rt, tip, tip, r, g, b, a);
        quad(vc, m, rt, bt, tip, tip, r, g, b, a);
        quad(vc, m, bt, l, tip, tip, r, g, b, a);
        quad(vc, m, l, t, tip, tip, r, g, b, a);
    }

    private static void drawVerticalCylinder(VertexConsumer vc, Matrix4f m, float botR, float topR, float h, int segs,
                                             float r, float g, float b, float a) {
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0 * i) / segs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            vc.vertex(m, c0 * botR, 0.05F, s0 * botR).color(r, g, b, a).endVertex();
            vc.vertex(m, c1 * botR, 0.05F, s1 * botR).color(r, g, b, a).endVertex();
            vc.vertex(m, c1 * topR, h, s1 * topR).color(r, g, b, 0.0F).endVertex();
            vc.vertex(m, c0 * topR, h, s0 * topR).color(r, g, b, 0.0F).endVertex();
        }
    }

    private static void drawFlatRing(VertexConsumer vc, Matrix4f m, float y, float outerR, float innerR, int segs,
                                     float r, float g, float b, float a) {
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0 * i) / segs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            vc.vertex(m, c0 * innerR, y, s0 * innerR).color(r, g, b, a).endVertex();
            vc.vertex(m, c0 * outerR, y, s0 * outerR).color(r, g, b, a).endVertex();
            vc.vertex(m, c1 * outerR, y, s1 * outerR).color(r, g, b, a).endVertex();
            vc.vertex(m, c1 * innerR, y, s1 * innerR).color(r, g, b, a).endVertex();
        }
    }

    @Override
    public ResourceLocation getTextureLocation(ValkyrieBoomerangLanceEntity entity) {
        Entity owner = entity.level().getEntity(entity.getOwnerEntityId());
        return RemasteredValkyrieQueenModel.textureForPhase(
                owner instanceof RemasteredValkyrieQueenEntity queen ? queen.getPhase() : 1);
    }
}

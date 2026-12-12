package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.xuwu.aetherreforged.entity.sunspirit.LegendarySunSpiritEntity;

/**
 * Renders the Servant and the awakened Solar Core with independent client-side visual scale.
 */
public class LegendarySunSpiritRenderer extends EntityRenderer<LegendarySunSpiritEntity> {
    public LegendarySunSpiritRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 1.4F;
    }

    @Override
    public void render(LegendarySunSpiritEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        boolean ending = entity.isDeadOrDying();
        if (!ending && entity.isHiddenVisual()) {
            return;
        }

        float age = ending ? entity.finaleAge(partialTick) : 0;
        boolean frozen = ending ? age >= 5 : entity.isFrozenVulnerable();
        ModelResourceLocation model = frozen ? SunModels.FROZEN_SUN : SunModels.SCORCHING_SUN;
        float yaw = entity.getLerpedVisualYaw(partialTick);
        float pitch = entity.getLerpedVisualPitch(partialTick);
        int overlay = OverlayTexture.pack(
                OverlayTexture.u(0.0F),
                OverlayTexture.v(!ending && entity.hurtTime > 0));

        poseStack.pushPose();
        poseStack.translate(0.0F, LegendarySunSpiritEntity.APERTURE_Y, 0.0F);
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        float focusAge = entity.focusAge(partialTick);
        poseStack.mulPose(Axis.ZP.rotationDegrees(SolarFracture.focus(2, focusAge)));
        // The BossRush wheel lies in YZ. Map its +X face onto the aperture's +Z normal.
        poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F));
        float charge = entity.armillary().charge(partialTick);
        float scale = 3.0F + 0.55F * (ending ? 1 : charge);
        scale *= SolarFracture.focus(1, focusAge);
        if (ending) scale *= Mth.clamp((86 - age) / 7, 0.0F, 1.0F);
        if (scale > 0.001F) {
            poseStack.scale(scale, scale, scale);
            SliderModels.renderCentered(model, poseStack, bufferSource, SliderModels.solidAtlas(), LightTexture.FULL_BRIGHT, overlay);
        }
        poseStack.popPose();
        if (ending) {
            SolarArmillaryRenderer.finale(entity, partialTick, poseStack, bufferSource, age);
        } else {
            SolarArmillaryRenderer.render(entity, partialTick, poseStack, bufferSource);
        }
        poseStack.popPose();

        // Overhead orbiting ice-star halo while Frozen / Shield-Shattered!
        if (frozen && entity.isAlive()) {
            renderFrozenDizzyStars(entity, partialTick, poseStack, bufferSource);
        }
    }

    private void renderFrozenDizzyStars(LegendarySunSpiritEntity entity, float partialTick,
                                        PoseStack poseStack, MultiBufferSource bufferSource) {
        float time = (entity.tickCount + partialTick) * 0.24F;
        poseStack.pushPose();
        poseStack.translate(0.0F, 4.35F, 0.0F);
        RenderType starRt = SliderModels.translucentAtlas();
        for (int i = 0; i < 4; i++) {
            float angle = time + i * (Mth.TWO_PI / 4.0F);
            float ox = Mth.cos(angle) * 1.45F;
            float oz = Mth.sin(angle) * 1.45F;
            float oy = Mth.sin(time * 2.0F + i * 1.6F) * 0.14F;
            poseStack.pushPose();
            poseStack.translate(ox, oy, oz);
            poseStack.mulPose(Axis.YP.rotationDegrees(-angle * Mth.RAD_TO_DEG * 2.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(35.0F));
            poseStack.scale(0.35F, 0.35F, 0.35F);
            SliderModels.renderCentered(SunModels.ICEBALL, poseStack, bufferSource, starRt, LightTexture.FULL_BRIGHT);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    @Override
    public boolean shouldRender(LegendarySunSpiritEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public ResourceLocation getTextureLocation(LegendarySunSpiritEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}

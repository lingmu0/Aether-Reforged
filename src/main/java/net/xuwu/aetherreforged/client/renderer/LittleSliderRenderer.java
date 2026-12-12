package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.xuwu.aetherreforged.entity.slider.LittleSliderEntity;

/**
 * Renders BossRush Little Slider minions using the ported little_slider 3D model.
 */
public class LittleSliderRenderer extends EntityRenderer<LittleSliderEntity> {
    public LittleSliderRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.5F;
    }

    @Override
    public void render(LittleSliderEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        float yaw = Mth.lerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        int overlay = OverlayTexture.pack(0, entity.hurtTime > 0);
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.5F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
        SliderModels.renderCentered(
                entity.isCritical() ? SliderModels.LITTLE_SLIDER_CRITICAL : SliderModels.LITTLE_SLIDER,
                poseStack, bufferSource,
                SliderModels.solidAtlas(), packedLight, overlay);
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(LittleSliderEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}

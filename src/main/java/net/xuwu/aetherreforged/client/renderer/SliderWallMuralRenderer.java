package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.xuwu.aetherreforged.entity.slider.RemasteredSliderEntity;
import net.xuwu.aetherreforged.entity.slider.SliderWallMuralEntity;

/** Renders the Bronze Sanctum relief under room light, adding its spiral glow during combat. */
public class SliderWallMuralRenderer extends EntityRenderer<SliderWallMuralEntity> {
    public SliderWallMuralRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(SliderWallMuralEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        float size = entity.getMuralSize();
        if (size <= 0.1F) return;

        int state = entity.getVisualState();
        boolean lit = state == RemasteredSliderEntity.VISUAL_AWAKE || state == RemasteredSliderEntity.VISUAL_CRITICAL;
        ModelResourceLocation baseModel = switch (state) {
            case RemasteredSliderEntity.VISUAL_AWAKE -> SliderModels.SLIDER_AWAKE;
            case RemasteredSliderEntity.VISUAL_CRITICAL -> SliderModels.SLIDER_CRITICAL;
            default -> SliderModels.SLIDER_ASLEEP;
        };

        // Sample lighting 1.2 blocks inward from the wall face (in open room air!) instead of inside solid stone!
        float rad = entity.getFacingYaw() * Mth.DEG_TO_RAD;
        double frontX = entity.getX() + Mth.sin(rad) * 1.2;
        double frontZ = entity.getZ() - Mth.cos(rad) * 1.2;
        BlockPos samplePos = BlockPos.containing(frontX, entity.getY(), frontZ);
        int roomLight = LevelRenderer.getLightColor(entity.level(), samplePos);
        int baseLight = lit ? LightTexture.pack(Math.max(11, LightTexture.block(roomLight)), LightTexture.sky(roomLight)) : roomLight;

        poseStack.pushPose();
        // Rotate local -Z to the wall's inward normal, then tilt local +Y (the spiral face!) onto -Z, then spin in-plane.
        poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getFacingYaw()));
        poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(entity.getSpinDeg()));

        poseStack.pushPose();
        poseStack.scale(size, 1.1F, size);
        SliderModels.renderCentered(baseModel, poseStack, bufferSource, SliderModels.solidAtlas(), baseLight);
        poseStack.popPose();

        if (lit) {
            ModelResourceLocation glowModel = state == RemasteredSliderEntity.VISUAL_CRITICAL
                    ? SliderModels.SLIDER_CRITICAL_GLOW : SliderModels.SLIDER_AWAKE_GLOW;
            poseStack.pushPose();
            poseStack.scale(size + 0.02F, 1.12F, size + 0.02F);
            SliderModels.renderCentered(glowModel, poseStack, bufferSource,
                    SliderModels.emissiveAtlas(), LightTexture.FULL_BRIGHT);
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    @Override
    public boolean shouldRender(SliderWallMuralEntity entity, Frustum camera, double camX, double camY, double camZ) {
        // Wall murals span up to 5x5 blocks beyond their 0.5x0.5 anchor box.
        return entity.distanceToSqr(camX, camY, camZ) < 110.0 * 110.0;
    }

    @Override
    public ResourceLocation getTextureLocation(SliderWallMuralEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}

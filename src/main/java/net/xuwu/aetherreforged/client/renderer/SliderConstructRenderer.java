package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.xuwu.aetherreforged.entity.slider.SliderConstructEntity;

/**
 * Renders all 15 BossRush Slider construct kinds using their exact ported 3D JSON models.
 */
public class SliderConstructRenderer extends EntityRenderer<SliderConstructEntity> {
    public SliderConstructRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(SliderConstructEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        float sx = entity.getLerpedScaleX(partialTick);
        float sy = entity.getLerpedScaleY(partialTick);
        float sz = entity.getLerpedScaleZ(partialTick);
        if (sx <= 0.001F || sy <= 0.001F || sz <= 0.001F) {
            return;
        }

        SliderConstructEntity.ConstructKind kind = entity.getKind();
        int state = entity.getVisualState();
        ModelResourceLocation model = selectModel(kind, state);
        boolean fullbright = isFullbright(kind, state);
        RenderType rt = isTranslucent(kind, state) ? SliderModels.translucentAtlas() : SliderModels.solidAtlas();
        int light = fullbright ? LightTexture.FULL_BRIGHT : packedLight;
        if (kind == SliderConstructEntity.ConstructKind.FALLING_PERISTELE && state >= 2) {
            // Sample interior Boss Room air light near the target floor with skyLight=0 so the stone pillar
            // NEVER catches exterior sunlight or flashes bright while emerging from / retracting into the ceiling!
            double interiorY = entity.getSyncedTargetY() + 3.0;
            BlockPos samplePos = BlockPos.containing(entity.getX(), interiorY, entity.getZ());
            int sampled = LevelRenderer.getLightColor(entity.level(), samplePos);
            int blockLight = Math.min(12, Math.max(8, LightTexture.block(sampled)));
            light = LightTexture.pack(blockLight, 0);
        }

        poseStack.pushPose();
        // Model-specific vertical ground-alignment offsets (since renderCentered offsets by -0.5)
        if (kind == SliderConstructEntity.ConstructKind.FALLING_PERISTELE && state >= 2) {
            poseStack.translate(0.0F, 10.0F, 0.0F);
        } else if (kind == SliderConstructEntity.ConstructKind.IMPACT_WAVE) {
            // slider_impart sits at Y=0.0; lift +0.5 so ring rests flush on top of floor instead of buried underground!
            poseStack.translate(0.0F, 0.5F, 0.0F);
        } else if (kind == SliderConstructEntity.ConstructKind.ROLLING_STONE) {
            poseStack.translate(0.0F, 0.55F, 0.0F);
        } else if (kind == SliderConstructEntity.ConstructKind.EARTHSHAKER) {
            poseStack.translate(0.0F, 0.6F, 0.0F);
        }

        float yaw = entity.getLerpedYaw(partialTick);
        float pitch = entity.getLerpedPitch(partialTick);
        float roll = entity.getLerpedRoll(partialTick);
        poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
        if (pitch != 0.0F) {
            poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        }
        if (roll != 0.0F) {
            poseStack.mulPose(Axis.XP.rotationDegrees(roll));
        }

        poseStack.scale(sx, sy, sz);
        SliderModels.renderCentered(model, poseStack, bufferSource, rt, light);

        // Phantom Virtual Slider gets crimson eye glow too!
        if (kind == SliderConstructEntity.ConstructKind.VIRTUAL_SLIDER && state == 1) {
            poseStack.scale(1.006F, 1.006F, 1.006F);
            SliderModels.renderCentered(SliderModels.SLIDER_CRITICAL_GLOW, poseStack, bufferSource,
                    SliderModels.emissiveAtlas(), LightTexture.FULL_BRIGHT);
        }
        poseStack.popPose();
    }

    private static ModelResourceLocation selectModel(SliderConstructEntity.ConstructKind kind, int state) {
        return switch (kind) {
            case BLUE_RAY -> SliderModels.BLUE_RAY;
            case RED_RAY, SWEEP_RAY, CAGE_RAY -> SliderModels.RED_RAY;
            case ROLLING_STONE -> (state >= 1) ? SliderModels.LITTLE_SLIDER_CRITICAL : SliderModels.LITTLE_SLIDER;
            case IMPACT_WAVE -> (state >= 1) ? SliderModels.SLIDER_IMPART_RED : SliderModels.SLIDER_IMPART;
            case RAY_LAUNCHER -> SliderModels.RAY_LAUNCHER;
            case ENERGY_BALL -> SliderModels.ENERGY_BALL;
            case MAGIC_CIRCLE -> SliderModels.MAGIC_CIRCLE;
            case VERTICAL_RED_RAY -> SliderModels.VERTICAL_RED_RAY;
            case FINAL_LAUNCHER -> SliderModels.FINAL_RAY_LAUNCHER;
            case ENERGY_FLOOR -> (state == 1) ? SliderModels.ENERGY_FLOOR_BLUE : SliderModels.ENERGY_FLOOR_RED;
            case EARTHSHAKER -> SliderModels.EARTHSHAKER;
            case VIRTUAL_SLIDER -> (state == 1) ? SliderModels.SLIDER_CRITICAL : SliderModels.ENERGY_FLOOR_RED;
            case FALLING_PERISTELE -> switch (state) {
                case 0 -> SliderModels.MAGIC_CIRCLE;
                case 1 -> SliderModels.ENERGY_FLOOR_RED;
                default -> SliderModels.PERISTELE;
            };
        };
    }

    private static boolean isFullbright(SliderConstructEntity.ConstructKind kind, int state) {
        return switch (kind) {
            case BLUE_RAY, RED_RAY, SWEEP_RAY, CAGE_RAY, IMPACT_WAVE, ENERGY_BALL,
                 MAGIC_CIRCLE, VERTICAL_RED_RAY, ENERGY_FLOOR -> true;
            case VIRTUAL_SLIDER -> state != 1;
            case FALLING_PERISTELE -> state <= 1;
            default -> false;
        };
    }

    private static boolean isTranslucent(SliderConstructEntity.ConstructKind kind, int state) {
        return switch (kind) {
            case BLUE_RAY, RED_RAY, SWEEP_RAY, CAGE_RAY, IMPACT_WAVE, ENERGY_BALL,
                 MAGIC_CIRCLE, VERTICAL_RED_RAY, ENERGY_FLOOR -> true;
            case VIRTUAL_SLIDER -> state != 1;
            case FALLING_PERISTELE -> state <= 1;
            default -> false;
        };
    }

    @Override
    public boolean shouldRender(SliderConstructEntity entity, Frustum camera, double camX, double camY, double camZ) {
        // Lasers, impact shockwaves, and 20-block pillars extend far beyond their 0.8x0.8 center box.
        return entity.distanceToSqr(camX, camY, camZ) < 128.0 * 128.0;
    }

    @Override
    public ResourceLocation getTextureLocation(SliderConstructEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}

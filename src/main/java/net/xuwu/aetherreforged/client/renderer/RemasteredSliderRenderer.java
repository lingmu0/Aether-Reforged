package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.xuwu.aetherreforged.client.vfx.BossStunVfxRenderer;
import net.xuwu.aetherreforged.entity.slider.RemasteredSliderEntity;

/**
 * Renders the BossRush-ported Slider using its exact standalone 3D models:
 * asleep, awake (+ fullbright eye/spiral glow), critical red (+ fullbright crimson glow),
 * invulnerability enchantment glint shell, and split-in-half vibrating/toppling defeat sequence.
 */
public class RemasteredSliderRenderer extends EntityRenderer<RemasteredSliderEntity> {
    public RemasteredSliderRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 1.25F;
    }

    @Override
    public void render(RemasteredSliderEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);

        int visual = entity.getVisualState();
        int overlay = OverlayTexture.pack(0, entity.hurtTime > 0);

        poseStack.pushPose();
        // BossRush Slider is 2.0x scale (2x2x2 cube), centered at Y + 1.0 above feet
        poseStack.translate(0.0F, 1.0F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getLerpedVisualYaw(partialTick)));

        if (visual == RemasteredSliderEntity.VISUAL_DEATH_SPLIT) {
            renderSplitDeath(entity, partialTick, poseStack, bufferSource, packedLight, overlay);
            poseStack.popPose();
            return;
        }

        ModelResourceLocation baseModel = switch (visual) {
            case RemasteredSliderEntity.VISUAL_AWAKE -> SliderModels.SLIDER_AWAKE;
            case RemasteredSliderEntity.VISUAL_CRITICAL -> SliderModels.SLIDER_CRITICAL;
            default -> SliderModels.SLIDER_ASLEEP;
        };

        boolean shielded = entity.isShielded();

        poseStack.pushPose();
        poseStack.scale(2.0F, 2.0F, 2.0F);
        if (shielded) {
            // Apply vanilla enchantment foil at the EXACT SAME depth as the base model (required by EQUAL_DEPTH_TEST!)
            VertexConsumer foilBuffer = VertexMultiConsumer.create(
                    bufferSource.getBuffer(RenderType.entityGlintDirect()),
                    bufferSource.getBuffer(SliderModels.solidAtlas()));
            SliderModels.renderCentered(baseModel, poseStack, foilBuffer, SliderModels.solidAtlas(), packedLight, overlay);
        } else {
            SliderModels.renderCentered(baseModel, poseStack, bufferSource, SliderModels.solidAtlas(), packedLight, overlay);
        }
        poseStack.popPose();

        // Fullbright emissive eye & top spiral overlay
        if (visual == RemasteredSliderEntity.VISUAL_AWAKE || visual == RemasteredSliderEntity.VISUAL_CRITICAL) {
            ModelResourceLocation glowModel = (visual == RemasteredSliderEntity.VISUAL_CRITICAL)
                    ? SliderModels.SLIDER_CRITICAL_GLOW
                    : SliderModels.SLIDER_AWAKE_GLOW;
            poseStack.pushPose();
            poseStack.scale(2.012F, 2.012F, 2.012F);
            SliderModels.renderCentered(glowModel, poseStack, bufferSource,
                    SliderModels.emissiveAtlas(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        }

        // Outer animated enchantment-glint barrier shell with full [0..2] UVs (unlike tiny block-atlas UVs!)
        // so diagonal violet enchantment bands clearly shimmer across all 6 faces of the invulnerable Slider!
        if (shielded) {
            float anim = entity.tickCount + partialTick;
            RenderType swirl = RenderType.energySwirl(ItemRenderer.ENCHANTED_GLINT_ENTITY, anim * 0.018F, anim * 0.012F);
            renderGlintShellCube(poseStack, bufferSource.getBuffer(swirl), 1.038F, LightTexture.FULL_BRIGHT);
        }

        poseStack.popPose();
        BossStunVfxRenderer.renderStunHalo(entity, partialTick, poseStack, bufferSource, 2.40F, 0.95F);
    }

    private static void renderGlintShellCube(PoseStack poseStack, VertexConsumer vc, float r, int light) {
        PoseStack.Pose pose = poseStack.last();
        int col = 0xD8A86CFF; // Vivid translucent enchantment violet-lavender tint
        // North (-Z)
        emitQuad(pose, vc, -r, -r, -r, -r, r, -r, r, r, -r, r, -r, -r, 0, 0, -1, col, light);
        // South (+Z)
        emitQuad(pose, vc, r, -r, r, r, r, r, -r, r, r, -r, -r, r, 0, 0, 1, col, light);
        // West (-X)
        emitQuad(pose, vc, -r, -r, r, -r, r, r, -r, r, -r, -r, -r, -r, -1, 0, 0, col, light);
        // East (+X)
        emitQuad(pose, vc, r, -r, -r, r, r, -r, r, r, r, r, -r, r, 1, 0, 0, col, light);
        // Up (+Y)
        emitQuad(pose, vc, -r, r, -r, -r, r, r, r, r, r, r, r, -r, 0, 1, 0, col, light);
        // Down (-Y)
        emitQuad(pose, vc, -r, -r, r, -r, -r, -r, r, -r, -r, r, -r, r, 0, -1, 0, col, light);
    }

    private static void emitQuad(PoseStack.Pose pose, VertexConsumer vc,
                                 float x0, float y0, float z0, float x1, float y1, float z1,
                                 float x2, float y2, float z2, float x3, float y3, float z3,
                                 float nx, float ny, float nz, int argb, int light) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0.0F, 2.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(0.0F, 0.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(2.0F, 0.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(2.0F, 2.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

    private void renderSplitDeath(RemasteredSliderEntity entity, float partialTick,
                                  PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int overlay) {
        float t = entity.getSplitTick() + partialTick;
        // Ticks 1..60: left & right halves vibrate violently in opposite vertical directions
        float vibLeftY = 0.0F;
        float vibRightY = 0.0F;
        if (t <= 60.0F) {
            float wave = (float) Math.sin(t * 2.1F) * 0.14F;
            vibLeftY = wave;
            vibRightY = -wave;
        }
        // Ticks 80..99: halves separate outward and topple cleanly sideways (-90 deg)
        float splitProgress = Math.max(0.0F, Math.min(1.0F, (t - 80.0F) / 19.0F));
        float sepZ = splitProgress * 0.95F;
        float liftY = splitProgress * 0.55F;
        float tiltDeg = splitProgress * 88.0F;

        // Left half (local X=[8..16]; after RotY(-90) occupies +Z side -> separates outward along +Z and topples +X!)
        poseStack.pushPose();
        poseStack.translate(0.0F, vibLeftY - 1.0F + liftY, sepZ);
        poseStack.mulPose(Axis.XP.rotationDegrees(tiltDeg));
        poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F));
        poseStack.scale(2.0F, 2.0F, 2.0F);
        SliderModels.renderCentered(SliderModels.SLIDER_CRITICAL_LEFT, poseStack, bufferSource,
                SliderModels.solidAtlas(), packedLight, overlay);
        poseStack.popPose();

        // Right half (local X=[0..8]; after RotY(-90) occupies -Z side -> separates outward along -Z and topples -X!)
        poseStack.pushPose();
        poseStack.translate(0.0F, vibRightY - 1.0F + liftY, -sepZ);
        poseStack.mulPose(Axis.XP.rotationDegrees(-tiltDeg));
        poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F));
        poseStack.scale(2.0F, 2.0F, 2.0F);
        SliderModels.renderCentered(SliderModels.SLIDER_CRITICAL_RIGHT, poseStack, bufferSource,
                SliderModels.solidAtlas(), packedLight, overlay);
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(RemasteredSliderEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}

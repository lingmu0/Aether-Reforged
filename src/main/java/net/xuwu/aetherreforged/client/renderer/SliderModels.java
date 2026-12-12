package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.xuwu.aetherreforged.AetherReforged;

import java.util.List;

/**
 * Registers and renders all 20 BossRush Slider 3D standalone JSON models ported from resources.zip.
 */
public final class SliderModels {
    public static final ModelResourceLocation SLIDER_ASLEEP = loc("slider/slip_magic_stone_asleep");
    public static final ModelResourceLocation SLIDER_AWAKE = loc("slider/slip_magic_stone_awake");
    public static final ModelResourceLocation SLIDER_AWAKE_GLOW = loc("slider/slip_magic_stone_awake_glow");
    public static final ModelResourceLocation SLIDER_CRITICAL = loc("slider/slip_magic_stone_critical");
    public static final ModelResourceLocation SLIDER_CRITICAL_GLOW = loc("slider/slip_magic_stone_critical_glow");
    public static final ModelResourceLocation SLIDER_CRITICAL_LEFT = loc("slider/slip_magic_stone_critical_left");
    public static final ModelResourceLocation SLIDER_CRITICAL_RIGHT = loc("slider/slip_magic_stone_critical_right");

    public static final ModelResourceLocation LITTLE_SLIDER = loc("slider/little_slider");
    public static final ModelResourceLocation LITTLE_SLIDER_CRITICAL = loc("slider/little_slider_critical");
    public static final ModelResourceLocation SLIDER_IMPART = loc("slider/slider_impart");
    public static final ModelResourceLocation SLIDER_IMPART_RED = loc("slider/slider_impart_red");
    public static final ModelResourceLocation BLUE_RAY = loc("slider/blue_ray");
    public static final ModelResourceLocation RED_RAY = loc("slider/red_ray");
    public static final ModelResourceLocation VERTICAL_RED_RAY = loc("slider/vertical_red_ray");
    public static final ModelResourceLocation MAGIC_CIRCLE = loc("slider/magic_circle");
    public static final ModelResourceLocation RAY_LAUNCHER = loc("slider/ray_launcher");
    public static final ModelResourceLocation FINAL_RAY_LAUNCHER = loc("slider/final_ray_launcher");
    public static final ModelResourceLocation EARTHSHAKER = loc("slider/earthshaker");
    public static final ModelResourceLocation ENERGY_FLOOR_BLUE = loc("slider/energy_floor_blue");
    public static final ModelResourceLocation ENERGY_FLOOR_RED = loc("slider/energy_floor_red");
    public static final ModelResourceLocation ENERGY_BALL = loc("slider/energy_ball");
    public static final ModelResourceLocation PERISTELE = loc("slider/peristele");

    public static final List<ModelResourceLocation> ALL = List.of(
            SLIDER_ASLEEP, SLIDER_AWAKE, SLIDER_AWAKE_GLOW,
            SLIDER_CRITICAL, SLIDER_CRITICAL_GLOW,
            SLIDER_CRITICAL_LEFT, SLIDER_CRITICAL_RIGHT,
            LITTLE_SLIDER, LITTLE_SLIDER_CRITICAL, SLIDER_IMPART, SLIDER_IMPART_RED,
            BLUE_RAY, RED_RAY, VERTICAL_RED_RAY,
            MAGIC_CIRCLE, RAY_LAUNCHER, FINAL_RAY_LAUNCHER, EARTHSHAKER,
            ENERGY_FLOOR_BLUE, ENERGY_FLOOR_RED, ENERGY_BALL, PERISTELE
    );

    private SliderModels() {}

    private static ModelResourceLocation loc(String path) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, path));
    }

    public static void registerAdditionalModels(ModelEvent.RegisterAdditional event) {
        for (ModelResourceLocation mrl : ALL) {
            event.register(mrl);
        }
    }

    public static void renderCentered(ModelResourceLocation mrl, PoseStack poseStack, MultiBufferSource bufferSource,
                                      RenderType renderType, int packedLight) {
        renderCentered(mrl, poseStack, bufferSource, renderType, packedLight, OverlayTexture.NO_OVERLAY);
    }

    public static void renderCentered(ModelResourceLocation mrl, PoseStack poseStack, MultiBufferSource bufferSource,
                                      RenderType renderType, int packedLight, int packedOverlay) {
        renderCentered(mrl, poseStack, bufferSource.getBuffer(renderType), renderType, packedLight, packedOverlay);
    }

    public static void renderCentered(ModelResourceLocation mrl, PoseStack poseStack, VertexConsumer vc,
                                      RenderType renderType, int packedLight, int packedOverlay) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getModelManager().getModel(mrl);
        poseStack.pushPose();
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        mc.getBlockRenderer().getModelRenderer().renderModel(
                poseStack.last(), vc, null, model, 1.0F, 1.0F, 1.0F,
                packedLight, packedOverlay, ModelData.EMPTY, renderType);
        poseStack.popPose();
    }

    public static RenderType solidAtlas() {
        return RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS);
    }

    public static RenderType translucentAtlas() {
        return RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS);
    }

    public static RenderType emissiveAtlas() {
        return RenderType.eyes(InventoryMenu.BLOCK_ATLAS);
    }
}

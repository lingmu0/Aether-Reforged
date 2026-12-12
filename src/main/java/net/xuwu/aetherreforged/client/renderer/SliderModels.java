package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.xuwu.aetherreforged.AetherReforged;

import java.util.List;

/**
 * Registers and renders all 20 BossRush Slider 3D standalone JSON models ported from resources.zip.
 */
public final class SliderModels {
    public static final ResourceLocation SLIDER_ASLEEP = loc("slider/slip_magic_stone_asleep");
    public static final ResourceLocation SLIDER_AWAKE = loc("slider/slip_magic_stone_awake");
    public static final ResourceLocation SLIDER_AWAKE_GLOW = loc("slider/slip_magic_stone_awake_glow");
    public static final ResourceLocation SLIDER_CRITICAL = loc("slider/slip_magic_stone_critical");
    public static final ResourceLocation SLIDER_CRITICAL_GLOW = loc("slider/slip_magic_stone_critical_glow");
    public static final ResourceLocation SLIDER_CRITICAL_LEFT = loc("slider/slip_magic_stone_critical_left");
    public static final ResourceLocation SLIDER_CRITICAL_RIGHT = loc("slider/slip_magic_stone_critical_right");

    public static final ResourceLocation LITTLE_SLIDER = loc("slider/little_slider");
    public static final ResourceLocation LITTLE_SLIDER_CRITICAL = loc("slider/little_slider_critical");
    public static final ResourceLocation SLIDER_IMPART = loc("slider/slider_impart");
    public static final ResourceLocation SLIDER_IMPART_RED = loc("slider/slider_impart_red");
    public static final ResourceLocation BLUE_RAY = loc("slider/blue_ray");
    public static final ResourceLocation RED_RAY = loc("slider/red_ray");
    public static final ResourceLocation VERTICAL_RED_RAY = loc("slider/vertical_red_ray");
    public static final ResourceLocation MAGIC_CIRCLE = loc("slider/magic_circle");
    public static final ResourceLocation RAY_LAUNCHER = loc("slider/ray_launcher");
    public static final ResourceLocation FINAL_RAY_LAUNCHER = loc("slider/final_ray_launcher");
    public static final ResourceLocation EARTHSHAKER = loc("slider/earthshaker");
    public static final ResourceLocation ENERGY_FLOOR_BLUE = loc("slider/energy_floor_blue");
    public static final ResourceLocation ENERGY_FLOOR_RED = loc("slider/energy_floor_red");
    public static final ResourceLocation ENERGY_BALL = loc("slider/energy_ball");
    public static final ResourceLocation PERISTELE = loc("slider/peristele");

    public static final List<ResourceLocation> ALL = List.of(
            SLIDER_ASLEEP, SLIDER_AWAKE, SLIDER_AWAKE_GLOW,
            SLIDER_CRITICAL, SLIDER_CRITICAL_GLOW,
            SLIDER_CRITICAL_LEFT, SLIDER_CRITICAL_RIGHT,
            LITTLE_SLIDER, LITTLE_SLIDER_CRITICAL, SLIDER_IMPART, SLIDER_IMPART_RED,
            BLUE_RAY, RED_RAY, VERTICAL_RED_RAY,
            MAGIC_CIRCLE, RAY_LAUNCHER, FINAL_RAY_LAUNCHER, EARTHSHAKER,
            ENERGY_FLOOR_BLUE, ENERGY_FLOOR_RED, ENERGY_BALL, PERISTELE
    );

    private SliderModels() {}

    private static ResourceLocation loc(String path) {
        return new ResourceLocation(AetherReforged.MOD_ID, path);
    }

    public static void registerAdditionalModels(ModelEvent.RegisterAdditional event) {
        for (ResourceLocation mrl : ALL) {
            event.register(mrl);
        }
    }

    public static void renderCentered(ResourceLocation mrl, PoseStack poseStack, MultiBufferSource bufferSource,
                                      RenderType renderType, int packedLight) {
        renderCentered(mrl, poseStack, bufferSource, renderType, packedLight, OverlayTexture.NO_OVERLAY);
    }

    public static void renderCentered(ResourceLocation mrl, PoseStack poseStack, MultiBufferSource bufferSource,
                                      RenderType renderType, int packedLight, int packedOverlay) {
        renderCentered(mrl, poseStack, bufferSource.getBuffer(renderType), renderType, packedLight, packedOverlay);
    }

    public static void renderCentered(ResourceLocation mrl, PoseStack poseStack, VertexConsumer vc,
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

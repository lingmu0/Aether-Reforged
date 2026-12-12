package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.xuwu.aetherreforged.client.model.RemasteredSunSpiritModel;
import net.xuwu.aetherreforged.client.vfx.VoxelLight;
import net.xuwu.aetherreforged.entity.sunspirit.RemasteredSunSpiritEntity;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class RemasteredSunSpiritRenderer extends GeoEntityRenderer<RemasteredSunSpiritEntity> {
    public RemasteredSunSpiritRenderer(EntityRendererProvider.Context context) {
        super(context, new RemasteredSunSpiritModel());
        this.shadowRadius = 1.25F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public void render(RemasteredSunSpiritEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        if (!entity.isAlive() || entity.isInvisible()) return;
        var light = bufferSource.getBuffer(RenderType.lightning());
        boolean ice = entity.isStaggered();
        float time = entity.tickCount + partialTick;
        for (int i = 0; i < 8; i++) {
            float a = i * .7854F + time * (ice ? .12F : .045F);
            float x = (float) Math.cos(a), z = (float) Math.sin(a);
            float y = ice ? 3.65F + .16F * x : .34F + (time * .035F + i * .32F) % 2.35F;
            float w = ice ? .11F : .057F;
            VoxelLight.drawBox(light, poseStack.last().pose(), x-w, y-w, z-w, x+w, y+w, z+w,
                    ice ? .46F : 1, ice ? .95F : .63F, ice ? 1 : .11F, .79F);
        }
    }

    @Override
    public RenderType getRenderType(RemasteredSunSpiritEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }
}

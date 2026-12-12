package net.xuwu.aetherreforged.client.renderer;

import com.aetherteam.aether.client.renderer.AetherModelLayers;
import com.aetherteam.aether.client.renderer.entity.model.CrystalModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/** Uses The Aether's crystal layer directly, including its resource-pack texture overrides. */
public final class SunCrystalRenderer<T extends Entity> extends EntityRenderer<T> {
    private static final ResourceLocation ICE = ResourceLocation.fromNamespaceAndPath("aether", "textures/entity/projectile/crystals/ice_ball.png");
    private static final ResourceLocation FIRE = ResourceLocation.fromNamespaceAndPath("aether", "textures/entity/projectile/crystals/fire_ball.png");
    private final CrystalModel<T> crystal;
    private final boolean ice;

    public SunCrystalRenderer(EntityRendererProvider.Context context, boolean ice) {
        super(context);
        this.crystal = new CrystalModel<>(context.bakeLayer(AetherModelLayers.CLOUD_CRYSTAL));
        this.ice = ice;
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return ice ? ICE : FIRE;
    }

    @Override
    public void render(T entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        super.render(entity, yaw, partialTick, pose, buffers, light);
        pose.pushPose();
        pose.translate(0, entity.getBbHeight() * 0.5F, 0);
        net.xuwu.aetherreforged.client.vfx.SolarVoxelFx.trail(buffers.getBuffer(RenderType.lightning()),
                pose.last().pose(), entity.getDeltaMovement(), entity.getBbWidth() * .31F, ice);
        float scale = entity.getBbWidth() * 1.5F;
        pose.scale(scale, scale, scale);
        renderCrystal(crystal, ice, entity.tickCount + partialTick, pose, buffers);
        pose.popPose();
    }

    static void renderCrystal(CrystalModel<?> crystal, boolean ice, float time, PoseStack pose, MultiBufferSource buffers) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(ice ? ICE : FIRE));
        float spin = time * 36.0F;
        pose.pushPose();
        pose.mulPose(Axis.XP.rotationDegrees(spin));
        crystal.crystal1.render(pose, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        crystal.crystal2.render(pose, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.mulPose(Axis.ZP.rotationDegrees(spin));
        crystal.crystal3.render(pose, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}

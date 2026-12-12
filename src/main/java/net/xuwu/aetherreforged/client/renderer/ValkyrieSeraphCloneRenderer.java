package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.client.vfx.ValkyrieVfxRenderer;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieSeraphCloneEntity;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;

/**
 * Renders the Valkyrie Queen's Golden Seraph Mirage Clone (Skill 7: twin_seraph_cross)
 * using her exact Geckolib geometry in radiant fullbright translucent gold-ivory + dash afterimages!
 */
public class ValkyrieSeraphCloneRenderer extends GeoEntityRenderer<ValkyrieSeraphCloneEntity> {
    private static final ResourceLocation GEO = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "geo/entity/remastered_valkyrie_queen.geo.json");
    private static final ResourceLocation ANIM = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "animations/entity/remastered_valkyrie_queen.animation.json");
    private static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "textures/entity/remastered_valkyrie_queen_ascended.png");

    private boolean renderingAfterimage = false;
    private Vec3 modelOrigin = Vec3.ZERO;
    @Nullable
    private Float overrideYaw = null;
    private final Matrix4f inverseRenderOrigin = new Matrix4f();
    @Nullable
    private Vec3 lanceTip;

    public ValkyrieSeraphCloneRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(ValkyrieSeraphCloneEntity animatable) {
                return GEO;
            }

            @Override
            public ResourceLocation getTextureResource(ValkyrieSeraphCloneEntity animatable) {
                return TEX;
            }

            @Override
            public ResourceLocation getAnimationResource(ValkyrieSeraphCloneEntity animatable) {
                return ANIM;
            }
        });
        this.shadowRadius = 0.0F;
    }

    @Override
    protected void applyRotations(ValkyrieSeraphCloneEntity animatable, PoseStack poseStack, float ageInTicks,
                                  float rotationYaw, float partialTick, float nativeScale) {
        // GeckoLib passes rotationYaw=0 for non-LivingEntity subclasses, so apply the synced clone yaw explicitly!
        float yawToUse = this.overrideYaw != null ? this.overrideYaw : animatable.getCloneYaw();
        super.applyRotations(animatable, poseStack, ageInTicks, yawToUse, partialTick, nativeScale);
    }

    @Override
    public void render(ValkyrieSeraphCloneEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        this.renderingAfterimage = false;
        this.overrideYaw = null;
        this.lanceTip = null;
        this.modelOrigin = RemasteredValkyrieQueenRenderer.interpolatedPosition(entity, partialTick);
        this.inverseRenderOrigin.set(poseStack.last().pose()).invert();
        super.render(entity, entity.getCloneYaw(), partialTick, poseStack, bufferSource, LightTexture.FULL_BRIGHT);

        if (this.lanceTip != null) {
            ValkyrieVfxRenderer.updateLanceTip(entity.getId(), this.modelOrigin.add(this.lanceTip));
        }
    }

    @Override
    public void actuallyRender(PoseStack poseStack, ValkyrieSeraphCloneEntity entity, BakedGeoModel model,
                               RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                               boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        super.actuallyRender(poseStack, entity, model, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, colour);
        if (isReRender) {
            return;
        }
        for (var ai : entity.getAfterimages()) {
            float alpha = ai.alpha(partialTick) * 0.75F;
            if (alpha <= 0.03F) {
                continue;
            }
            Float prevYaw = this.overrideYaw;
            this.overrideYaw = ai.yBodyRot();
            this.renderingAfterimage = true;
            poseStack.pushPose();
            try {
                poseStack.translate(ai.x() - this.modelOrigin.x, ai.y() - this.modelOrigin.y, ai.z() - this.modelOrigin.z);
                RenderType type = RenderType.entityTranslucent(this.getTextureLocation(entity), false);
                int color = Color.ofARGB(Math.round(alpha * 255.0F), 255, 242, 162).argbInt();
                // Reuse the already-posed bones without advancing GeckoLib's animation controller!
                super.actuallyRender(poseStack, entity, model, type, bufferSource, bufferSource.getBuffer(type), true,
                        partialTick, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
            } finally {
                poseStack.popPose();
                this.overrideYaw = prevYaw;
                this.renderingAfterimage = false;
            }
        }
    }

    @Override
    public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer,
                                  int packedLight, int packedOverlay, int colour) {
        super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, colour);
        if (!this.renderingAfterimage && "lance".equals(bone.getName()) && !bone.getCubes().isEmpty()) {
            Matrix4f boneToLocal = new Matrix4f(this.inverseRenderOrigin).mul(poseStack.last().pose());
            this.lanceTip = RemasteredValkyrieQueenRenderer.extractQuadCentroid(
                    bone.getCubes().getLast(), Direction.UP, boneToLocal);
        }
    }

    @Override
    public Color getRenderColor(ValkyrieSeraphCloneEntity animatable, float partialTick, int packedLight) {
        int a = Mth.clamp((int) (animatable.getPhantomAlpha() * 255.0F), 0, 255);
        return Color.ofARGB(a, 255, 232, 118);
    }

    @Override
    public RenderType getRenderType(ValkyrieSeraphCloneEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }
}

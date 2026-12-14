package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.client.model.RemasteredValkyrieQueenModel;
import net.xuwu.aetherreforged.client.vfx.BossStunVfxRenderer;
import net.xuwu.aetherreforged.client.vfx.ValkyrieVfxRenderer;
import net.xuwu.aetherreforged.combat.BossAction;
import net.xuwu.aetherreforged.entity.valkyrie.RemasteredValkyrieQueenEntity;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.cache.texture.AutoGlowingTexture;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.core.object.Color;

import java.util.List;

/**
 * Renderer for the Redesigned Valkyrie Queen:
 * - Translucent yellow-white afterimages during lance_charge thrust, aetherial_dive plunge, and honor_counter (whimravager style).
 * - Exact animated lance-tip & crossguard bone tracking for yellow-white spear charge VFX and Saber Excalibur skyward light pillar.
 * - Front Honor Guard golden aegis barrier arc & height-adjusted kneeling stun halo.
 */
public class RemasteredValkyrieQueenRenderer extends GeoEntityRenderer<RemasteredValkyrieQueenEntity> {
    private static final float SHADOW_RADIUS = 0.95F;
    private static final float FLASH_SPREAD = 1.72F;
    private static final float DEPARTURE_LINGER = 4.0F;

    private float bodyOpacity = 1.0F;
    @Nullable
    private Float renderYaw;
    private boolean renderingAfterimage;
    private Vec3 modelOrigin = Vec3.ZERO;

    private final Matrix4f invRootPose = new Matrix4f();
    @Nullable
    private Vec3 capturedLanceTip;
    @Nullable
    private Vec3 capturedLanceGuard;

    public RemasteredValkyrieQueenRenderer(EntityRendererProvider.Context context) {
        super(context, new RemasteredValkyrieQueenModel());
        this.shadowRadius = SHADOW_RADIUS;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
            @Override
            protected RenderType getRenderType(RemasteredValkyrieQueenEntity entity) {
                // AutoGlowingGeoLayer uses the renderer's ARGB color for its emissive pass.
                if (bodyOpacity < 1.0F && !entity.isInvisible()) {
                    ResourceLocation glow = new ResourceLocation(this.getTextureResource(entity).toString().replace(".png", "_glowmask.png"));
                    return RenderType.entityTranslucentEmissive(glow, false);
                }
                return super.getRenderType(entity);
            }
        });
    }

    @Override
    public boolean shouldRender(RemasteredValkyrieQueenEntity entity, Frustum frustum,
                                double cameraX, double cameraY, double cameraZ) {
        if (super.shouldRender(entity, frustum, cameraX, cameraY, cameraZ)) {
            return true;
        }
        var flash = entity.getFlashStep();
        if (flash == null || (flash.arrival() != null && entity.getFlashStepAge(0.0F) >= DEPARTURE_LINGER)) {
            return false;
        }
        Vec3 oldPosition = flash.departure();
        Vec3 offset = oldPosition.subtract(entity.position());
        AABB echoBounds = entity.getBoundingBoxForCulling().move(offset).inflate(2.0, 1.0, 2.0);
        return oldPosition.distanceToSqr(cameraX, cameraY, cameraZ) < 96.0 * 96.0 && frustum.isVisible(echoBounds);
    }

    @Override
    public void render(RemasteredValkyrieQueenEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        Vec3 interpolated = interpolatedPosition(entity, partialTick);
        this.bodyOpacity = deathOpacity(entity, partialTick);
        this.capturedLanceTip = null;
        this.capturedLanceGuard = null;
        this.modelOrigin = interpolated;
        var flash = entity.getFlashStep();
        if (flash != null) {
            float age = entity.getFlashStepAge(partialTick);
            if (flash.arrival() != null) {
                this.modelOrigin = flash.arrival();
                this.renderYaw = flash.arrivalYaw();
                this.bodyOpacity = Mth.lerp(smooth(age / RemasteredValkyrieQueenEntity.FLASH_ARRIVAL_TICKS), 0.12F, 1.0F);
            } else {
                this.modelOrigin = flash.departure();
                this.renderYaw = flash.departureYaw();
                this.bodyOpacity = 1.0F - smooth(age / RemasteredValkyrieQueenEntity.FLASH_DEPARTURE_TICKS);
            }
        }
        this.shadowRadius = SHADOW_RADIUS * this.bodyOpacity;
        this.shadowStrength = this.bodyOpacity;

        poseStack.pushPose();
        try {
            Vec3 offset = this.modelOrigin.subtract(interpolated);
            poseStack.translate(offset.x, offset.y, offset.z);
            this.invRootPose.set(poseStack.last().pose()).invert();
            super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        } finally {
            poseStack.popPose();
            this.renderYaw = null;
        }
        if (entity.isDeadOrDying() || flash != null) {
            return;
        }
        if (this.capturedLanceTip != null) {
            ValkyrieVfxRenderer.updateLanceTip(entity.getId(), this.modelOrigin.add(this.capturedLanceTip));
        }
        if (this.capturedLanceGuard != null) {
            ValkyrieVfxRenderer.updateLanceGuardOffset(entity.getId(), this.capturedLanceGuard);
        }

        float time = entity.tickCount + partialTick;
        String actionId = entity.getActiveActionId();
        BossAction.ActionStage stage = entity.getActiveActionStage();
        float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);

        if ("honor_guard".equals(actionId) && stage == BossAction.ActionStage.ACTIVE) {
            ValkyrieVfxRenderer.renderHonorGuardVfx(poseStack, bufferSource, bodyYaw, time);
        }

        float stunHeight = entity.isStaggered() ? 2.85F : 3.95F;
        BossStunVfxRenderer.renderStunHalo(entity, partialTick, poseStack, bufferSource, stunHeight, 0.72F);
    }

    static Vec3 interpolatedPosition(Entity entity, float partialTick) {
        return new Vec3(Mth.lerp(partialTick, entity.xOld, entity.getX()),
                Mth.lerp(partialTick, entity.yOld, entity.getY()), Mth.lerp(partialTick, entity.zOld, entity.getZ()));
    }

    private static float deathOpacity(RemasteredValkyrieQueenEntity entity, float partialTick) {
        if (entity.deathTime <= RemasteredValkyrieQueenEntity.DEATH_FADE_START) {
            return 1.0F;
        }
        int fadeLength = RemasteredValkyrieQueenEntity.DEATH_TICKS - 1 - RemasteredValkyrieQueenEntity.DEATH_FADE_START;
        return 1.0F - smooth((entity.deathTime + partialTick - RemasteredValkyrieQueenEntity.DEATH_FADE_START)
                / fadeLength);
    }

    private static float smooth(float value) {
        float t = Mth.clamp(value, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    @Override
    public void actuallyRender(PoseStack poseStack, RemasteredValkyrieQueenEntity entity, BakedGeoModel model,
                               RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                               boolean isReRender, float partialTick, int packedLight, int packedOverlay, float red, float green, float blue, float opacity) {
        super.actuallyRender(poseStack, entity, model, renderType, bufferSource,
                buffer, isReRender, partialTick, packedLight, packedOverlay, red, green, blue, opacity);
        if (isReRender || entity.isDeadOrDying()) {
            return;
        }

        var flash = entity.getFlashStep();
        if (flash == null) {
            for (var echo : entity.getAfterimages()) {
                renderAfterimage(poseStack, entity, model, bufferSource, partialTick,
                        new Vec3(echo.x(), echo.y(), echo.z()), echo.yBodyRot(), echo.alpha(partialTick));
            }
            return;
        }

        float age = entity.getFlashStepAge(partialTick);
        if (flash.arrival() == null) {
            float split = smooth(age / RemasteredValkyrieQueenEntity.FLASH_DEPARTURE_TICKS);
            renderFlashPair(poseStack, entity, model, bufferSource, partialTick,
                    flash.departure(), flash.departureYaw(), FLASH_SPREAD * split, 0.62F * split);
        } else {
            float converge = 1.0F - smooth(age / RemasteredValkyrieQueenEntity.FLASH_ARRIVAL_TICKS);
            renderFlashPair(poseStack, entity, model, bufferSource, partialTick,
                    flash.arrival(), flash.arrivalYaw(), FLASH_SPREAD * converge, 0.62F * converge);
            float linger = Mth.clamp(age / DEPARTURE_LINGER, 0.0F, 1.0F);
            renderFlashPair(poseStack, entity, model, bufferSource, partialTick,
                    flash.departure(), flash.departureYaw(), FLASH_SPREAD + 0.36F * linger,
                    0.62F * (1.0F - linger) * (1.0F - linger));
        }
    }

    private void renderFlashPair(PoseStack poseStack, RemasteredValkyrieQueenEntity entity, BakedGeoModel model,
                                 MultiBufferSource buffers, float partialTick, Vec3 center, float yaw,
                                 float spread, float alpha) {
        double radians = Math.toRadians(yaw);
        Vec3 lateral = new Vec3(Math.cos(radians) * spread, 0.0, Math.sin(radians) * spread);
        renderAfterimage(poseStack, entity, model, buffers, partialTick, center.add(lateral), yaw, alpha);
        renderAfterimage(poseStack, entity, model, buffers, partialTick, center.subtract(lateral), yaw, alpha);
    }

    private void renderAfterimage(PoseStack poseStack, RemasteredValkyrieQueenEntity entity, BakedGeoModel model,
                                  MultiBufferSource buffers, float partialTick, Vec3 position, float yaw, float alpha) {
        if (alpha <= 0.03F) {
            return;
        }
        Float previousYaw = this.renderYaw;
        this.renderYaw = yaw;
        this.renderingAfterimage = true;
        poseStack.pushPose();
        try {
            Vec3 offset = position.subtract(this.modelOrigin);
            poseStack.translate(offset.x, offset.y, offset.z);
            RenderType type = RenderType.entityTranslucent(this.getTextureLocation(entity), false);

            // The main pass has already posed the bones. Reuse that pose without advancing the controller.
            super.actuallyRender(poseStack, entity, model, type, buffers, buffers.getBuffer(type), true,
                    partialTick, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1F, 242F / 255, 162F / 255, alpha);
        } finally {
            poseStack.popPose();
            this.renderYaw = previousYaw;
            this.renderingAfterimage = false;
        }
    }

    @Override
    protected void applyRotations(RemasteredValkyrieQueenEntity entity, PoseStack poseStack, float ageInTicks,
                                  float rotationYaw, float partialTick) {
        // Aim uses entity yaw. The walking body controller can lag it during fast target changes.
        String action = entity.getActiveActionId();
        if (("lance_charge".equals(action) || "twin_seraph_cross".equals(action))
                && entity.getActiveActionStage() != BossAction.ActionStage.RECOVERY) {
            rotationYaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
        }
        super.applyRotations(entity, poseStack, ageInTicks, this.renderYaw != null ? this.renderYaw : rotationYaw,
                partialTick);
    }

    @Override
    protected float getDeathMaxRotation(RemasteredValkyrieQueenEntity entity) {
        return 0.0F;
    }

    @Override
    public int getPackedOverlay(RemasteredValkyrieQueenEntity entity, float u, float partialTick) {
        return entity.isDeadOrDying() ? OverlayTexture.NO_OVERLAY : super.getPackedOverlay(entity, u, partialTick);
    }

    @Override
    public boolean shouldShowName(RemasteredValkyrieQueenEntity entity) {
        return !entity.isDeadOrDying() && super.shouldShowName(entity);
    }

    // The projectile draws this same bone in its own coordinate system. Do not overwrite hand VFX sockets.
    void renderDetachedLance(PoseStack pose, GeoBone lance, VertexConsumer buffer) {
        super.renderCubesOfBone(pose, lance, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1F, 1F, 1F, 1F);
    }

    @Override
    public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer,
                                  int packedLight, int packedOverlay, float red, float green, float blue, float opacity) {
        // Keep the main animation pass alive for flash-step afterimages.
        // A null consumer is not a supported way to hide bones in GeckoLib.
        if (buffer == null || (!this.renderingAfterimage && this.bodyOpacity <= 0.0F)) return;
        // Hide her held lance while she physically threw it into the arena during Skill 2 (spear_boomerang)!
        if ("lance".equals(bone.getName()) && this.animatable != null && this.animatable.isLanceThrown()) {
            return;
        }
        super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, red, green, blue, opacity);
        if (!this.renderingAfterimage && "lance".equals(bone.getName()) && !bone.getCubes().isEmpty()) {
            List<GeoCube> cubes = bone.getCubes();
            Matrix4f boneToLocal = new Matrix4f(this.invRootPose).mul(poseStack.last().pose());

            // Last cube is the tapered spear blade tip -> grab exact UP quad centroid!
            this.capturedLanceTip = extractQuadCentroid(cubes.get(cubes.size() - 1), Direction.UP, boneToLocal);
            // The lower gold collar is the origin of the charged light blade.
            GeoCube guardCube = cubes.size() > 4 ? cubes.get(4) : cubes.get(0);
            this.capturedLanceGuard = extractQuadCentroid(guardCube, Direction.DOWN, boneToLocal);
        }
    }

    @Nullable
    static Vec3 extractQuadCentroid(GeoCube cube, Direction dir, Matrix4f boneToLocal) {
        for (GeoQuad quad : cube.quads()) {
            if (quad != null && quad.direction() == dir && quad.vertices().length > 0) {
                float sx = 0.0F, sy = 0.0F, sz = 0.0F;
                for (GeoVertex v : quad.vertices()) {
                    Vector3f p = v.position();
                    sx += p.x;
                    sy += p.y;
                    sz += p.z;
                }
                float inv = 1.0F / quad.vertices().length;
                Vector4f out = new Vector4f(sx * inv, sy * inv, sz * inv, 1.0F).mul(boneToLocal);
                return new Vec3(out.x, out.y, out.z);
            }
        }
        return null;
    }

    @Override
    public void applyRenderLayers(PoseStack poseStack, RemasteredValkyrieQueenEntity animatable, BakedGeoModel model,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  float partialTick, int packedLight, int packedOverlay) {
        if (this.bodyOpacity > 0.0F) {
            super.applyRenderLayers(poseStack, animatable, model, renderType, bufferSource, buffer,
                    partialTick, packedLight, packedOverlay);
        }
    }

    @Override
    public Color getRenderColor(RemasteredValkyrieQueenEntity animatable, float partialTick, int packedLight) {
        if (this.bodyOpacity < 1.0F) {
            return Color.ofRGBA(255, 255, 255, Math.round(this.bodyOpacity * 255.0F));
        }
        return super.getRenderColor(animatable, partialTick, packedLight);
    }

    @Override
    public RenderType getRenderType(RemasteredValkyrieQueenEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        if (this.bodyOpacity < 1.0F) {
            return RenderType.entityTranslucent(texture);
        }
        return RenderType.entityCutoutNoCull(texture);
    }
}

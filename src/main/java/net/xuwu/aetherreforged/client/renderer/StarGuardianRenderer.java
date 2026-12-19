package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.client.model.StarGuardianModel;
import net.xuwu.aetherreforged.client.vfx.GuardianSpellVfx;
import net.xuwu.aetherreforged.client.vfx.GuardianStateVfx;
import net.xuwu.aetherreforged.client.vfx.LunarShaderCompat;
import net.xuwu.aetherreforged.entity.lunar.GuardianSkill;
import net.xuwu.aetherreforged.entity.lunar.StarGuardian;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.texture.AutoGlowingTexture;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public final class StarGuardianRenderer extends GeoEntityRenderer<StarGuardian> {
    private final Matrix4f inversePose = new Matrix4f();
    private boolean captureTip;
    private Vec3 tip;

    public StarGuardianRenderer(EntityRendererProvider.Context context) {
        super(context, new StarGuardianModel());
        addRenderLayer(new AutoGlowingGeoLayer<>(this) {
            @Override
            protected RenderType getRenderType(StarGuardian guard, @Nullable MultiBufferSource buffers) {
                // GeckoLib cuts the mask out of the base texture. Restore those pixels as
                // ordinary opaque geometry in the shadow map, without the emissive pass.
                if (LunarShaderCompat.isRenderingShadowPass()) {
                    return guard.isInvisible() ? null : RenderType.entityCutoutNoCull(
                            AutoGlowingTexture.getEmissiveResource(getTextureResource(guard)));
                }
                return super.getRenderType(guard, buffers);
            }
        });
    }

    @Override
    public boolean shouldRender(StarGuardian guard, Frustum frustum, double x, double y, double z) {
        if (super.shouldRender(guard, frustum, x, y, z)) return true;
        if (!guard.shouldRender(x, y, z)) return false;
        // The caster can be behind the camera while its marked floor or beams remain in view.
        return frustum.isVisible(GuardianSpellVfx.bounds(guard));
    }

    @Override
    public void render(StarGuardian guard, float yaw, float partial, PoseStack poses,
                       MultiBufferSource buffers, int light) {
        shadowRadius = guard.sentinel() ? 1.15F : guard.mage() ? 0.42F : 0.51F;
        boolean effects = guard.isAlive() && !guard.isInvisible() && !LunarShaderCompat.isRenderingShadowPass();
        captureTip = effects;
        tip = null;
        if (captureTip) inversePose.set(poses.last().pose()).invert();
        try {
            super.render(guard, yaw, partial, poses, buffers, light);
            if (effects) {
                GuardianSpellVfx.render(guard, partial, poses, tip);
                if (guard.skill() == GuardianSkill.NONE && tip != null) {
                    GuardianStateVfx.idle(guard, poses.last().pose(), partial, tip);
                }
            }
        } finally {
            // One GeoEntityRenderer instance serves every slot and the reflected view.
            captureTip = false;
            tip = null;
        }
    }

    @Override
    public void renderCubesOfBone(PoseStack poses, GeoBone bone, VertexConsumer vertices,
                                  int light, int overlay, int color) {
        if (captureTip && tip == null && "weapon_tip".equals(bone.getName())) {
            // At this point GeckoLib has already translated back from the animated pivot.
            Vector3f pivot = new Vector3f(bone.getPivotX(), bone.getPivotY(), bone.getPivotZ()).div(16.0F);
            tip = new Vec3(new Matrix4f(inversePose).mul(poses.last().pose()).transformPosition(pivot));
        }
        super.renderCubesOfBone(poses, bone, vertices, light, overlay, color);
    }

    @Override
    protected void applyRotations(StarGuardian guard, PoseStack poses, float age, float yaw, float partial, float scale) {
        // Vanilla body yaw follows lateral motion during a sidestep. Keep the blade on the
        // locked bearing and blend back to locomotion only after the active frames.
        GuardianSkill skill = guard.skill();
        if (skill != GuardianSkill.NONE && guard.isAlive()) {
            Vec3 forward = guard.forward();
            float t = guard.skillAge(partial);
            float lock = Mth.clamp(Math.min(t, skill.duration() - t) / 3, 0, 1);
            yaw = Mth.rotLerp(lock, yaw, (float) Math.atan2(-forward.x, forward.z) * Mth.RAD_TO_DEG);
        }
        super.applyRotations(guard, poses, age, yaw, partial, scale);
    }

    @Override
    protected float getDeathMaxRotation(StarGuardian guard) {
        // The authored death animation already collapses the skeleton.
        return 0;
    }
}

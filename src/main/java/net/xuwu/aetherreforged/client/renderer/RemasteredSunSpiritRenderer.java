package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.client.vfx.SolarVoxelFx;
import net.xuwu.aetherreforged.combat.BossAction;
import net.xuwu.aetherreforged.combat.CombatGeometry;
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
        Vec3 offset = entity.beamOffset(partialTick);
        if (offset.lengthSqr() > 0) {
            Vec3 start = new Vec3(0, RemasteredSunSpiritEntity.BEAM_HEIGHT, 0);
            boolean active = entity.getActiveActionStage() == BossAction.ActionStage.ACTIVE;
            float coreW = active ? 0.58F : 0.30F;
            VoxelLight.drawBox(light, poseStack.last().pose(),
                    -coreW, (float) RemasteredSunSpiritEntity.BEAM_HEIGHT - coreW, -coreW,
                    coreW, (float) RemasteredSunSpiritEntity.BEAM_HEIGHT + coreW, coreW,
                    1.0F, 0.94F, 0.62F, active ? 0.96F : 0.72F);
            SolarVoxelFx.ray(light, poseStack.last().pose(), start, start.add(offset),
                    active ? .52F : .18F, 1, .82F, .26F, active ? .94F : .60F);
        }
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
    public boolean shouldRender(RemasteredSunSpiritEntity entity, Frustum frustum, double x, double y, double z) {
        if (super.shouldRender(entity, frustum, x, y, z)) return true;
        Vec3 offset = entity.beamOffset(1);
        if (offset.lengthSqr() == 0) return false;
        Vec3 start = entity.position().add(0, RemasteredSunSpiritEntity.BEAM_HEIGHT, 0);
        return frustum.isVisible(new AABB(start, start.add(offset)).inflate(.7));
    }

    @Override
    protected void applyRotations(RemasteredSunSpiritEntity entity, PoseStack pose, float age,
                                  float yaw, float partial, float scale) {
        Vec3 offset = entity.beamOffset(partial);
        boolean aiming = offset.lengthSqr() > 0 && entity.isAlive();
        var aim = aiming ? CombatGeometry.aimRay(Vec3.ZERO, offset) : null;
        super.applyRotations(entity, pose, age, aiming ? aim.yaw() : yaw, partial, scale);
        if (aiming) {
            // GeckoLib faces local -Z after yaw. Pivot around the chest emitter.
            pose.translate(0, RemasteredSunSpiritEntity.BEAM_HEIGHT, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-aim.pitch()));
            pose.translate(0, -RemasteredSunSpiritEntity.BEAM_HEIGHT, 0);
        }
    }

    @Override
    public RenderType getRenderType(RemasteredSunSpiritEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(texture);
    }
}

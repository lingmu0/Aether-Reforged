package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.client.model.ValkyrieGuardModel;
import net.xuwu.aetherreforged.client.vfx.ValkyrieVfxRenderer;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity.Attack;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public final class ValkyrieGuardRenderer extends GeoEntityRenderer<ValkyrieGuardEntity> {
    private final Matrix4f inversePose = new Matrix4f();
    private Vec3 tip;
    private boolean trackTip;

    public ValkyrieGuardRenderer(EntityRendererProvider.Context context) {
        super(context, new ValkyrieGuardModel());
        this.shadowRadius = 0.43F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public boolean shouldRender(ValkyrieGuardEntity guard, Frustum frustum, double x, double y, double z) {
        if (super.shouldRender(guard, frustum, x, y, z)) return true;
        if (!guard.shouldRender(x, y, z)) return false;
        var bounds = guard.getBoundingBoxForCulling();
        var blink = guard.blink();
        if (blink != null && guard.attackAge(0) < 11) {
            bounds = bounds.expandTowards(blink.from().subtract(guard.position()));
        }
        double pad = guard.attack() == Attack.NONE ? 1.65 : 3.2;
        return frustum.isVisible(bounds.inflate(pad, guard.attack() == Attack.DAWN_DIVE ? 4 : 1.6, pad));
    }

    @Override
    public void render(ValkyrieGuardEntity guard, float yaw, float partial, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        this.trackTip = guard.attack() == Attack.SPEAR_LUNGE || guard.attack() == Attack.RADIANT_ORBS
                || guard.attack() == Attack.HEAVEN_JAVELIN;
        this.tip = null;
        if (this.trackTip) this.inversePose.set(pose.last().pose()).invert();
        super.render(guard, yaw, partial, pose, buffers, light);
        if (!guard.isAlive() || guard.isInvisible()) return;
        switch (guard.attack()) {
            case SPEAR_LUNGE, RADIANT_ORBS, HEAVEN_JAVELIN, WHIRLWIND_SPIN, AEGIS_BRACE, DAWN_DIVE, FLANK_BLINK_SLASH -> {
                Vec3 fallback = Vec3.directionFromRotation(0, guard.attackYaw()).scale(1.7).add(0, 1.22, 0);
                ValkyrieVfxRenderer.renderGuard(guard, pose, buffers, partial, this.tip != null ? this.tip : fallback);
            }
            default -> { }
        }
    }

    @Override
    public void renderCubesOfBone(PoseStack pose, GeoBone bone, VertexConsumer vertices,
                                  int light, int overlay, float red, float green, float blue, float opacity) {
        super.renderCubesOfBone(pose, bone, vertices, light, overlay, red, green, blue, opacity);
        if (this.trackTip && this.tip == null && "lance".equals(bone.getName()) && !bone.getCubes().isEmpty()) {
            // Blade points along -Z in bind pose. The terminal cube is the narrow point.
            this.tip = RemasteredValkyrieQueenRenderer.extractQuadCentroid(bone.getCubes().get(bone.getCubes().size() - 1), Direction.NORTH,
                    new Matrix4f(this.inversePose).mul(pose.last().pose()));
        }
    }

    @Override
    protected void applyRotations(ValkyrieGuardEntity guard, PoseStack pose, float age,
                                  float yaw, float partial) {
        float facing = guard.attack() == Attack.NONE ? yaw : guard.attackYaw();
        super.applyRotations(guard, pose, age, facing, partial);
    }

    @Override
    public boolean shouldShowName(ValkyrieGuardEntity guard) {
        if (guard.isDeadOrDying()) {
            return false;
        }
        var player = Minecraft.getInstance().player;
        return super.shouldShowName(guard) || Minecraft.renderNames() && player != null
                && this.entityRenderDispatcher.crosshairPickEntity == guard
                && this.entityRenderDispatcher.distanceToSqr(guard) <= 144.0
                && guard.getTeam() == null && !guard.isInvisibleTo(player) && !guard.isVehicle();
    }

    @Override
    protected float getDeathMaxRotation(ValkyrieGuardEntity guard) {
        return 0.0F;
    }
}

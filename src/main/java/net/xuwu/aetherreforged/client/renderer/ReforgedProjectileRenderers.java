package net.xuwu.aetherreforged.client.renderer;

import com.aetherteam.aether.block.AetherBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.entity.slider.SliderStonePlateEntity;
import net.xuwu.aetherreforged.entity.sunspirit.FrostSundialCrystalEntity;
import net.xuwu.aetherreforged.entity.sunspirit.SunMeteorEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieFeatherBladeEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieHeavenSpearEntity;
import net.xuwu.aetherreforged.client.vfx.VoxelLight;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieThunderOrbEntity;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * Crisp 3D geometric / block-based renderers for all remastered boss projectiles and arena Frost Sundial Crystals.
 */
public final class ReforgedProjectileRenderers {
    private ReforgedProjectileRenderers() {}

    public static class SliderPlateRenderer extends EntityRenderer<SliderStonePlateEntity> {
        public SliderPlateRenderer(EntityRendererProvider.Context ctx) {
            super(ctx);
        }

        @Override
        public void render(SliderStonePlateEntity entity, float yaw, float partialTick, PoseStack pose,
                           MultiBufferSource buffer, int packedLight) {
            pose.pushPose();
            pose.translate(0.0, 0.35, 0.0);
            pose.mulPose(Axis.YP.rotationDegrees((entity.tickCount + partialTick) * 26.0F));
            pose.scale(0.85F, 0.25F, 0.85F);
            pose.translate(-0.5, -0.5, -0.5);
            BlockState block = entity.isCritical()
                    ? AetherBlocks.HELLFIRE_STONE.get().defaultBlockState()
                    : AetherBlocks.SENTRY_STONE.get().defaultBlockState();
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                    block, pose, buffer, 0xF000F0, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(SliderStonePlateEntity entity) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }

    public static class GlowingOrbRenderer<T extends Entity> extends EntityRenderer<T> {
        private final float scale;
        private final float r, g, b;
        private final float r2, g2, b2;

        public GlowingOrbRenderer(EntityRendererProvider.Context ctx, float scale,
                                  float r, float g, float b, float r2, float g2, float b2) {
            super(ctx);
            this.scale = scale;
            this.r = r;
            this.g = g;
            this.b = b;
            this.r2 = r2;
            this.g2 = g2;
            this.b2 = b2;
        }

        @Override
        public void render(T entity, float yaw, float partialTick, PoseStack pose,
                           MultiBufferSource buffer, int packedLight) {
            boolean alt = false;
            if (entity instanceof ValkyrieThunderOrbEntity orb) alt = orb.isDeflected();
            else if (entity instanceof FrostSundialCrystalEntity crystal) {
                if (!crystal.isCharged()) {
                    return;
                }
                alt = true;
            }
            float cr = alt ? r2 : r;
            float cg = alt ? g2 : g;
            float cb = alt ? b2 : b;
            boolean isThunderOrb = entity instanceof ValkyrieThunderOrbEntity;
            float spin = (entity.tickCount + partialTick) * (isThunderOrb ? 18.0F : 9.0F);
            float bob = isThunderOrb
                    ? (float) Math.sin((entity.tickCount + partialTick) * 0.35) * 0.03F
                    : (float) Math.sin((entity.tickCount + partialTick) * 0.2) * 0.14F;
            double yOff = isThunderOrb ? (entity.getBbHeight() * 0.5 + bob) : (scale + 0.25 + bob);

            pose.pushPose();
            pose.translate(0.0, yOff, 0.0);
            pose.mulPose(Axis.YP.rotationDegrees(spin));
            pose.mulPose(Axis.XP.rotationDegrees(spin * 0.7F));
            VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
            if (entity instanceof ValkyrieThunderOrbEntity orb && orb.isGuardShot()) {
                Matrix4f m = pose.last().pose();
                float w = scale * .78F, core = w * .59F;
                VoxelLight.drawBox(vc, m, -w, -w, -w, w, w, w, cr, cg, cb, .71F);
                VoxelLight.drawBox(vc, m, -core, -core, -core, core, core, core, 1, 1, .84F, .99F);
                pose.popPose();
                // Keep the trail in the flight direction, independent of the spinning core.
                pose.pushPose();
                pose.translate(0, yOff, 0);
                var v = entity.getDeltaMovement();
                for (int i = 1; i <= 3; i++) {
                    pose.translate(-v.x * .72, -v.y * .72, -v.z * .72);
                    core *= .72F;
                    VoxelLight.drawBox(vc, pose.last().pose(), -core, -core, -core, core, core, core, cr, cg, cb, .8F - .14F * i);
                }
            } else {
                drawGlowingOctaBox(vc, pose.last().pose(), scale, cr, cg, cb, 0.85F);
                drawGlowingOctaBox(vc, pose.last().pose(), scale * 0.58F, 1.0F, 1.0F, 1.0F, 0.95F);
            }
            pose.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(T entity) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }

    public static class FeatherBladeRenderer extends EntityRenderer<ValkyrieFeatherBladeEntity> {
        private static final ResourceLocation FEATHER_TEX =
                new ResourceLocation(AetherReforged.MOD_ID, "textures/entity/valkyrie_feather_blade.png");

        public FeatherBladeRenderer(EntityRendererProvider.Context ctx) {
            super(ctx);
        }

        @Override
        public void render(ValkyrieFeatherBladeEntity entity, float yaw, float partialTick, PoseStack pose,
                           MultiBufferSource buffer, int packedLight) {
            pose.pushPose();
            pose.translate(0.0, 0.16, 0.0);
            pose.mulPose(Axis.YP.rotationDegrees(entity.getYRot()));
            pose.mulPose(Axis.XP.rotationDegrees(-entity.getXRot()));
            pose.mulPose(Axis.ZP.rotationDegrees(45.0F));

            if (entity.isGuardShot()) {
                VertexConsumer light = buffer.getBuffer(RenderType.lightning());
                Matrix4f m = pose.last().pose();
                VoxelLight.drawBox(light, m, -.055F, -.056F, -.62F, .055F, .056F, .62F, 1, .96F, .77F, 1);
                for (int i = 0; i < 3; i++) {
                    float w = .27F - .072F * i, z = -.40F + .29F * i;
                    VoxelLight.drawBox(light, m, -w, -.038F, z, w, .038F, z + .25F, 1, .76F, .18F, .84F);
                }
                VoxelLight.drawBox(light, m, -.04F, -.04F, -1.12F, .04F, .04F, -.67F, 1, .76F, .18F, .45F);
                pose.popPose();
                return;
            }

            float zTip = 0.62F;
            float zTail = -0.62F;
            float halfW = 0.40F;

            VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(FEATHER_TEX));
            PoseStack.Pose entry = pose.last();
            Matrix4f m = entry.pose();

            // Crossed Plane 1 (Horizontal textured radiant feather vane: tip at +Z [v=0], quill at -Z [v=1])
            vc.vertex(m, -halfW, 0.0F, zTip).color(255, 255, 255, 255).uv(0.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(entry.normal(), 0.0F, 1.0F, 0.0F).endVertex();
            vc.vertex(m, halfW, 0.0F, zTip).color(255, 255, 255, 255).uv(1.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(entry.normal(), 0.0F, 1.0F, 0.0F).endVertex();
            vc.vertex(m, halfW, 0.0F, zTail).color(255, 255, 255, 255).uv(1.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(entry.normal(), 0.0F, 1.0F, 0.0F).endVertex();
            vc.vertex(m, -halfW, 0.0F, zTail).color(255, 255, 255, 255).uv(0.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(entry.normal(), 0.0F, 1.0F, 0.0F).endVertex();

            // Crossed Plane 2 (Vertical perpendicular textured feather vane for full 3D visibility)
            vc.vertex(m, 0.0F, -halfW, zTip).color(255, 255, 255, 255).uv(0.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(entry.normal(), 1.0F, 0.0F, 0.0F).endVertex();
            vc.vertex(m, 0.0F, halfW, zTip).color(255, 255, 255, 255).uv(1.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(entry.normal(), 1.0F, 0.0F, 0.0F).endVertex();
            vc.vertex(m, 0.0F, halfW, zTail).color(255, 255, 255, 255).uv(1.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(entry.normal(), 1.0F, 0.0F, 0.0F).endVertex();
            vc.vertex(m, 0.0F, -halfW, zTail).color(255, 255, 255, 255).uv(0.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(entry.normal(), 1.0F, 0.0F, 0.0F).endVertex();

            pose.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(ValkyrieFeatherBladeEntity entity) {
            return FEATHER_TEX;
        }
    }

    public static class HeavenSpearRenderer extends EntityRenderer<ValkyrieHeavenSpearEntity> {
        public HeavenSpearRenderer(EntityRendererProvider.Context ctx) {
            super(ctx);
        }

        @Override
        public void render(ValkyrieHeavenSpearEntity entity, float yaw, float partialTick, PoseStack pose,
                           MultiBufferSource buffer, int packedLight) {
            pose.pushPose();
            VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
            if (entity.isThrown()) {
                var direction = entity.getDeltaMovement().normalize();
                if (direction.lengthSqr() > 0) {
                    pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, (float) direction.x, (float) direction.y, (float) direction.z));
                }
                this.drawJavelin(vc, pose, Math.min(4.8F, 1.7F * (entity.getAge() + partialTick)));
            } else {
                float progress = Math.min(22.0F, entity.getAge() + partialTick) / 22.0F;
                pose.translate(0.0, 14.0F * (1.0F - progress * progress), 0.0);
                drawGlowingVerticalSpire(vc, pose.last().pose(), 0.24F, 4.2F, 0.72F, 0.94F, 1.0F, 0.92F);
            }
            pose.popPose();
        }

        private void drawJavelin(VertexConsumer vc, PoseStack pose, float trailLength) {
            Matrix4f m = pose.last().pose();
            // Local +Y is the flight direction. The last step of the tip reaches the hit point.
            VoxelLight.drawBox(vc, m, -.056F, -2, -.056F, .056F, -.6F, .056F, 1, .78F, .21F, .96F);
            VoxelLight.drawBox(vc, m, -.24F, -.68F, -.09F, .24F, -.56F, .09F, 1, .76F, .17F, .92F);
            for (int i = 0; i < 3; i++) {
                float w = .055F + .044F * i, y = -.19F * i;
                VoxelLight.drawBox(vc, m, -w, y - .19F, -w, w, y, w, 1, .97F, .73F, 1);
            }
            for (int i = 0; i < 6; i++) {
                float w = .091F - .011F * i, y = -2 - i * trailLength / 6;
                VoxelLight.drawBox(vc, m, -w, y - trailLength / 8, -w, w, y, w, 1, .71F, .17F, .66F - i * .10F);
            }
        }

        @Override
        public boolean shouldRender(ValkyrieHeavenSpearEntity entity, Frustum camera, double camX, double camY, double camZ) {
            return entity.distanceToSqr(camX, camY, camZ) < 96.0 * 96.0;
        }

        @Override
        public ResourceLocation getTextureLocation(ValkyrieHeavenSpearEntity entity) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }

    public static class SunMeteorRenderer extends EntityRenderer<SunMeteorEntity> {
        public SunMeteorRenderer(EntityRendererProvider.Context ctx) {
            super(ctx);
        }

        @Override
        public void render(SunMeteorEntity entity, float yaw, float partialTick, PoseStack pose,
                           MultiBufferSource buffer, int packedLight) {
            int age = entity.getAge();
            if (age > 26) {
                return;
            }
            float t = Math.min(1.0F, (age + partialTick) / 24.0F);
            float y = Math.max(0.5F, 14.0F * (1.0F - t * t));
            pose.pushPose();
            pose.translate(0.0, y, 0.0);
            net.xuwu.aetherreforged.client.vfx.SolarVoxelFx.trail(buffer.getBuffer(RenderType.lightning()),
                    pose.last().pose(), new net.minecraft.world.phys.Vec3(0, -1, 0), .51F, false);
            pose.mulPose(Axis.YP.rotationDegrees((age + partialTick) * 14.0F));
            pose.mulPose(Axis.ZP.rotationDegrees((age + partialTick) * 11.0F));
            pose.scale(2.0F, 2.0F, 2.0F);
            pose.translate(-0.5, -0.5, -0.5);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                    Blocks.MAGMA_BLOCK.defaultBlockState(), pose, buffer, 0xF000F0, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }

        @Override
        public boolean shouldRender(SunMeteorEntity entity, Frustum camera, double camX, double camY, double camZ) {
            return entity.distanceToSqr(camX, camY, camZ) < 110.0 * 110.0;
        }

        @Override
        public ResourceLocation getTextureLocation(SunMeteorEntity entity) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }

    private static void drawGlowingOctaBox(VertexConsumer vc, Matrix4f m, float s, float r, float g, float b, float a) {
        // 6 faces of a radiant cube
        quad(vc, m, -s, -s, s, s, -s, s, s, s, s, -s, s, s, r, g, b, a);
        quad(vc, m, s, -s, -s, -s, -s, -s, -s, s, -s, s, s, -s, r, g, b, a);
        quad(vc, m, -s, -s, -s, -s, -s, s, -s, s, s, -s, s, -s, r, g, b, a);
        quad(vc, m, s, -s, s, s, -s, -s, s, s, -s, s, s, s, r, g, b, a);
        quad(vc, m, -s, s, s, s, s, s, s, s, -s, -s, s, -s, r, g, b, a);
        quad(vc, m, -s, -s, -s, s, -s, -s, s, -s, s, -s, -s, s, r, g, b, a);
    }

    private static void drawGlowingVerticalSpire(VertexConsumer vc, Matrix4f m, float w, float h, float r, float g, float b, float a) {
        quad(vc, m, -w, 0, w, w, 0, w, w, h, w, -w, h, w, r, g, b, a);
        quad(vc, m, w, 0, -w, -w, 0, -w, -w, h, -w, w, h, -w, r, g, b, a);
        quad(vc, m, -w, 0, -w, -w, 0, w, -w, h, w, -w, h, -w, r, g, b, a);
        quad(vc, m, w, 0, w, w, 0, -w, w, h, -w, w, h, w, r, g, b, a);
    }

    private static void quad(VertexConsumer vc, Matrix4f m,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             float r, float g, float b, float a) {
        vc.vertex(m, x0, y0, z0).color(r, g, b, a).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, a).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, a).endVertex();
        vc.vertex(m, x3, y3, z3).color(r, g, b, a).endVertex();
    }
}

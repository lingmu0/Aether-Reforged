package net.xuwu.aetherreforged.client.renderer;

import com.aetherteam.aether.client.renderer.AetherModelLayers;
import com.aetherteam.aether.client.renderer.entity.model.CrystalModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.xuwu.aetherreforged.entity.sunspirit.SunConstructEntity;

public class SunConstructRenderer extends EntityRenderer<SunConstructEntity> {
    private final CrystalModel<SunConstructEntity> crystal;

    public SunConstructRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
        this.crystal = new CrystalModel<>(context.bakeLayer(AetherModelLayers.CLOUD_CRYSTAL));
    }

    @Override
    public void render(SunConstructEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        float sx = entity.getLerpedSX(partialTick);
        float sy = entity.getLerpedSY(partialTick);
        float sz = entity.getLerpedSZ(partialTick);
        if (sx <= 0.001F || sy <= 0.001F || sz <= 0.001F) {
            return;
        }

        SunConstructEntity.Kind kind = entity.getKind();
        float yaw = entity.getLerpedYaw(partialTick);
        float pitch = entity.getLerpedPitch(partialTick);
        float roll = entity.getLerpedRoll(partialTick);

        poseStack.pushPose();

        if (kind == SunConstructEntity.Kind.FIREBALL || kind == SunConstructEntity.Kind.ICEBALL
                || kind == SunConstructEntity.Kind.ALTAR_FIREBALL) {
            // Legendary projectiles already use their center as the impact point.
            float size = kind == SunConstructEntity.Kind.ALTAR_FIREBALL ? 1.5F : 1.0F;
            poseStack.scale(size * sx, size * sy, size * sz);
            SunCrystalRenderer.renderCrystal(crystal, kind == SunConstructEntity.Kind.ICEBALL,
                    entity.tickCount + partialTick, poseStack, bufferSource);
            poseStack.popPose();
            return;
        }

        if (kind == SunConstructEntity.Kind.WARNING_LINE || kind == SunConstructEntity.Kind.YELLOW_RAY
                || kind == SunConstructEntity.Kind.BARRIER_24) {
            poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
            SolarAltarRenderer.wall(kind, poseStack, bufferSource, sx, sy, sz, entity.tickCount + partialTick);
            poseStack.popPose();
            return;
        }

        // Special vanilla fire-block rendering for ground flame waves & vertical fire pillars!
        if (kind == SunConstructEntity.Kind.FIRE_FLAME || kind == SunConstructEntity.Kind.Y_RAY_PILLAR) {
            poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
            poseStack.scale(sx, sy, sz);
            poseStack.translate(-0.5F, 0.0F, -0.5F);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                    Blocks.FIRE.defaultBlockState(), poseStack, bufferSource,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, RenderType.cutout());
            poseStack.popPose();
            return;
        }

        // Bobbing animation for Fire Ghosts
        if (kind == SunConstructEntity.Kind.FIREGHOST) {
            float bob = Mth.sin((entity.tickCount + partialTick) * 0.21F) * 0.3F + 0.8F;
            poseStack.translate(0.0F, bob, 0.0F);
        } else if (kind == SunConstructEntity.Kind.STONEWALL_23) {
            poseStack.translate(0.0F, 3.7F, 0.0F);
        } else if (kind == SunConstructEntity.Kind.STONE_CONE_25) {
            poseStack.translate(0.0F, 10.0F, 0.0F);
        } else if (kind == SunConstructEntity.Kind.LAVA_LAKE) {
            poseStack.translate(0.0F, 7.0F, 0.0F);
        } else if (kind == SunConstructEntity.Kind.MAGICAL_CIRCLE_23) {
            poseStack.translate(0.0F, sy * 0.5F, 0.0F);
        } else if (kind == SunConstructEntity.Kind.Y_RAY_WARNING) {
            poseStack.translate(0.0F, 50.0F, 0.0F);
        }

        poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
        if (pitch != 0.0F) {
            poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        }
        if (roll != 0.0F) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
        }

        // Model-specific axis alignment matching BossRush item_display left_rotation!
        switch (kind) {
            case FIRE_RAY -> {
                if (entity.isForwardRay()) {
                    // fireray extends along +Y (8..24) -> rotate +90 around X to aim forward along +Z!
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                }
            }
            case LAVA_RAY -> {
                poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
            }
            case BLUE_RAY -> {
                // blue_ray extends [0..16] along +Z; center offset so scale extends forward from pillar top
                poseStack.translate(0.0F, 0.0F, sz * 0.5F);
            }
            case STONEWALL_29 -> {
                poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            }
            case SUN_ARROW, ICE_ARROW -> {
                // Match vanilla ItemDisplayRenderer: shift shaft back along -Z before scaling, then flip 180 deg around Y
                // so the model's -Z spearhead aligns with +Z flight/impact direction!
                if (!entity.isDeflected()) {
                    poseStack.translate(0.0F, 0.0F, -7.0F);
                }
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            }
            case SUN_TABLET, FIREGHOST -> {
                // Both BossRush models author their front face toward local -Z; vanilla ItemDisplayRenderer flips Y by 180 deg.
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            }
            case SHADOW_CLONE -> {
                // Only the scorching wheel is authored in YZ. Shadow variants 1/2 are already in XY.
                if (entity.getVisualState() == 0) {
                    poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F));
                }
            }
            default -> {}
        }

        poseStack.scale(sx, sy, sz);

        ModelResourceLocation model = selectModel(kind, entity.getVisualState());
        RenderType rt = isTranslucent(kind) ? SliderModels.translucentAtlas() : SliderModels.solidAtlas();
        int light = isFullbright(kind) ? LightTexture.FULL_BRIGHT : packedLight;
        SliderModels.renderCentered(model, poseStack, bufferSource, rt, light);
        if (kind == SunConstructEntity.Kind.SUN_ALTAR) {
            SolarAltarRenderer.emitters(poseStack, bufferSource, entity.getVisualState() == 1, entity.tickCount + partialTick);
        }

        poseStack.popPose();
    }

    private static ModelResourceLocation selectModel(SunConstructEntity.Kind kind, int state) {
        return switch (kind) {
            case FIRE_RAY -> SunModels.FIRERAY;
            case SHADOW_CLONE -> state == 0 ? SunModels.SCORCHING_SUN : SunModels.SHADOW_SUN;
            case SUN_ALTAR -> SunModels.SUN_ALTAR;
            case SUN_TABLET -> SunModels.SUN_STONE_TABLET;
            case ENERGY_BALL -> SliderModels.ENERGY_BALL;
            case Y_RAY_WARNING -> SliderModels.ENERGY_FLOOR_RED;
            case MAGICAL_CIRCLE_22 -> SunModels.MAGICAL_CIRCLE_22;
            case MAGICAL_CIRCLE_23 -> SunModels.MAGICAL_CIRCLE_23;
            case STONEWALL_23 -> SunModels.STONEWALL_23;
            case BLUE_RAY -> SunModels.BLUE_RAY;
            case MAGICAL_CIRCLE_25 -> SunModels.MAGICAL_CIRCLE_25;
            case STONE_CONE_25 -> SunModels.STONE_CONE_25;
            case SUN_ARROW -> SunModels.SUN_ARROW;
            case ICE_ARROW -> SunModels.ICE_ARROW;
            case FIREGHOST -> SunModels.FIREGHOST;
            case LAVA_LAKE -> SunModels.LAVA_LAKE;
            case LAVA_RAY -> SunModels.LAVA_RAY;
            case MAGICAL_CIRCLE_29 -> SunModels.MAGICAL_CIRCLE_29;
            case STONEWALL_29 -> switch (state % 3) {
                case 1 -> SunModels.STONEWALL_29_2;
                case 2 -> SunModels.STONEWALL_29_3;
                default -> SunModels.STONEWALL_29_1;
            };
            case FIREBALL, ICEBALL, ALTAR_FIREBALL, FIRE_FLAME, Y_RAY_PILLAR, WARNING_LINE, YELLOW_RAY, BARRIER_24 ->
                    throw new IllegalArgumentException("Special renderer required for " + kind);
        };
    }

    private static boolean isFullbright(SunConstructEntity.Kind kind) {
        return switch (kind) {
            case SUN_ALTAR, SUN_TABLET, STONEWALL_23, STONE_CONE_25, STONEWALL_29 -> false;
            default -> true;
        };
    }

    private static boolean isTranslucent(SunConstructEntity.Kind kind) {
        return switch (kind) {
            case FIRE_RAY, SHADOW_CLONE, BLUE_RAY,
                 Y_RAY_WARNING, MAGICAL_CIRCLE_22, MAGICAL_CIRCLE_23,
                 MAGICAL_CIRCLE_25, MAGICAL_CIRCLE_29, ENERGY_BALL -> true;
            default -> false;
        };
    }

    @Override
    public boolean shouldRender(SunConstructEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        return true; // Giant 100-block rays, lava lake, and magic circles must never be frustum-culled!
    }

    @Override
    public ResourceLocation getTextureLocation(SunConstructEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}

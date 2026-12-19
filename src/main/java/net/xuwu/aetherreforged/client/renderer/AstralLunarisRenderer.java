package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.client.model.AstralLunarisModel;
import net.xuwu.aetherreforged.client.vfx.BossStunVfxRenderer;
import net.xuwu.aetherreforged.client.vfx.CataclysmLunarVfx;
import net.xuwu.aetherreforged.client.vfx.LunarIllusionerParticles;
import net.xuwu.aetherreforged.client.vfx.LunarMirrorWaterRenderer;
import net.xuwu.aetherreforged.client.vfx.LunarShaderCompat;
import net.xuwu.aetherreforged.client.vfx.LunarSpellShaders;
import net.xuwu.aetherreforged.client.vfx.LunarVoxelMeshes;
import net.xuwu.aetherreforged.combat.BossAction;
import net.xuwu.aetherreforged.entity.lunar.AstralLunarisEntity;
import net.xuwu.aetherreforged.worldgen.lunar.LunarExpanseManager;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.texture.AutoGlowingTexture;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.util.Color;

import java.util.WeakHashMap;

public class AstralLunarisRenderer extends GeoEntityRenderer<AstralLunarisEntity> {
    private float bodyOpacity = 1.0F;
    private final WeakHashMap<AstralLunarisEntity, Integer> lastEmitTick = new WeakHashMap<>();

    public AstralLunarisRenderer(EntityRendererProvider.Context context) {
        super(context, new AstralLunarisModel());
        this.shadowRadius = 0.95F;
        this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
            @Override
            protected RenderType getRenderType(AstralLunarisEntity entity, @Nullable MultiBufferSource buffers) {
                if (bodyOpacity < 1.0F && !entity.isInvisible()) {
                    ResourceLocation glow = AutoGlowingTexture.getEmissiveResource(this.getTextureResource(entity));
                    return RenderType.entityTranslucentEmissive(glow, false);
                }
                return super.getRenderType(entity, buffers);
            }
        });
    }

    @Override
    public void render(AstralLunarisEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        this.bodyOpacity = computeDeathOpacity(entity, partialTick);
        this.shadowRadius = 0.95F * this.bodyOpacity;
        this.shadowStrength = this.bodyOpacity;
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);

        if (entity.isAlive() && !entity.isInvisible() && !LunarShaderCompat.isRenderingShadowPass()) {
            renderIllusionerAura(entity, partialTick, poseStack);
            if (entity.isStaggered()) {
                BossStunVfxRenderer.renderStunHalo(entity, partialTick, poseStack, bufferSource, 2.38F, 0.80F);
            }
        }
    }

    /**
     * Signature "The Illusioner" Boss Aura:
     * <ul>
     *   <li>6 graceful undulating cyan-to-violet energy tendrils arcing softly outward from the boss,
     *       each tipped with a crisp twinkling 4-pointed diamond star-node (✦)!</li>
     *   <li>Clean unobstructed razor-thin concentric Vector Rings during windups &amp; major spells!</li>
     * </ul>
     */
    private void renderIllusionerAura(AstralLunarisEntity entity, float partialTick, PoseStack poseStack) {
        float t = entity.tickCount + partialTick;
        float timeSec = t * 0.05F;
        boolean p2 = entity.getPhase() >= 2;
        String act = entity.getActiveActionId();
        boolean transition = entity.getActiveActionStage() == BossAction.ActionStage.TRANSITION;
        boolean eclipse = "total_eclipse".equals(act) || "twin_moons".equals(act);
        boolean bigCast = transition || eclipse || "comet_azur".equals(act)
                || "astral_cage".equals(act) || "astral_tempest".equals(act) || "catalyst_array".equals(act)
                || "mirror_labyrinth_grid".equals(act) || "orbital_satellites".equals(act)
                || "astral_danmaku_bloom".equals(act);

        float cr = p2 ? CataclysmLunarVfx.MAGENTA_R : CataclysmLunarVfx.CYAN_R;
        float cg = p2 ? CataclysmLunarVfx.MAGENTA_G : CataclysmLunarVfx.CYAN_G;

        if (!Minecraft.getInstance().isPaused() && !LunarMirrorWaterRenderer.isRenderingMirror()) {
            Integer prev = lastEmitTick.get(entity);
            if (prev == null || prev != entity.tickCount) {
                lastEmitTick.put(entity, entity.tickCount);
                int interval = bigCast ? 2 : (p2 ? 3 : 4);
                if (entity.tickCount % interval == 0) {
                    double ang = (entity.tickCount * (p2 ? 0.24 : 0.16)) + Math.random() * 0.8;
                    double rad = (eclipse ? 2.6 : (p2 ? 2.1 : 1.75)) * (0.8 + Math.random() * 0.35);
                    Vec3 p = entity.position().add(Math.cos(ang) * rad, 0.35 + Math.random() * 2.2, Math.sin(ang) * rad);
                    Vec3 v = new Vec3(-Math.sin(ang) * 0.04, 0.06 + Math.random() * 0.05, Math.cos(ang) * 0.04);
                    LunarIllusionerParticles.spawnStar(p, v, bigCast ? 0.28F : 0.20F, 0.02F, 16,
                            cr, cg, 1.0F, 0.88F, 0.96F, 0.0F);
                }
            }
        }

        Matrix4f baseM = poseStack.last().pose();
        float yawRad = (float) Math.toRadians(-Mth.lerp(partialTick, entity.yBodyRotO, entity.yBodyRot));
        Vec3 entPos = new Vec3(
                Mth.lerp(partialTick, entity.xo, entity.getX()),
                Mth.lerp(partialTick, entity.yo, entity.getY()),
                Mth.lerp(partialTick, entity.zo, entity.getZ()));
        Vec3 camLocal = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(entPos);

        // === 1. 6 Graceful Undulating Illusioner Energy Tendrils + Tip Star-Nodes ===
        int tendrilCount = p2 ? 6 : 4;
        float reach = (bigCast ? 2.55F : (p2 ? 2.15F : 1.80F)) * this.bodyOpacity;
        Vec3[] tips = new Vec3[tendrilCount];

        LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_SILK_RIBBON, timeSec, 0.82F, true, buf -> {
            int segs = 10;
            Vec3[] pts = new Vec3[segs];
            for (int k = 0; k < tendrilCount; k++) {
                float side = (k % 2 == 0) ? 1.0F : -1.0F;
                int tier = k / 2;
                float spread = 0.65F + tier * 0.42F;
                float phase = t * (0.085F + tier * 0.015F) + k * 1.35F;

                float baseAng = yawRad + side * (1.28F + tier * 0.26F);
                float rootY = 2.05F + (tier - 1) * 0.48F;
                for (int i = 0; i < segs; i++) {
                    float f = i / (float) (segs - 1);
                    float dist = 0.45F + f * reach;
                    float sway = Mth.sin(phase - f * 2.4F) * 0.28F * f;
                    float archY = rootY + Mth.sin(f * Mth.PI) * (0.55F + tier * 0.22F) - f * f * (0.65F + (1 - tier) * 0.25F);
                    float ang = baseAng + sway * 0.45F;
                    float lx = Mth.sin(ang) * dist * spread;
                    float lz = Mth.cos(ang) * dist * spread;
                    pts[i] = new Vec3(lx, archY, lz);
                }
                tips[k] = pts[segs - 1];
                emitLocalTendril(buf, baseM, camLocal, pts, 0.075F, 0.022F,
                        p2 ? CataclysmLunarVfx.MAGENTA_R : CataclysmLunarVfx.CYAN_R,
                        p2 ? CataclysmLunarVfx.MAGENTA_G : CataclysmLunarVfx.CYAN_G, 1.0F,
                        p2 ? CataclysmLunarVfx.CYAN_R : CataclysmLunarVfx.VIOLET_R,
                        p2 ? CataclysmLunarVfx.CYAN_G : CataclysmLunarVfx.VIOLET_G, 1.0F,
                        0.72F * this.bodyOpacity);
            }
        });

        LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_STAR_FLARE, timeSec, 0.90F, true, buf -> {
            for (int k = 0; k < tendrilCount; k++) {
                Vec3 tip = tips[k];
                if (tip == null) continue;
                float twinkle = 0.24F + 0.08F * Mth.sin(t * 0.25F + k * 1.7F);
                LunarVoxelMeshes.starFlareBillboard(buf, baseM, (float) tip.x, (float) tip.y, (float) tip.z,
                        twinkle * (bigCast ? 1.35F : 1.0F), t * 0.05F + k, cr, cg, 1.0F, 0.92F * this.bodyOpacity);
            }
        });

        // === 2. Clean Razor-Thin Concentric Vector Casting Rings during Windups & Major Spells ===
        if (bigCast || entity.getActiveActionStage() == BossAction.ActionStage.WINDUP) {
            float pulse = 0.94F + 0.06F * Mth.sin(t * 0.28F);
            float r = (eclipse ? 3.45F : bigCast ? 2.90F : 1.95F) * pulse;

            LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_VECTOR_RING, timeSec, 0.86F, true, buf -> {
                Matrix4f rFloor = new Matrix4f(baseM).translate(0, 0.16F, 0);
                LunarVoxelMeshes.vectorRingQuad(buf, rFloor, r, cr, cg, 1.0F, 0.90F);
                LunarVoxelMeshes.vectorRingQuad(buf, rFloor, r * 0.62F,
                        p2 ? CataclysmLunarVfx.CYAN_R : CataclysmLunarVfx.VIOLET_R,
                        p2 ? CataclysmLunarVfx.CYAN_G : CataclysmLunarVfx.VIOLET_G, 1.0F, 0.74F);

                if (bigCast) {
                    Matrix4f rHalo = new Matrix4f(baseM).translate(0, 2.35F, 0)
                            .rotateX(0.42F * Mth.sin(t * 0.06F)).rotateZ(0.32F);
                    LunarVoxelMeshes.vectorRingQuad(buf, rHalo, r * 0.96F,
                            CataclysmLunarVfx.CYAN_R, CataclysmLunarVfx.CYAN_G, 1.0F, 0.86F);
                    Matrix4f rHalo2 = new Matrix4f(baseM).translate(0, 2.35F, 0)
                            .rotateX(-0.55F).rotateZ(-0.40F * Mth.cos(t * 0.05F));
                    LunarVoxelMeshes.vectorRingQuad(buf, rHalo2, r * 1.16F,
                            CataclysmLunarVfx.VIOLET_R, CataclysmLunarVfx.VIOLET_G, 1.0F, 0.72F);
                }
            });
        }
    }

    private static void emitLocalTendril(com.mojang.blaze3d.vertex.BufferBuilder buf, Matrix4f mat,
                                         Vec3 camLocal, Vec3[] pts, float rootW, float tipW,
                                         float r0, float g0, float b0,
                                         float r1, float g1, float b1, float alpha) {
        int n = pts.length;
        Vec3[] side = new Vec3[n];
        for (int i = 0; i < n; i++) {
            Vec3 tan = (i == 0) ? pts[1].subtract(pts[0])
                    : (i == n - 1 ? pts[n - 1].subtract(pts[n - 2]) : pts[i + 1].subtract(pts[i - 1]));
            if (tan.lengthSqr() < 1.0e-7) tan = new Vec3(0, 1, 0);
            else tan = tan.normalize();

            Vec3 toCam = camLocal.subtract(pts[i]);
            if (toCam.lengthSqr() < 1.0e-6) toCam = new Vec3(0, 0, 1);
            else toCam = toCam.normalize();

            Vec3 s = tan.cross(toCam);
            if (s.lengthSqr() < 1.0e-6) s = tan.cross(new Vec3(0, 1, 0));
            side[i] = s.normalize();
        }
        for (int i = 0; i < n - 1; i++) {
            float fa = i / (float) (n - 1);
            float fb = (i + 1) / (float) (n - 1);
            float wa = Mth.lerp(fa, rootW, tipW);
            float wb = Mth.lerp(fb, rootW, tipW);
            float aa = alpha * (0.28F + 0.72F * Mth.sin(fa * Mth.PI * 0.75F + 0.35F));
            float ab = alpha * (0.28F + 0.72F * Mth.sin(fb * Mth.PI * 0.75F + 0.35F));
            float ra = Mth.lerp(fa, r0, r1), ga = Mth.lerp(fa, g0, g1), ba = Mth.lerp(fa, b0, b1);
            float rb = Mth.lerp(fb, r0, r1), gb = Mth.lerp(fb, g0, g1), bb = Mth.lerp(fb, b0, b1);

            Vec3 pa = pts[i], pb = pts[i + 1];
            Vec3 sa = side[i].scale(wa), sb = side[i + 1].scale(wb);

            buf.addVertex(mat, (float) (pa.x - sa.x), (float) (pa.y - sa.y), (float) (pa.z - sa.z))
                    .setUv(0.0F, fa * 2.5F).setColor(ra, ga, ba, aa);
            buf.addVertex(mat, (float) (pa.x + sa.x), (float) (pa.y + sa.y), (float) (pa.z + sa.z))
                    .setUv(1.0F, fa * 2.5F).setColor(ra, ga, ba, aa);
            buf.addVertex(mat, (float) (pb.x + sb.x), (float) (pb.y + sb.y), (float) (pb.z + sb.z))
                    .setUv(1.0F, fb * 2.5F).setColor(rb, gb, bb, ab);
            buf.addVertex(mat, (float) (pb.x - sb.x), (float) (pb.y - sb.y), (float) (pb.z - sb.z))
                    .setUv(0.0F, fb * 2.5F).setColor(rb, gb, bb, ab);
        }
    }

    private static float computeDeathOpacity(AstralLunarisEntity entity, float partialTick) {
        float age = entity.deathTime + partialTick;
        // Keep the body in the scene texture until the glass splits, including low-FPS captures.
        return 1.0F - Mth.clamp((age - LunarExpanseManager.SHATTER_TICK - 8.0F) / 12.0F, 0.0F, 1.0F);
    }

    @Override
    protected float getDeathMaxRotation(AstralLunarisEntity entity) {
        return 0.0F;
    }

    @Override
    public int getPackedOverlay(AstralLunarisEntity entity, float u, float partialTick) {
        return entity.isDeadOrDying() ? OverlayTexture.NO_OVERLAY : super.getPackedOverlay(entity, u, partialTick);
    }

    @Override
    public Color getRenderColor(AstralLunarisEntity animatable, float partialTick, int packedLight) {
        if (this.bodyOpacity < 1.0F) {
            return Color.ofARGB(Math.round(this.bodyOpacity * 255.0F), 255, 255, 255);
        }
        return super.getRenderColor(animatable, partialTick, packedLight);
    }

    @Override
    public RenderType getRenderType(AstralLunarisEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        if (this.bodyOpacity < 1.0F) {
            return RenderType.entityTranslucent(texture);
        }
        return RenderType.entityCutoutNoCull(texture);
    }
}

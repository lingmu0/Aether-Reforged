package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.client.vfx.CataclysmLunarVfx;
import net.xuwu.aetherreforged.client.vfx.LunarEldenParticles;
import net.xuwu.aetherreforged.client.vfx.LunarIllusionerParticles;
import net.xuwu.aetherreforged.client.vfx.LunarMirrorWaterRenderer;
import net.xuwu.aetherreforged.client.vfx.LunarRibbonTrails;
import net.xuwu.aetherreforged.client.vfx.LunarShaderCompat;
import net.xuwu.aetherreforged.client.vfx.LunarSpellShaders;
import net.xuwu.aetherreforged.client.vfx.LunarVoxelMeshes;
import net.xuwu.aetherreforged.entity.lunar.AstralMeteorEntity;
import net.xuwu.aetherreforged.entity.lunar.LunarCrescentWaveEntity;
import net.xuwu.aetherreforged.entity.lunar.LunarMirageEntity;
import net.xuwu.aetherreforged.entity.lunar.LunarOrbEntity;
import org.joml.Matrix4f;

import java.util.WeakHashMap;

/**
 * Pure "The Illusioner" Projectile &amp; Dual-Layer Shader Minecraft Moon Cube Renderers:
 * <ul>
 *   <li>{@link OrbRenderer}: Restored sleek obsidian-astral diamond lances (十字光针) with hovering
 *       razor vector casting rings, crisp 4-pointed star-flares &amp; silky curved ribbon wakes!</li>
 *   <li>{@link MeteorRenderer}: Restored blazing 4-pointed diamond star-cores with gyroscopic vector
 *       rings &amp; sweeping Illusioner gradient ribbon trails!</li>
 *   <li>{@link CrescentWaveRenderer}: Razor plasma crescent arcs, spinning Eclipse Chakram, and
 *       <b>Dual-Layer Shader Minecraft Moon Cubes</b> (solid cosmic nebula inner cube + counter-rotating
 *       translucent plasma-glass wireframe outer cube) encircled by tilted vector rings &amp; 4-pointed star-nodes!</li>
 * </ul>
 */
public final class LunarEffectRenderers {
    private static final WeakHashMap<Entity, Integer> LAST_EMIT_TICK = new WeakHashMap<>();

    private LunarEffectRenderers() {}

    private static boolean shouldEmitThisTick(Entity e) {
        if (Minecraft.getInstance().isPaused() || LunarMirrorWaterRenderer.isRenderingMirror()) return false;
        Integer prev = LAST_EMIT_TICK.get(e);
        if (prev != null && prev == e.tickCount) return false;
        LAST_EMIT_TICK.put(e, e.tickCount);
        return true;
    }

    private static Vec3 interpPos(Entity e, float pt, double yOff) {
        return new Vec3(
                Mth.lerp(pt, e.xo, e.getX()),
                Mth.lerp(pt, e.yo, e.getY()) + yOff,
                Mth.lerp(pt, e.zo, e.getZ()));
    }

    // =========================================================================
    // 1. OrbRenderer: Restored Sleek Illusioner Crystalline Cross-Needle + Silk Trail + Star-Flare
    // =========================================================================
    public static class OrbRenderer extends EntityRenderer<LunarOrbEntity> {
        public OrbRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

        @Override
        public ResourceLocation getTextureLocation(LunarOrbEntity e) {
            return LunarEldenParticles.CARIAN_NEEDLE;
        }

        @Override
        public boolean shouldRender(LunarOrbEntity entity, Frustum camera, double camX, double camY, double camZ) {
            return entity.distanceToSqr(camX, camY, camZ) <= 112.0 * 112.0;
        }

        @Override
        public void render(LunarOrbEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
            if (LunarShaderCompat.isRenderingShadowPass()) return;
            float t = e.tickCount + pt;
            float timeSec = t * 0.05F;
            boolean p2 = e.isPhaseTwo();
            int mode = e.getMode();
            boolean lance = mode == LunarOrbEntity.MODE_PORTAL_LANCE;
            boolean danmaku = mode == LunarOrbEntity.MODE_DANMAKU_BOLT;
            boolean launched = e.isLaunched();
            Vec3 aim = e.getAimDir();
            float r = p2 ? CataclysmLunarVfx.MAGENTA_R : CataclysmLunarVfx.CYAN_R;
            float g = p2 ? CataclysmLunarVfx.MAGENTA_G : CataclysmLunarVfx.CYAN_G;

            if (danmaku) {
                // Dual-Layer Shader Star-Cube Bullet (MODE_MOON_CUBE_INNER swirling nebula core + counter-rotating MODE_MOON_CUBE_OUTER plasma-glass shell!)
                ps.pushPose();
                ps.translate(0.0, 0.35, 0.0);
                Matrix4f baseM = ps.last().pose();
                Matrix4f axis = new Matrix4f(baseM)
                        .rotateTowards((float) aim.x, (float) aim.y, (float) aim.z, 0, 1, Math.abs(aim.y) > 0.96 ? 1 : 0);
                float seed = e.getId() * 0.7F;
                float innerR = p2 ? 0.46F : 0.18F;
                float innerG = p2 ? 0.16F : 0.70F;
                float innerB = p2 ? 0.92F : 0.98F;

                LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_MOON_CUBE_INNER, timeSec, 0.92F,
                        false, true, true, bb -> {
                            Matrix4f im = new Matrix4f(baseM).rotateY(t * 0.14F + seed).rotateX(0.45F + t * 0.09F);
                            LunarVoxelMeshes.voxelMoonCube(bb, im, 0.22F, innerR, innerG, innerB, 0.99F);
                        });
                LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_MOON_CUBE_OUTER, timeSec, 0.95F,
                        false, false, false, bb -> {
                            Matrix4f om = new Matrix4f(baseM).rotateY(-t * 0.10F - seed).rotateZ(0.38F + t * 0.08F);
                            LunarVoxelMeshes.voxelMoonCube(bb, om, 0.34F, r, g, 1.0F, 0.92F);
                        });
                LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_SILK_RIBBON, timeSec, 0.86F, true, bb ->
                        LunarVoxelMeshes.laserBeamPlanes(bb, axis, -1.35F, 0.35F, 0.15F, 0.04F, 2,
                                t * 0.22F, 0, 1.5F, r, g, 1.0F, 0.78F));
                LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_STAR_FLARE, timeSec, 0.94F, true, bb ->
                        LunarVoxelMeshes.starFlareBillboard(bb, baseM, 0.0F, 0.0F, 0.0F,
                                0.62F, t * 0.10F + seed, r, g, 1.0F, 0.95F));
                ps.popPose();
                return;
            }

            if (launched && !LunarMirrorWaterRenderer.isRenderingMirror()) {
                Vec3 wp = interpPos(e, pt, 0.35);
                LunarRibbonTrails.updateAstralTrail(e.getId() * 16L, wp, lance ? 0.36F : 0.28F,
                        lance ? 0.48F : 0.38F, p2, 0.92F);
            }

            if (shouldEmitThisTick(e)) {
                Vec3 wp = e.position().add(0, 0.35, 0);
                if (!launched && e.tickCount % 4 == 0) {
                    LunarIllusionerParticles.spawnStar(wp.subtract(aim.scale(0.45)), new Vec3(0, 0.04, 0),
                            0.18F, 0.02F, 10, r, g, 1.0F, 0.85F, 0.95F, 0.0F);
                } else if (launched && e.tickCount % 2 == 0) {
                    LunarIllusionerParticles.spawnNeedle(wp, aim.scale(-0.10).add((Math.random() - 0.5) * 0.08, 0.02, (Math.random() - 0.5) * 0.08),
                            0.038F, 4.0F, 8, r, g, 1.0F, 0.90F, 0.90F, 0.0F);
                }
            }

            ps.pushPose();
            ps.translate(0.0, 0.35, 0.0);
            Matrix4f baseM = ps.last().pose();
            Matrix4f axis = new Matrix4f(baseM)
                    .rotateTowards((float) aim.x, (float) aim.y, (float) aim.z, 0, 1, Math.abs(aim.y) > 0.96 ? 1 : 0);
            float scale = lance ? 1.16F : 0.94F;

            // 1. Dual-Layer Shader Astral Lance / Glintblade (swirling nebula core + translucent plasma-glass outer sheath!)
            LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_MOON_CUBE_INNER, timeSec, 0.92F,
                    false, true, true, bb ->
                            LunarVoxelMeshes.voxelStarSword(bb, axis, scale,
                                    p2 ? 0.46F : 0.18F, p2 ? 0.18F : 0.70F, 0.98F, 0.98F));
            LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_MOON_CUBE_OUTER, timeSec, 0.95F,
                    false, false, false, bb ->
                            LunarVoxelMeshes.voxelStarSword(bb, axis, scale * 1.14F,
                                    r, g, 1.0F, 0.88F));

            // 2. Razor hovering Vector Casting Ring (before launch) or streamlined plasma slipstream (in flight)
            if (!launched) {
                float pulse = 0.90F + 0.10F * Mth.sin(t * 0.40F);
                LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_VECTOR_RING, timeSec, 0.88F, true, bb -> {
                    Matrix4f rm = new Matrix4f(axis).translate(0, 0, -0.55F * scale).rotateX(Mth.HALF_PI);
                    LunarVoxelMeshes.vectorRingQuad(bb, rm, 0.88F * pulse, r, g, 1.0F, 0.92F);
                    LunarVoxelMeshes.vectorRingQuad(bb, rm, 0.52F * pulse,
                            p2 ? CataclysmLunarVfx.CYAN_R : CataclysmLunarVfx.VIOLET_R,
                            p2 ? CataclysmLunarVfx.CYAN_G : CataclysmLunarVfx.VIOLET_G, 1.0F, 0.78F);
                });
            } else {
                LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_SILK_RIBBON, timeSec, 0.86F, true, bb ->
                        LunarVoxelMeshes.laserBeamPlanes(bb, axis, -1.6F * scale, 2.35F * scale, 0.24F, 0.06F, 2,
                                t * 0.24F, 0, 2.0F, r, g, 1.0F, 0.72F));
            }

            // 3. Restored crisp 4-pointed diamond star-flare (✦) at blade crossguard!
            LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_STAR_FLARE, timeSec, 0.92F, true, bb -> {
                float fl = launched ? (lance ? 0.86F : 0.72F) : 0.62F;
                LunarVoxelMeshes.starFlareBillboard(bb, baseM,
                        (float) (aim.x * 0.25F), (float) (aim.y * 0.25F), (float) (aim.z * 0.25F),
                        fl, t * 0.08F, r, g, 1.0F, 0.94F);
            });

            ps.popPose();
        }
    }

    // =========================================================================
    // 2. MeteorRenderer: Restored Pure Illusioner 4-Pointed Star-Core + Sweeping Gradient Ribbon!
    // =========================================================================
    public static class MeteorRenderer extends EntityRenderer<AstralMeteorEntity> {
        public MeteorRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

        @Override
        public ResourceLocation getTextureLocation(AstralMeteorEntity e) {
            return LunarEldenParticles.CARIAN_COMET;
        }

        @Override
        public boolean shouldRender(AstralMeteorEntity entity, Frustum camera, double camX, double camY, double camZ) {
            return entity.distanceToSqr(camX, camY, camZ) <= 128.0 * 128.0;
        }

        @Override
        public void render(AstralMeteorEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
            if (LunarShaderCompat.isRenderingShadowPass()) return;
            float t = e.tickCount + pt;
            float timeSec = t * 0.05F;
            boolean p2 = e.isPhaseTwo();
            float r = p2 ? CataclysmLunarVfx.MAGENTA_R : CataclysmLunarVfx.CYAN_R;
            float g = p2 ? CataclysmLunarVfx.MAGENTA_G : CataclysmLunarVfx.CYAN_G;

            if (!LunarMirrorWaterRenderer.isRenderingMirror()) {
                Vec3 wp = interpPos(e, pt, 0.45);
                LunarRibbonTrails.updateTrack(e.getId() * 16L, wp, p2 ? 0.48F : 0.42F, 0.62F,
                        p2 ? 1.00F : 0.92F, p2 ? 0.50F : 0.62F, 1.00F,
                        p2 ? 0.78F : 0.42F, p2 ? 0.22F : 0.68F, 1.00F,
                        0.18F, 0.84F, 1.00F,
                        0.96F);
            }

            if (shouldEmitThisTick(e) && e.tickCount % 2 == 0) {
                Vec3 wp = e.position().add(0, 0.45, 0);
                Vec3 vel = e.getDeltaMovement();
                LunarIllusionerParticles.spawnStar(wp, vel.scale(-0.12).add((Math.random() - 0.5) * 0.06, 0.02, (Math.random() - 0.5) * 0.06),
                        0.22F, 0.02F, 10, r, g, 1.0F, 0.88F, 0.92F, 0.0F);
            }

            ps.pushPose();
            ps.translate(0.0, 0.45, 0.0);
            Matrix4f baseM = ps.last().pose();
            float pulse = 0.92F + 0.08F * Mth.sin(t * 0.45F);

            // 0. Dual-Layer Shader Cosmic Comet Cube Core (swirling nebula inner cube + counter-rotating plasma-glass shell!)
            LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_MOON_CUBE_INNER, timeSec, 0.92F,
                    false, true, true, bb -> {
                        Matrix4f im = new Matrix4f(baseM).rotateY(t * 0.12F).rotateX(0.42F + t * 0.08F);
                        LunarVoxelMeshes.voxelMoonCube(bb, im, 0.34F * pulse,
                                p2 ? 0.46F : 0.18F, p2 ? 0.16F : 0.70F, 0.96F, 0.99F);
                    });
            LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_MOON_CUBE_OUTER, timeSec, 0.95F,
                    false, false, false, bb -> {
                        Matrix4f om = new Matrix4f(baseM).rotateY(-t * 0.09F).rotateZ(0.36F + t * 0.07F);
                        LunarVoxelMeshes.voxelMoonCube(bb, om, 0.50F * pulse, r, g, 1.0F, 0.92F);
                    });

            // 1. Dual slender tilted razor-thin gyroscopic vector rings!
            LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_VECTOR_RING, timeSec, 0.88F, true, bb -> {
                Matrix4f r1 = new Matrix4f(baseM).rotateX(0.88F).rotateY(t * 0.16F);
                LunarVoxelMeshes.vectorRingQuad(bb, r1, 0.78F * pulse, r, g, 1.0F, 0.90F);
                Matrix4f r2 = new Matrix4f(baseM).rotateZ(-0.92F).rotateY(-t * 0.22F);
                LunarVoxelMeshes.vectorRingQuad(bb, r2, 0.94F * pulse,
                        CataclysmLunarVfx.CYAN_R, CataclysmLunarVfx.CYAN_G, 1.0F, 0.80F);
            });

            // 2. Restored blazing crisp 4-pointed diamond star-core (✦)!
            LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_STAR_FLARE, timeSec, 0.96F, true, bb ->
                    LunarVoxelMeshes.starFlareBillboard(bb, baseM, 0, 0, 0, 1.15F * pulse, t * 0.07F, r, g, 1.0F, 0.98F));

            ps.popPose();
        }
    }

    // =========================================================================
    // 3. MirageRenderer
    // =========================================================================
    public static class MirageRenderer extends EntityRenderer<LunarMirageEntity> {
        public MirageRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

        @Override
        public ResourceLocation getTextureLocation(LunarMirageEntity e) {
            return LunarEldenParticles.CARIAN_CRESCENT;
        }

        @Override
        public void render(LunarMirageEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
            if (LunarShaderCompat.isRenderingShadowPass()) return;
            float t = e.tickCount + pt;
            float timeSec = t * 0.05F;
            ps.pushPose();
            ps.translate(0.0, 0.38 + Math.sin(t * 0.14) * 0.14, 0.0);
            ps.mulPose(Axis.YP.rotationDegrees(-e.getYRot()));
            Matrix4f m = ps.last().pose();

            LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_CRYSTAL_PRISM, timeSec, 0.90F, false, bb -> {
                Matrix4f bodyM = new Matrix4f(m).translate(0, 1.75F, 0).rotateY(t * 0.05F);
                LunarVoxelMeshes.octaCrystal(bb, bodyM, 0.48F, 1.18F, 0.48F, 0.22F, 0.72F, 1.0F, 0.78F);
            });
            LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_SILK_RIBBON, timeSec, 0.88F, true, bb -> {
                Matrix4f cm = new Matrix4f(m).translate(-0.12F, 2.05F, 0.18F).rotateX(Mth.HALF_PI).rotateZ(Mth.HALF_PI);
                LunarVoxelMeshes.voxelCrescentBlade(bb, cm, 1.95F, 0.52F, 0.12F, Mth.PI * 1.15F, 16,
                        CataclysmLunarVfx.CYAN_R, CataclysmLunarVfx.CYAN_G, 1.0F, 0.92F);
            });
            LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_VECTOR_RING, timeSec, 0.86F, true, bb -> {
                Matrix4f rm = new Matrix4f(m).translate(0, 0.08F, 0);
                LunarVoxelMeshes.vectorRingQuad(bb, rm, 1.95F, CataclysmLunarVfx.CYAN_R, CataclysmLunarVfx.CYAN_G, 1.0F, 0.88F);
            });
            ps.popPose();
        }
    }

    // =========================================================================
    // 4. CrescentWaveRenderer: Razor Crescents, Chakram & DUAL-LAYER SHADER MINECRAFT MOON CUBES!
    // =========================================================================
    public static class CrescentWaveRenderer extends EntityRenderer<LunarCrescentWaveEntity> {
        public CrescentWaveRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

        @Override
        public ResourceLocation getTextureLocation(LunarCrescentWaveEntity e) {
            return LunarEldenParticles.CARIAN_SLASH;
        }

        @Override
        public boolean shouldRender(LunarCrescentWaveEntity entity, Frustum camera, double camX, double camY, double camZ) {
            return entity.distanceToSqr(camX, camY, camZ) <= 128.0 * 128.0;
        }

        @Override
        public void render(LunarCrescentWaveEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
            if (LunarShaderCompat.isRenderingShadowPass()) return;
            float t = e.tickCount + pt;
            float timeSec = t * 0.05F;
            int mode = e.getMode();
            float r = e.getInterpolatedRadius(pt);
            boolean p2 = e.isPhaseTwo();

            if (!LunarMirrorWaterRenderer.isRenderingMirror()) {
                updateEntityRibbons(e, mode, r, t, pt, p2);
            }
            if (shouldEmitThisTick(e)) {
                emitWaveParticles(e, mode, r, p2);
            }

            ps.pushPose();
            if (mode == LunarCrescentWaveEntity.MODE_CRESCENT_WAVE) {
                ps.translate(0.0, 0.82, 0.0);
                ps.mulPose(Axis.YP.rotationDegrees(-e.getYRot()));
                ps.mulPose(Axis.ZP.rotationDegrees(e.getRollDeg()));
                Matrix4f m = ps.last().pose();

                int style = e.getBladeStyle();
                float cr, cg, innerR, innerG;
                if (style == LunarCrescentWaveEntity.BLADE_VERTICAL_SIDESTEP) {
                    cr = CataclysmLunarVfx.VIOLET_R;
                    cg = CataclysmLunarVfx.VIOLET_G;
                    innerR = CataclysmLunarVfx.CYAN_R;
                    innerG = CataclysmLunarVfx.CYAN_G;
                } else if (style == LunarCrescentWaveEntity.BLADE_HIGH_CROUCH) {
                    cr = CataclysmLunarVfx.MAGENTA_R;
                    cg = CataclysmLunarVfx.MAGENTA_G;
                    innerR = CataclysmLunarVfx.VIOLET_R;
                    innerG = CataclysmLunarVfx.VIOLET_G;
                } else {
                    cr = p2 ? CataclysmLunarVfx.MAGENTA_R : CataclysmLunarVfx.CYAN_R;
                    cg = p2 ? CataclysmLunarVfx.MAGENTA_G : CataclysmLunarVfx.CYAN_G;
                    innerR = CataclysmLunarVfx.CYAN_R;
                    innerG = CataclysmLunarVfx.CYAN_G;
                }

                float bladeThick = (style == LunarCrescentWaveEntity.BLADE_HIGH_CROUCH) ? 0.075F : 0.14F;
                float innerThick = (style == LunarCrescentWaveEntity.BLADE_HIGH_CROUCH) ? 0.045F : 0.08F;
                int segsOuter = r > 9.0F ? 34 : 22;
                int segsInner = r > 9.0F ? 26 : 18;
                LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_SILK_RIBBON, timeSec, 0.90F, true, bb -> {
                    LunarVoxelMeshes.voxelCrescentBlade(bb, m, r, Math.min(2.35F, r * 0.28F), bladeThick,
                            Mth.PI * 0.88F, segsOuter, cr, cg, 1.0F, 0.96F);
                    LunarVoxelMeshes.voxelCrescentBlade(bb, m, r * 0.97F, Math.min(1.25F, r * 0.15F), innerThick,
                            Mth.PI * 0.80F, segsInner, innerR, innerG, 1.0F, 0.72F);
                });

            } else if (mode == LunarCrescentWaveEntity.MODE_MOON_CHAKRAM) {
                ps.translate(0.0, 0.48, 0.0);
                ps.mulPose(Axis.YP.rotationDegrees(t * 24.0F));
                ps.mulPose(Axis.XP.rotationDegrees(6.5F * Mth.sin(t * 0.25F)));
                Matrix4f m = ps.last().pose();

                LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_SILK_RIBBON, timeSec, 0.90F, true, bb -> {
                    LunarVoxelMeshes.voxelCrescentBlade(bb, m, r, r * 0.34F, 0.16F, Mth.PI * 1.42F, 26,
                            CataclysmLunarVfx.MAGENTA_R, CataclysmLunarVfx.MAGENTA_G, 1.0F, 0.95F);
                    Matrix4f opp = new Matrix4f(m).rotateY(Mth.PI);
                    LunarVoxelMeshes.voxelCrescentBlade(bb, opp, r * 0.88F, r * 0.22F, 0.10F, Mth.PI * 0.92F, 18,
                            CataclysmLunarVfx.CYAN_R, CataclysmLunarVfx.CYAN_G, 1.0F, 0.82F);
                });
                LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_VECTOR_RING, timeSec, 0.88F, true, bb -> {
                    LunarVoxelMeshes.vectorRingQuad(bb, m, r * 1.08F,
                            CataclysmLunarVfx.CYAN_R, CataclysmLunarVfx.CYAN_G, 1.0F, 0.92F);
                    LunarVoxelMeshes.vectorRingQuad(bb, m, r * 0.62F,
                            CataclysmLunarVfx.VIOLET_R, CataclysmLunarVfx.VIOLET_G, 1.0F, 0.78F);
                });

            } else if (mode == LunarCrescentWaveEntity.MODE_FALLING_MOON
                    || mode == LunarCrescentWaveEntity.MODE_TWIN_FULL_MOON
                    || mode == LunarCrescentWaveEntity.MODE_TWIN_DARK_MOON) {
                // === DUAL-LAYER SHADER MINECRAFT CUBE MOONS (Inner Cosmic Cube + Outer Translucent Energy Shell Cube!) ===
                boolean fullIce = (mode == LunarCrescentWaveEntity.MODE_TWIN_FULL_MOON);
                boolean bigEclipse = (mode == LunarCrescentWaveEntity.MODE_FALLING_MOON);
                Matrix4f unrot = ps.last().pose();
                float pulse = 1.0F + 0.032F * Mth.sin(t * 0.28F);

                float innerR = fullIce ? 0.20F : 0.44F;
                float innerG = fullIce ? 0.68F : 0.16F;
                float innerB = fullIce ? 0.96F : 0.86F;

                float outerR = fullIce ? CataclysmLunarVfx.CYAN_R : CataclysmLunarVfx.MAGENTA_R;
                float outerG = fullIce ? CataclysmLunarVfx.CYAN_G : CataclysmLunarVfx.MAGENTA_G;
                float outerB = 1.00F;

                float innerHalf = r * 0.66F * pulse;
                float outerHalf = r * 0.94F * pulse;

                // LAYER 1 (INNER): Solid depth-masked Minecraft Cube with swirling lunar nebula shader & glowing bevels!
                LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_MOON_CUBE_INNER, timeSec, 0.90F,
                        false, true, true, bb -> {
                            Matrix4f innerM = new Matrix4f(unrot)
                                    .rotateY(t * 0.032F)
                                    .rotateX(0.32F + t * 0.018F)
                                    .rotateZ(0.24F);
                            LunarVoxelMeshes.voxelMoonCube(bb, innerM, innerHalf, innerR, innerG, innerB, 0.99F);
                        });

                // LAYER 2 (OUTER): Counter-rotating translucent cosmic plasma-glass Minecraft Cube shell!
                LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_MOON_CUBE_OUTER, timeSec, 0.94F,
                        false, false, false, bb -> {
                            Matrix4f outerM = new Matrix4f(unrot)
                                    .rotateY(-t * 0.022F)
                                    .rotateX(-0.26F + t * 0.012F)
                                    .rotateZ(-0.20F);
                            LunarVoxelMeshes.voxelMoonCube(bb, outerM, outerHalf, outerR, outerG, outerB, 0.92F);
                        });

                // LAYER 3: Sleek Illusioner Gyroscopic Vector Orbital Rings
                float ringBR = fullIce ? CataclysmLunarVfx.COBALT_R : CataclysmLunarVfx.CYAN_R;
                float ringBG = fullIce ? CataclysmLunarVfx.COBALT_G : CataclysmLunarVfx.CYAN_G;
                LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_VECTOR_RING, timeSec, 0.88F, true, bb -> {
                    Matrix4f r1 = new Matrix4f(unrot)
                            .rotateX((float) Math.toRadians(24.0F + t * 2.2F))
                            .rotateZ((float) Math.toRadians(18.0F));
                    LunarVoxelMeshes.vectorRingQuad(bb, r1, r * 1.56F * pulse, outerR, outerG, 1.0F, 0.94F);

                    Matrix4f r2 = new Matrix4f(unrot)
                            .rotateX((float) Math.toRadians(-30.0F - t * 2.6F))
                            .rotateZ((float) Math.toRadians(-24.0F));
                    LunarVoxelMeshes.vectorRingQuad(bb, r2, r * 1.84F * pulse, ringBR, ringBG, 1.0F, 0.86F);

                    if (bigEclipse) {
                        Matrix4f r3 = new Matrix4f(unrot)
                                .rotateX((float) Math.toRadians(72.0F))
                                .rotateY(t * 0.04F);
                        LunarVoxelMeshes.vectorRingQuad(bb, r3, r * 2.12F * pulse,
                                CataclysmLunarVfx.VIOLET_R, CataclysmLunarVfx.VIOLET_G, 1.0F, 0.78F);
                    }
                });

                // LAYER 4: Restored crisp orbiting 4-pointed diamond Star-Nodes (✦)!
                LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_STAR_FLARE, timeSec, 0.92F, true, bb -> {
                    int nodes = bigEclipse ? 6 : 4;
                    for (int k = 0; k < nodes; k++) {
                        float a = t * 0.07F + k * (Mth.TWO_PI / nodes);
                        float orbR = r * 1.64F;
                        float ox = Mth.cos(a) * orbR;
                        float oy = Mth.sin(a * 2.0F + t * 0.05F) * r * 0.56F;
                        float oz = Mth.sin(a) * orbR;
                        boolean alt = (k % 2 == 0);
                        LunarVoxelMeshes.starFlareBillboard(bb, unrot, ox, oy, oz,
                                bigEclipse ? 1.05F : 0.78F, t * 0.06F + k,
                                alt ? outerR : ringBR, alt ? outerG : ringBG, 1.0F, 0.92F);
                    }
                });
            } else if (mode == LunarCrescentWaveEntity.MODE_ORBITAL_SATELLITE) {
                // === 朔望星轨 · 环绕卫星阵: Mini Dual-Layer Shader Moon Cube + Tilted Vector Ring + Heart Star-Flare! ===
                boolean dark = p2;
                Matrix4f unrot = ps.last().pose();
                float tiltSeed = (float) Math.toRadians(e.getRollDeg());
                float pulse = 1.0F + 0.05F * Mth.sin(t * 0.36F + tiltSeed);

                float innerR = dark ? 0.44F : 0.20F;
                float innerG = dark ? 0.16F : 0.70F;
                float innerB = dark ? 0.90F : 0.98F;
                float outerR = dark ? CataclysmLunarVfx.MAGENTA_R : CataclysmLunarVfx.CYAN_R;
                float outerG = dark ? CataclysmLunarVfx.MAGENTA_G : CataclysmLunarVfx.CYAN_G;
                float ringR = dark ? CataclysmLunarVfx.CYAN_R : CataclysmLunarVfx.VIOLET_R;
                float ringG = dark ? CataclysmLunarVfx.CYAN_G : CataclysmLunarVfx.VIOLET_G;

                float innerHalf = r * 0.64F * pulse;
                float outerHalf = r * 0.96F * pulse;

                LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_MOON_CUBE_INNER, timeSec, 0.92F,
                        false, true, true, bb -> {
                            Matrix4f innerM = new Matrix4f(unrot)
                                    .rotateY(t * 0.11F + tiltSeed)
                                    .rotateX(0.45F + t * 0.07F);
                            LunarVoxelMeshes.voxelMoonCube(bb, innerM, innerHalf, innerR, innerG, innerB, 0.99F);
                        });
                LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_MOON_CUBE_OUTER, timeSec, 0.95F,
                        false, false, false, bb -> {
                            Matrix4f outerM = new Matrix4f(unrot)
                                    .rotateY(-t * 0.08F - tiltSeed)
                                    .rotateZ(0.38F + t * 0.06F);
                            LunarVoxelMeshes.voxelMoonCube(bb, outerM, outerHalf, outerR, outerG, 1.0F, 0.92F);
                        });
                LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_VECTOR_RING, timeSec, 0.88F, true, bb -> {
                    Matrix4f eqM = new Matrix4f(unrot)
                            .rotateX(0.58F + 0.25F * Mth.sin(t * 0.09F + tiltSeed))
                            .rotateZ(0.35F * Mth.cos(t * 0.07F + tiltSeed));
                    LunarVoxelMeshes.vectorRingQuad(bb, eqM, r * 1.72F * pulse, outerR, outerG, 1.0F, 0.94F);
                    Matrix4f eqM2 = new Matrix4f(unrot).rotateX(-0.62F).rotateY(t * 0.10F + tiltSeed);
                    LunarVoxelMeshes.vectorRingQuad(bb, eqM2, r * 1.24F * pulse, ringR, ringG, 1.0F, 0.78F);
                });
                LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_STAR_FLARE, timeSec, 0.94F, true, bb ->
                        LunarVoxelMeshes.starFlareBillboard(bb, unrot, 0.0F, 0.0F, 0.0F,
                                r * 1.38F * pulse, t * 0.10F + tiltSeed, outerR, outerG, 1.0F, 0.94F));
            }
            ps.popPose();
        }

        private static void updateEntityRibbons(LunarCrescentWaveEntity e, int mode, float r, float t, float pt, boolean p2) {
            Vec3 basePos = interpPos(e, pt, mode == LunarCrescentWaveEntity.MODE_CRESCENT_WAVE ? 0.82
                    : (mode == LunarCrescentWaveEntity.MODE_MOON_CHAKRAM ? 0.48 : 0.0));
            if (mode == LunarCrescentWaveEntity.MODE_CRESCENT_WAVE) {
                float yawRad = (float) Math.toRadians(e.getYRot());
                float rollRad = (float) Math.toRadians(e.getRollDeg());
                boolean useP2Color = p2 || e.getBladeStyle() != LunarCrescentWaveEntity.BLADE_LOW_JUMP;
                double fx = -Math.sin(yawRad), fz = Math.cos(yawRad);
                double rx = Math.cos(yawRad), rz = Math.sin(yawRad);
                for (int side = 0; side < 2; side++) {
                    float a = (side == 0 ? 1.0F : -1.0F) * (Mth.PI * 0.42F);
                    double localX = Math.sin(a) * r;
                    double localZ = Math.cos(a) * r;
                    double rolledX = localX * Math.cos(rollRad);
                    double rolledY = localX * Math.sin(rollRad);
                    Vec3 tip = basePos.add(fx * localZ + rx * rolledX, rolledY, fz * localZ + rz * rolledX);
                    LunarRibbonTrails.updateAstralTrail(e.getId() * 16L + side, tip, 0.34F, 0.44F, useP2Color, 0.88F);
                }
            } else if (mode == LunarCrescentWaveEntity.MODE_MOON_CHAKRAM) {
                for (int side = 0; side < 2; side++) {
                    float a = (float) Math.toRadians(t * 24.0F) + side * Mth.PI;
                    Vec3 rim = basePos.add(Math.sin(a) * r, 0.0, Math.cos(a) * r);
                    LunarRibbonTrails.updateAstralTrail(e.getId() * 16L + side, rim, 0.42F, 0.52F, side == 0, 0.90F);
                }
            } else if (mode == LunarCrescentWaveEntity.MODE_FALLING_MOON
                    || mode == LunarCrescentWaveEntity.MODE_TWIN_FULL_MOON
                    || mode == LunarCrescentWaveEntity.MODE_TWIN_DARK_MOON) {
                boolean fullIce = (mode == LunarCrescentWaveEntity.MODE_TWIN_FULL_MOON);
                for (int side = 0; side < 2; side++) {
                    float a = t * 0.18F + side * Mth.PI;
                    float orbR = r * 1.24F;
                    Vec3 ptPos = basePos.add(Math.cos(a) * orbR, Math.sin(t * 0.10F + side) * r * 0.45, Math.sin(a) * orbR);
                    LunarRibbonTrails.updateAstralTrail(e.getId() * 16L + side, ptPos,
                            mode == LunarCrescentWaveEntity.MODE_FALLING_MOON ? 0.52F : 0.38F,
                            0.62F, !fullIce, 0.86F);
                }
            } else if (mode == LunarCrescentWaveEntity.MODE_ORBITAL_SATELLITE) {
                // Sweeping long spiral silk ribbon weaving a celestial flower across the Mirror Sea!
                LunarRibbonTrails.updateAstralTrail(e.getId() * 16L, basePos, 0.34F, 0.85F, p2, 0.92F);
            }
        }

        private static void emitWaveParticles(LunarCrescentWaveEntity e, int mode, float r, boolean p2) {
            if (mode == LunarCrescentWaveEntity.MODE_CRESCENT_WAVE && e.tickCount % 2 == 0) {
                float yawRad = (float) Math.toRadians(e.getYRot());
                float rollRad = (float) Math.toRadians(e.getRollDeg());
                double fx = -Math.sin(yawRad), fz = Math.cos(yawRad);
                double rx = Math.cos(yawRad), rz = Math.sin(yawRad);
                float a = (float) Math.toRadians((Math.random() - 0.5) * 140.0);
                double localX = Math.sin(a) * r;
                double localZ = Math.cos(a) * r;
                double rolledX = localX * Math.cos(rollRad);
                double rolledY = localX * Math.sin(rollRad);
                Vec3 p = e.position().add(fx * localZ + rx * rolledX, 0.82 + rolledY, fz * localZ + rz * rolledX);
                boolean warm = p2 || e.getBladeStyle() != LunarCrescentWaveEntity.BLADE_LOW_JUMP;
                LunarIllusionerParticles.spawnStar(p, new Vec3(0, 0.05, 0), 0.24F, 0.02F, 10,
                        warm ? CataclysmLunarVfx.MAGENTA_R : CataclysmLunarVfx.CYAN_R,
                        warm ? CataclysmLunarVfx.MAGENTA_G : CataclysmLunarVfx.CYAN_G, 1.0F, 0.88F, 0.93F, 0.0F);
            } else if (mode == LunarCrescentWaveEntity.MODE_MOON_CHAKRAM) {
                double ang = e.tickCount * 0.72;
                Vec3 p = e.position().add(Math.cos(ang) * r, 0.45, Math.sin(ang) * r);
                Vec3 tan = new Vec3(-Math.sin(ang) * 0.25, 0.04, Math.cos(ang) * 0.25);
                LunarIllusionerParticles.spawnNeedle(p, tan, 0.048F, 4.4F, 10,
                        CataclysmLunarVfx.MAGENTA_R, CataclysmLunarVfx.MAGENTA_G, 1.0F, 0.92F, 0.93F, 0.0F);
            } else if (mode == LunarCrescentWaveEntity.MODE_FALLING_MOON
                    || mode == LunarCrescentWaveEntity.MODE_TWIN_FULL_MOON
                    || mode == LunarCrescentWaveEntity.MODE_TWIN_DARK_MOON) {
                boolean fullIce = (mode == LunarCrescentWaveEntity.MODE_TWIN_FULL_MOON);
                float cr = fullIce ? CataclysmLunarVfx.CYAN_R : CataclysmLunarVfx.MAGENTA_R;
                float cg = fullIce ? CataclysmLunarVfx.CYAN_G : CataclysmLunarVfx.MAGENTA_G;
                for (int i = 0; i < 2; i++) {
                    double ang = Math.random() * Mth.TWO_PI;
                    double dist = r * (1.25 + Math.random() * 1.15);
                    Vec3 p = e.position().add(Math.cos(ang) * dist, (Math.random() - 0.5) * r * 1.0, Math.sin(ang) * dist);
                    Vec3 pull = e.position().subtract(p).normalize().scale(mode == LunarCrescentWaveEntity.MODE_FALLING_MOON ? 0.52 : 0.18);
                    LunarIllusionerParticles.spawnNeedle(p, pull, 0.052F, 4.8F, 12, cr, cg, 1.0F, 0.92F, 0.95F, 0.0F);
                }
            } else if (mode == LunarCrescentWaveEntity.MODE_ORBITAL_SATELLITE && e.tickCount % 3 == 0) {
                float cr = p2 ? CataclysmLunarVfx.MAGENTA_R : CataclysmLunarVfx.CYAN_R;
                float cg = p2 ? CataclysmLunarVfx.MAGENTA_G : CataclysmLunarVfx.CYAN_G;
                LunarIllusionerParticles.spawnStar(e.position(),
                        new Vec3((Math.random() - 0.5) * 0.06, 0.05 + Math.random() * 0.04, (Math.random() - 0.5) * 0.06),
                        0.20F, 0.02F, 12, cr, cg, 1.0F, 0.88F, 0.94F, 0.0F);
            }
        }
    }
}

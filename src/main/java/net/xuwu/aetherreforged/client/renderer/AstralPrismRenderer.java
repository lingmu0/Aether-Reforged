package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.client.vfx.CataclysmLunarVfx;
import net.xuwu.aetherreforged.client.vfx.GuardianStateVfx;
import net.xuwu.aetherreforged.client.vfx.LunarEldenParticles;
import net.xuwu.aetherreforged.client.vfx.LunarIllusionerParticles;
import net.xuwu.aetherreforged.client.vfx.LunarMirrorWaterRenderer;
import net.xuwu.aetherreforged.client.vfx.LunarShaderCompat;
import net.xuwu.aetherreforged.client.vfx.LunarSpellShaders;
import net.xuwu.aetherreforged.client.vfx.LunarVoxelFx;
import net.xuwu.aetherreforged.client.vfx.LunarVoxelMeshes;
import net.xuwu.aetherreforged.entity.lunar.AstralLunarisEntity;
import net.xuwu.aetherreforged.entity.lunar.AstralPrismEntity;
import net.xuwu.aetherreforged.entity.lunar.LunarCrescentWaveEntity;
import net.xuwu.aetherreforged.worldgen.lunar.LunarExpanseManager;
import org.joml.Matrix4f;

import java.util.List;
import java.util.WeakHashMap;

/**
 * Renderer for the 4 Breakable Total Eclipse Corner Mirrors (大招四角星镜) &amp; 6 Hexagonal Catalyst Nodes:
 * <ul>
 *   <li><b>4 Total Eclipse Corners ({@code !isCatalyst()})</b>: Floating Shader-powered <b>Astral Celestial Mirrors</b>
 *       ({@link LunarSpellShaders#MODE_ASTRAL_MIRROR} + translucent glowing outer bezel {@link LunarSpellShaders#MODE_MOON_CUBE_OUTER}),
 *       angled obliquely upward ({@code 32°..48°}) facing directly toward Astral Lunaris &amp; the descending Eclipse Moon Cube,
 *       with a parallel tilted Illusioner Vector Ring, focal 4-pointed Star-Flare, and charging laser + plasma arc shooting
 *       straight off the mirror surface!</li>
 *   <li><b>6 Hexagonal Catalyst Nodes ({@code isCatalyst()})</b>: Sleek obsidian-astral neon-edged crystal prisms
 *       linked by crackling hexagonal fence beams.</li>
 * </ul>
 */
public class AstralPrismRenderer extends EntityRenderer<AstralPrismEntity> {
    private static final WeakHashMap<AstralPrismEntity, Integer> LAST_EMIT = new WeakHashMap<>();

    public AstralPrismRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public ResourceLocation getTextureLocation(AstralPrismEntity entity) {
        return LunarEldenParticles.CARIAN_CRYSTAL;
    }

    @Override
    public boolean shouldRender(AstralPrismEntity entity, Frustum camera, double camX, double camY, double camZ) {
        return entity.distanceToSqr(camX, camY, camZ) <= 128.0 * 128.0;
    }

    @Override
    public void render(AstralPrismEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        if (entity.isShattered() || LunarShaderCompat.isRenderingShadowPass()) return;
        if (entity.isGuardianRelay()) {
            GuardianStateVfx.relay(entity, poseStack.last().pose(), partialTick);
            return;
        }
        float t = entity.tickCount + partialTick;
        float timeSec = t * 0.05F;
        boolean charging = entity.isCharging();
        boolean catalyst = entity.isCatalyst();
        float hp = entity.getPrismHealthRatio();
        float scale = (charging || catalyst) ? (1.0F + 0.04F * Mth.sin(t * 0.30F)) : 0.88F;

        float cr = catalyst ? CataclysmLunarVfx.MAGENTA_R : (charging ? CataclysmLunarVfx.VIOLET_R : CataclysmLunarVfx.CYAN_R);
        float cg = catalyst ? CataclysmLunarVfx.MAGENTA_G : (charging ? CataclysmLunarVfx.VIOLET_G : CataclysmLunarVfx.CYAN_G);

        if (!Minecraft.getInstance().isPaused() && !LunarMirrorWaterRenderer.isRenderingMirror()) {
            Integer prev = LAST_EMIT.get(entity);
            if (prev == null || prev != entity.tickCount) {
                LAST_EMIT.put(entity, entity.tickCount);
                if ((charging || catalyst) && entity.tickCount % 3 == 0) {
                    double ang = t * 0.25 + entity.getSlotIndex();
                    Vec3 p = entity.position().add(Math.cos(ang) * 1.1, 1.55 + Math.random() * 0.8, Math.sin(ang) * 1.1);
                    LunarIllusionerParticles.spawnStar(p, new Vec3(-Math.sin(ang) * 0.04, 0.08, Math.cos(ang) * 0.04),
                            0.22F, 0.02F, 14, cr, cg, 1.0F, 0.90F, 0.95F, 0.0F);
                }
            }
        }

        if (catalyst) {
            renderCatalystCrystal(entity, partialTick, poseStack, timeSec, t, scale, hp, cr, cg);
            renderCatalystFenceBeam(entity, partialTick, poseStack, timeSec, t);
        } else {
            Vec3 mirrorCenter = new Vec3(0.0, 2.05 + 0.14 * Mth.sin(t * 0.11F + entity.getSlotIndex() * 1.4F), 0.0);
            Vec3 aimDir = computeObliqueUpwardBossNormal(entity, partialTick, mirrorCenter);
            renderEclipseCornerMirror(poseStack, mirrorCenter, aimDir, timeSec, t, scale, hp, charging, cr, cg);
            if (charging) {
                renderEclipseChargingBeam(entity, partialTick, poseStack, mirrorCenter, aimDir, timeSec, t);
            }
        }
    }

    /**
     * Computes the exact unit normal for each of the 4 Total Eclipse corner mirrors:
     * faces horizontally straight toward Astral Lunaris (falling back to arena center) and tilts
     * unmistakably <b>obliquely upward (32°..48°)</b> toward the Boss &amp; descending Eclipse Moon Cube!
     */
    private static Vec3 computeObliqueUpwardBossNormal(AstralPrismEntity entity, float pt, Vec3 mirrorLocalCenter) {
        Vec3 myPos = new Vec3(
                Mth.lerp(pt, entity.xo, entity.getX()),
                Mth.lerp(pt, entity.yo, entity.getY()),
                Mth.lerp(pt, entity.zo, entity.getZ()));
        Vec3 mirrorWorld = myPos.add(mirrorLocalCenter);

        Vec3 bossPos = null;
        List<AstralLunarisEntity> bosses = entity.level().getEntitiesOfClass(
                AstralLunarisEntity.class, new AABB(myPos, myPos).inflate(56.0), AstralLunarisEntity::isAlive);
        if (!bosses.isEmpty()) {
            AstralLunarisEntity b = bosses.get(0);
            bossPos = new Vec3(Mth.lerp(pt, b.xo, b.getX()), Mth.lerp(pt, b.yo, b.getY()) + 2.4, Mth.lerp(pt, b.zo, b.getZ()));
        }

        Vec3 moonPos = null;
        List<LunarCrescentWaveEntity> moons = entity.level().getEntitiesOfClass(
                LunarCrescentWaveEntity.class, new AABB(myPos, myPos).inflate(56.0),
                m -> m.isAlive() && m.getMode() == LunarCrescentWaveEntity.MODE_FALLING_MOON);
        if (!moons.isEmpty()) {
            LunarCrescentWaveEntity m = moons.get(0);
            moonPos = new Vec3(Mth.lerp(pt, m.xo, m.getX()), Mth.lerp(pt, m.yo, m.getY()), Mth.lerp(pt, m.zo, m.getZ()));
        }

        double tx, tz;
        if (bossPos != null) {
            tx = bossPos.x;
            tz = bossPos.z;
        } else if (moonPos != null) {
            tx = moonPos.x;
            tz = moonPos.z;
        } else {
            int slot = LunarExpanseManager.nearestSlotIndex(myPos.x);
            tx = LunarExpanseManager.slotOriginX(slot) + 0.5;
            tz = 0.5;
        }

        double dx = tx - mirrorWorld.x;
        double dz = tz - mirrorWorld.z;
        double horiz = Math.hypot(dx, dz);
        double hx = horiz > 0.05 ? dx / horiz : 0.0;
        double hz = horiz > 0.05 ? dz / horiz : 1.0;

        // Track elevated Boss / descending Eclipse Moon angle, strictly clamped to oblique upward [32°, 48°]!
        double targetY = moonPos != null ? moonPos.y : (bossPos != null ? bossPos.y + 11.0 : mirrorWorld.y + 14.0);
        double dy = targetY - mirrorWorld.y;
        double rawPitch = Math.atan2(dy, Math.max(4.0, horiz));
        double elevRad = Mth.clamp((float) rawPitch, (float) Math.toRadians(32.0), (float) Math.toRadians(48.0));

        double cosE = Math.cos(elevRad);
        double sinE = Math.sin(elevRad);
        return new Vec3(hx * cosE, sinE, hz * cosE).normalize();
    }

    /**
     * Renders one floating Shader-powered Astral Celestial Mirror angled obliquely upward toward the Boss!
     */
    private static void renderEclipseCornerMirror(PoseStack poseStack, Vec3 mirrorCenter, Vec3 aimDir,
                                                  float timeSec, float t, float scale, float hp,
                                                  boolean charging, float cr, float cg) {
        poseStack.pushPose();
        Matrix4f baseM = poseStack.last().pose();
        Matrix4f mirrorM = LunarVoxelFx.axisMatrix(baseM, mirrorCenter, aimDir, 1.0F);

        float halfW = 1.48F * scale;
        float halfH = 1.92F * scale;
        float halfDepth = 0.085F;

        // 1. Solid Depth-Masked Reflective Astral Mirror Slab (parallax starfield + silver sweep + focal ripples!)
        LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_ASTRAL_MIRROR, timeSec, 0.96F,
                false, true, true, buf ->
                        LunarVoxelMeshes.astralMirrorSlab(buf, mirrorM, halfW, halfH, halfDepth,
                                charging ? CataclysmLunarVfx.MAGENTA_R : CataclysmLunarVfx.CYAN_R,
                                charging ? CataclysmLunarVfx.MAGENTA_G : CataclysmLunarVfx.CYAN_G, 1.00F, 0.98F));

        // 2. Outer Translucent Glowing Plasma-Glass Mirror Frame Bezel wrapping the Mirror!
        LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_MOON_CUBE_OUTER, timeSec, 0.94F,
                false, false, false, buf ->
                        LunarVoxelMeshes.astralMirrorSlab(buf, mirrorM, halfW + 0.14F, halfH + 0.14F, halfDepth + 0.048F,
                                CataclysmLunarVfx.CYAN_R, CataclysmLunarVfx.CYAN_G, 1.00F, 0.90F));

        // 3. 4 Sleek Floating Corner Bracket Accents framing the Mirror Silhouette
        LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_CRYSTAL_PRISM, timeSec, 0.94F,
                false, true, true, buf -> {
                    float bx = halfW + 0.22F;
                    float by = halfH + 0.22F;
                    float[][] corners = {{-bx, -by}, {bx, -by}, {bx, by}, {-bx, by}};
                    for (float[] c : corners) {
                        Matrix4f cm = new Matrix4f(mirrorM).translate(c[0], c[1], 0.02F).rotateZ(Mth.PI * 0.25F);
                        LunarVoxelMeshes.box(buf, cm, -0.14F, -0.14F, -0.09F, 0.14F, 0.14F, 0.09F,
                                charging ? 0.56F : 0.20F, charging ? 0.22F : 0.72F, 0.98F, 0.96F);
                    }
                });

        // 4. Parallel Tilted Illusioner Razor Vector Rings hovering right in front of the Mirror Face + Ground Anchor Ring!
        float ringScale = (0.88F + 0.22F * hp) * scale;
        LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_VECTOR_RING, timeSec, 0.88F, true, buf -> {
            // Front focal ring parallel to the obliquely-upward mirror plane!
            Matrix4f frontRing = new Matrix4f(mirrorM).translate(0, 0, 0.24F).rotateX(Mth.HALF_PI);
            LunarVoxelMeshes.vectorRingQuad(buf, frontRing, 1.38F * ringScale, cr, cg, 1.0F, 0.94F);
            LunarVoxelMeshes.vectorRingQuad(buf, frontRing, 0.78F * ringScale,
                    CataclysmLunarVfx.CYAN_R, CataclysmLunarVfx.CYAN_G, 1.0F, 0.82F);

            // Subtle ground reflection ring anchored on the Mirror Sea beneath the mirror
            Matrix4f groundM = new Matrix4f(baseM).translate(0, 0.08F, 0);
            LunarVoxelMeshes.vectorRingQuad(buf, groundM, 1.95F * scale, cr, cg, 1.0F, 0.82F);
        });

        // 5. Blazing 4-Pointed Diamond Focal Star-Flare right at the mirror's reflective center!
        Vec3 focal = mirrorCenter.add(aimDir.scale(0.18));
        LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_STAR_FLARE, timeSec, 0.94F, true, buf ->
                LunarVoxelMeshes.starFlareBillboard(buf, baseM, (float) focal.x, (float) focal.y, (float) focal.z,
                        charging ? 1.32F : 0.84F, t * 0.07F,
                        charging ? CataclysmLunarVfx.MAGENTA_R : CataclysmLunarVfx.CYAN_R,
                        charging ? CataclysmLunarVfx.MAGENTA_G : CataclysmLunarVfx.CYAN_G, 1.0F, 0.96F));

        poseStack.popPose();
    }

    private static void renderCatalystCrystal(AstralPrismEntity entity, float pt, PoseStack poseStack,
                                              float timeSec, float t, float scale, float hp, float cr, float cg) {
        poseStack.pushPose();
        Matrix4f baseM = poseStack.last().pose();
        float spin = t * 0.055F + entity.getSlotIndex() * 1.1F;
        float cy = 1.65F + 0.14F * Mth.sin(t * 0.12F + entity.getSlotIndex() * 1.1F);
        float ringScale = (0.85F + 0.35F * hp) * scale;

        LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_CRYSTAL_PRISM, timeSec, 0.94F, false, buf -> {
            Matrix4f coreM = new Matrix4f(baseM).translate(0, cy, 0).rotateY(spin);
            LunarVoxelMeshes.octaCrystal(buf, coreM, 0.54F * scale, 1.34F * scale, 0.54F * scale,
                    0.44F, 0.16F, 0.96F, 0.96F);
        });
        LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_VECTOR_RING, timeSec, 0.88F, true, buf -> {
            Matrix4f r1 = new Matrix4f(baseM).translate(0, cy, 0).rotateX(1.08F).rotateZ(spin * 1.1F);
            LunarVoxelMeshes.vectorRingQuad(buf, r1, 1.18F * ringScale, cr, cg, 1.0F, 0.94F);
            Matrix4f r2 = new Matrix4f(baseM).translate(0, cy, 0).rotateZ(1.12F).rotateX(-spin * 1.4F);
            LunarVoxelMeshes.vectorRingQuad(buf, r2, 1.42F * ringScale,
                    CataclysmLunarVfx.CYAN_R, CataclysmLunarVfx.CYAN_G, 1.0F, 0.84F);
            Matrix4f gM = new Matrix4f(baseM).translate(0, 0.08F, 0);
            LunarVoxelMeshes.vectorRingQuad(buf, gM, 1.85F * scale, cr, cg, 1.0F, 0.88F);
        });
        LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_STAR_FLARE, timeSec, 0.94F, true, buf ->
                LunarVoxelMeshes.starFlareBillboard(buf, baseM, 0, cy + 1.40F * scale, 0,
                        1.15F, spin, cr, cg, 1.0F, 0.95F));
        poseStack.popPose();
    }

    private void renderEclipseChargingBeam(AstralPrismEntity entity, float pt, PoseStack poseStack,
                                           Vec3 mirrorCenter, Vec3 aimDir, float timeSec, float t) {
        Vec3 myPos = new Vec3(
                Mth.lerp(pt, entity.xo, entity.getX()),
                Mth.lerp(pt, entity.yo, entity.getY()),
                Mth.lerp(pt, entity.zo, entity.getZ()));
        List<LunarCrescentWaveEntity> moons = entity.level().getEntitiesOfClass(
                LunarCrescentWaveEntity.class,
                new AABB(myPos, myPos).inflate(44.0),
                m -> m.isAlive() && m.getMode() == LunarCrescentWaveEntity.MODE_FALLING_MOON);
        if (moons.isEmpty()) return;

        LunarCrescentWaveEntity moon = moons.get(0);
        Vec3 targetPos = new Vec3(
                Mth.lerp(pt, moon.xo, moon.getX()),
                Mth.lerp(pt, moon.yo, moon.getY()),
                Mth.lerp(pt, moon.zo, moon.getZ()));
        Vec3 startLocal = mirrorCenter.add(aimDir.scale(0.14));
        Vec3 endLocal = targetPos.subtract(myPos);
        Vec3 delta = endLocal.subtract(startLocal);
        float len = (float) delta.length();
        if (len < 0.5F) return;

        poseStack.pushPose();
        Matrix4f baseM = poseStack.last().pose();
        Matrix4f axis = LunarVoxelFx.axisMatrix(baseM, startLocal, delta, len);
        Vec3 camLocal = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(myPos);
        int seed = entity.getId() * 19 + ((int) (t * 0.65F)) * 13;
        LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_SILK_RIBBON, timeSec, 0.88F, true, buf -> {
            float vRep = Math.max(2.5F, len * 0.28F);
            LunarVoxelMeshes.laserBeamPlanes(buf, axis, 0, len, 0.22F, 0.16F, 3, t * 0.22F, 0, vRep * 1.4F,
                    CataclysmLunarVfx.MAGENTA_R, CataclysmLunarVfx.MAGENTA_G, 1.0F, 0.94F);
            LunarVoxelMeshes.helicalRibbon(buf, axis, 0.2F, len, 0.44F, 0.34F, 0.10F,
                    Math.max(2.5F, len * 0.16F), -t * 0.52F, 28,
                    CataclysmLunarVfx.CYAN_R, CataclysmLunarVfx.CYAN_G, 1.0F, 0.84F);
            LunarVoxelMeshes.plasmaLightningArcWithCam(buf, baseM, camLocal, startLocal, endLocal, 0.14F, 12, 0.48F, seed, false,
                    CataclysmLunarVfx.CYAN_R, CataclysmLunarVfx.CYAN_G, 1.0F,
                    CataclysmLunarVfx.MAGENTA_R, CataclysmLunarVfx.MAGENTA_G, 1.0F, 0.86F);
        });
        poseStack.popPose();
    }

    private void renderCatalystFenceBeam(AstralPrismEntity entity, float pt, PoseStack poseStack, float timeSec, float t) {
        int nextSlot = (entity.getSlotIndex() + 1) % 6;
        Vec3 myPos = new Vec3(
                Mth.lerp(pt, entity.xo, entity.getX()),
                Mth.lerp(pt, entity.yo, entity.getY()),
                Mth.lerp(pt, entity.zo, entity.getZ()));
        List<AstralPrismEntity> neighbors = entity.level().getEntitiesOfClass(
                AstralPrismEntity.class,
                new AABB(myPos, myPos).inflate(36.0),
                p -> p != entity && p.isAlive() && !p.isShattered() && p.isCatalyst() && p.getSlotIndex() == nextSlot);
        if (neighbors.isEmpty()) return;

        AstralPrismEntity other = neighbors.get(0);
        Vec3 otherPos = new Vec3(
                Mth.lerp(pt, other.xo, other.getX()),
                Mth.lerp(pt, other.yo, other.getY()),
                Mth.lerp(pt, other.zo, other.getZ()));
        Vec3 startLocal = new Vec3(0.0, 1.65, 0.0);
        Vec3 endLocal = otherPos.subtract(myPos).add(0.0, 1.65, 0.0);
        Vec3 delta = endLocal.subtract(startLocal);
        float len = (float) delta.length();
        if (len < 0.5F) return;

        poseStack.pushPose();
        Matrix4f baseM = poseStack.last().pose();
        Matrix4f axis = LunarVoxelFx.axisMatrix(baseM, startLocal, delta, len);
        Vec3 camLocal = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(myPos);
        int seed = entity.getId() * 29 + ((int) (t * 0.70F)) * 17;
        LunarSpellShaders.drawImmediate(LunarSpellShaders.MODE_SILK_RIBBON, timeSec, 0.88F, true, buf -> {
            float vRep = Math.max(2.0F, len * 0.30F);
            LunarVoxelMeshes.laserBeamPlanes(buf, axis, 0, len, 0.16F, 0.16F, 3, t * 0.25F, 0, vRep * 1.4F,
                    CataclysmLunarVfx.MAGENTA_R, CataclysmLunarVfx.MAGENTA_G, 1.0F, 0.92F);
            LunarVoxelMeshes.plasmaLightningArcWithCam(buf, baseM, camLocal, startLocal, endLocal, 0.11F, 10, 0.38F, seed, false,
                    CataclysmLunarVfx.CYAN_R, CataclysmLunarVfx.CYAN_G, 1.0F,
                    CataclysmLunarVfx.VIOLET_R, CataclysmLunarVfx.VIOLET_G, 1.0F, 0.82F);
        });
        poseStack.popPose();
    }
}

package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.client.vfx.AstralRiftTransition;
import net.xuwu.aetherreforged.client.vfx.LunarFinale;
import net.xuwu.aetherreforged.client.vfx.LunarShaderCompat;
import net.xuwu.aetherreforged.worldgen.lunar.AetherTimeHelper;
import net.xuwu.aetherreforged.worldgen.lunar.StarCircuit;
import net.xuwu.aetherreforged.worldgen.lunar.StarTrials;
import net.xuwu.aetherreforged.worldgen.lunar.AstralRiftBlockEntity;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Renders the sleek, non-pixel, feathered spatial tear portal (苍月星隙) in the exact same
 * smooth atmospheric art style as AstralRiftTransition:
 * - Zero voxel rings, zero cubes, zero hard polygon outlines!
 * - High-resolution 36-strip undulating spatial fissure with soft fade-to-zero glacial-cyan aura,
 *   deep nocturnal-teal cosmos interior, crisp pinpoint starlight & mirror stars, a per-strip
 *   almond-clipped 50/50 pale jade-silver Full Moon + misty water horizon, blazing feathered
 *   ice-white crystal lips, and silky needle lens-flares at the top & bottom tips.
 * - Drawn in strict back-to-front painter's order during RenderLevelStageEvent.Stage.AFTER_PARTICLES
 *   so the Full Moon inside the tear is never occluded and the 3D-to-2D baton pass at HANDOFF_RAW
 *   is geometrically and visually seamless.
 */
public class AstralRiftBlockEntityRenderer implements BlockEntityRenderer<AstralRiftBlockEntity> {
    public static final float PORTAL_CENTER_Y = 1.72F;

    private static final ResourceLocation MOON_TEX =
            ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "textures/environment/astral_full_moon.png");
    private static final int STRIPS = AstralRiftTransition.TEAR_STRIPS;

    private record QueuedRift(BlockPos pos, boolean returnRift) {}

    private static final List<QueuedRift> QUEUED_RIFTS = new ArrayList<>();

    private static final int STAR_N = 44;
    private static final float[] STAR_NX = new float[STAR_N];
    private static final float[] STAR_NY = new float[STAR_N]; // 0.05..0.94 (upper sky half, mirrored below!)
    private static final float[] STAR_R = new float[STAR_N];
    private static final float[] STAR_P = new float[STAR_N];

    static {
        Random r = new Random(0x5A17B00CL);
        for (int i = 0; i < STAR_N; i++) {
            STAR_NX[i] = (r.nextFloat() * 2.0F - 1.0F) * 0.92F;
            STAR_NY[i] = 0.06F + r.nextFloat() * 0.86F;
            STAR_R[i] = 0.011F + r.nextFloat() * 0.014F;
            STAR_P[i] = r.nextFloat() * Mth.TWO_PI;
        }
    }

    public AstralRiftBlockEntityRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(AstralRiftBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (LunarShaderCompat.isRenderingShadowPass()) return;
        BlockPos immutable = be.getBlockPos().immutable();
        for (QueuedRift q : QUEUED_RIFTS) {
            if (q.pos.equals(immutable)) return;
        }
        QUEUED_RIFTS.add(new QueuedRift(immutable, be.isReturnRift()));
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    public static void clearQueue() {
        QUEUED_RIFTS.clear();
    }

    /**
     * Renders all visible Astral Rifts in strict painter's order during AFTER_PARTICLES
     * (after terrain, mirror water, and particles), ensuring crystal-clear transparency and
     * exact MVP screen projection for seamless 3D -> 2D rift expansion!
     */
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (LunarShaderCompat.isRenderingShadowPass() || LunarShaderCompat.shouldDeferToAfterLevel()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (LunarFinale.isVoid(level)) return; // Draw after the black background in LunarShaderCompat.
        if (level == null) {
            QUEUED_RIFTS.clear();
            return;
        }
        float partialTick = event.getPartialTick();
        renderQueuedRifts(level, event.getCamera(), partialTick, event.getPoseStack(),
                RenderSystem.getModelViewMatrix(), event.getProjectionMatrix());
    }

    /** Renders all queued Astral Rifts (at AFTER_PARTICLES vanilla or AFTER_LEVEL under Iris shaderpacks). */
    public static void renderQueuedRifts(ClientLevel level, Camera camera, float partialTick,
                                         PoseStack poseStack, Matrix4f modelView, Matrix4f projection) {
        // Always keep the actively expanding rift in the list even if frustum-edge culling skipped its BER
        BlockPos activePos = AstralRiftTransition.getActiveRiftPos();
        if (activePos != null) {
            boolean alreadyQueued = false;
            for (QueuedRift q : QUEUED_RIFTS) {
                if (q.pos.equals(activePos)) {
                    alreadyQueued = true;
                    break;
                }
            }
            if (!alreadyQueued && camera.getPosition().distanceToSqr(
                    activePos.getX() + 0.5, activePos.getY() + PORTAL_CENTER_Y, activePos.getZ() + 0.5) < 64.0 * 64.0) {
                QUEUED_RIFTS.add(new QueuedRift(activePos, !AstralRiftTransition.isEnteringLunar()));
            }
        }

        if (QUEUED_RIFTS.isEmpty()) return;

        float waveTime = AstralRiftTransition.getSharedWaveTime(level, partialTick);
        Vec3 cam = camera.getPosition();

        // Sort back-to-front by distance to camera if multiple rifts are visible
        if (QUEUED_RIFTS.size() > 1) {
            QUEUED_RIFTS.sort((a, b) -> {
                double da = cam.distanceToSqr(a.pos.getX() + 0.5, a.pos.getY() + PORTAL_CENTER_Y, a.pos.getZ() + 0.5);
                double db = cam.distanceToSqr(b.pos.getX() + 0.5, b.pos.getY() + PORTAL_CENTER_Y, b.pos.getZ() + 0.5);
                return Double.compare(db, da);
            });
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        try {
            for (QueuedRift qr : QUEUED_RIFTS) {
                renderSingleRift(level, qr.pos, qr.returnRift, cam, partialTick, waveTime, poseStack, modelView, projection);
            }
        } finally {
            QUEUED_RIFTS.clear();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void renderSingleRift(ClientLevel level, BlockPos pos, boolean returnRift,
                                         Vec3 cam, float partialTick, float waveTime,
                                         PoseStack poseStack, Matrix4f modelView, Matrix4f projection) {
        float alpha = returnRift ? LunarFinale.riftAlpha(level, partialTick) : 1.0F;
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        boolean ready = returnRift || (AetherTimeHelper.isNight(level)
                && StarTrials.view(level, pos.subtract(StarCircuit.RIFT)).open());
        boolean isActive = AstralRiftTransition.isActiveRift(pos);
        float raw = isActive ? AstralRiftTransition.getWorldRiftExpansion(pos, partialTick) : 0.0F;
        float handoff = AstralRiftTransition.HANDOFF_RAW;

        // Smooth ease for 3D widening phase (0.00 -> HANDOFF_RAW)
        float surgeLinear = isActive ? Mth.clamp(raw / handoff, 0.0F, 1.0F) : 0.0F;
        float surge = surgeLinear * surgeLinear * (3.0F - 2.0F * surgeLinear);

        float pulse = 1.0F + 0.045F * Mth.sin(waveTime * 0.09F);
        float idleHalfH = (ready ? 1.48F : 1.32F) * pulse;
        float idleHalfW = (ready ? 0.44F : 0.14F) * pulse;
        // Keep 3D swell compact before early handoff to fullscreen 2D overlay so ceiling/floor/hotbar never clip the tips!
        float halfH = Mth.lerp(surge, idleHalfH, 1.66F);
        float maxHalfW = Mth.lerp(surge, idleHalfW, 0.62F);
        float moonHalf = halfH * AstralRiftTransition.MOON_HEIGHT_RATIO;

        float bob = returnRift && LunarFinale.isVoid(level) ? 0.0F
                : 0.055F * Mth.sin(waveTime * 0.055F) * (1.0F - surge);
        double wx = pos.getX() + 0.5;
        double wy = pos.getY() + PORTAL_CENTER_Y + bob;
        double wz = pos.getZ() + 0.5;

        poseStack.pushPose();
        poseStack.translate(wx - cam.x, wy - cam.y, wz - cam.z);

        // Smooth horizontal billboard toward viewer so the tear always faces the player cleanly
        double dx = cam.x - wx;
        double dz = cam.z - wz;
        float yaw = (float) Math.atan2(dx, dz);
        poseStack.mulPose(Axis.YP.rotation(yaw));
        Matrix4f mat = poseStack.last().pose();

        // Project exact live 3D portal silhouette into normalized screen coordinates for the 2D baton pass!
        if (isActive) {
            projectRiftToScreen(modelView, projection, mat, maxHalfW, halfH, moonHalf, raw >= handoff);
            if (raw >= handoff) {
                // Clean single-frame baton pass: 2D AstralRiftTransition takes over at exact projected pixel coords!
                poseStack.popPose();
                return;
            }
        }

        // Disable depth test immediately once transition starts so sanctuary floor/ceiling never clip top & bottom tips!
        if (isActive) {
            RenderSystem.disableDepthTest();
        } else {
            RenderSystem.enableDepthTest();
        }

        // Precompute the exact 36-strip smooth undulating almond contour (shared formula with AstralRiftTransition!)
        float[] ys = new float[STRIPS + 1];
        float[] halfWs = new float[STRIPS + 1];
        float jagFrac = AstralRiftTransition.IDLE_JAG_FRAC;
        for (int i = 0; i <= STRIPS; i++) {
            float f = i / (float) STRIPS; // 0 = top (+halfH), 1 = bottom (-halfH)
            ys[i] = Mth.lerp(f, halfH, -halfH);
            halfWs[i] = AstralRiftTransition.computeTearHalfWidth(f, maxHalfW, waveTime, jagFrac, 0.0F);
        }

        int glowRgb = ready ? (returnRift ? 0x8CE8FF : 0x52E2FF) : 0xFFCE68;
        int coreRgb = ready ? 0xECFCFF : 0xFFF4CC;
        Tesselator tess = Tesselator.getInstance();

        // -------------------------------------------------------------------------
        // LAYER 1: Wide silky feathered outer atmospheric aura (additive, fades to alpha=0!)
        // -------------------------------------------------------------------------
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder aura = tess.getBuilder();
        aura.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float outerSpread = (ready ? 0.44F : 0.22F) * (1.0F + surge * 0.75F);
        int auraEdgeCol = ((int) ((ready ? 105.0F : 76.0F) * (1.0F + surge * 0.35F)) << 24) | glowRgb;
        int auraZeroCol = glowRgb; // alpha = 0!
        for (int i = 0; i < STRIPS; i++) {
            float f0 = i / (float) STRIPS;
            float f1 = (i + 1) / (float) STRIPS;
            float tap0 = 0.22F + 0.78F * Mth.sin(f0 * Mth.PI);
            float tap1 = 0.22F + 0.78F * Mth.sin(f1 * Mth.PI);
            float o0 = outerSpread * tap0;
            float o1 = outerSpread * tap1;
            // Left outer fade (alpha 0 -> auraEdgeCol)
            addRibbon3D(aura, mat, -halfWs[i] - o0, -halfWs[i], -halfWs[i + 1] - o1, -halfWs[i + 1],
                    ys[i], ys[i + 1], auraZeroCol, auraEdgeCol);
            // Right outer fade (auraEdgeCol -> alpha 0)
            addRibbon3D(aura, mat, halfWs[i], halfWs[i] + o0, halfWs[i + 1], halfWs[i + 1] + o1,
                    ys[i], ys[i + 1], auraEdgeCol, auraZeroCol);
        }
        drawMesh(aura);

        // -------------------------------------------------------------------------
        // LAYER 2: Deep nocturnal-teal cosmos interior (exact match to AstralRiftTransition!)
        // -------------------------------------------------------------------------
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder interior = tess.getBuilder();
        interior.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < STRIPS; i++) {
            int c0 = interiorColorAtY(ys[i], halfH, ready, returnRift, 250);
            int c1 = interiorColorAtY(ys[i + 1], halfH, ready, returnRift, 250);
            interior.vertex(mat, -halfWs[i],     ys[i],     0.0F).color(c0).endVertex();
            interior.vertex(mat, -halfWs[i + 1], ys[i + 1], 0.0F).color(c1).endVertex();
            interior.vertex(mat,  halfWs[i + 1], ys[i + 1], 0.0F).color(c1).endVertex();
            interior.vertex(mat,  halfWs[i],     ys[i],     0.0F).color(c0).endVertex();
        }
        drawMesh(interior);

        // -------------------------------------------------------------------------
        // LAYER 3: Crisp delicate pinpoint stars & mirror reflections strictly masked inside the tear
        // -------------------------------------------------------------------------
        if (ready) {
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder stars = tess.getBuilder();
            stars.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < STAR_N; i++) {
                float sx = STAR_NX[i] * maxHalfW;
                float sySky = STAR_NY[i] * halfH;
                float tw = 0.48F + 0.52F * Mth.sin(waveTime * 0.12F + STAR_P[i]);
                int rgb = (i % 5 == 0) ? 0x98ECF4 : 0xF0FAFC;
                float sr = STAR_R[i] * (1.0F + surge * 0.35F);

                for (int pass = 0; pass < 2; pass++) {
                    float sy = pass == 0 ? sySky : -sySky;
                    float f = Mth.clamp((halfH - sy) / (2.0F * halfH), 0.0F, 1.0F);
                    int idx = Mth.clamp((int) (f * STRIPS), 0, STRIPS);
                    float edgeLimit = halfWs[idx] - sr - 0.02F;
                    if (edgeLimit <= 0.0F || Math.abs(sx) > edgeLimit) continue;
                    int sa = Mth.clamp((int) (tw * (pass == 0 ? 230.0F : 135.0F)), 0, 255);
                    int col = (sa << 24) | rgb;
                    // Smooth pinpoint diamond star (non-blocky!)
                    stars.vertex(mat, sx,      sy + sr * 1.25F, 0.0F).color(col).endVertex();
                    stars.vertex(mat, sx - sr, sy,              0.0F).color(col).endVertex();
                    stars.vertex(mat, sx,      sy - sr * 1.25F, 0.0F).color(col).endVertex();
                    stars.vertex(mat, sx + sr, sy,              0.0F).color(col).endVertex();
                }
            }
            drawMesh(stars);
        }

        // -------------------------------------------------------------------------
        // LAYER 4: Per-strip almond-clipped 50/50 pale jade-silver Full Moon + feathered horizon mist!
        // -------------------------------------------------------------------------
        if (ready && !returnRift) {
            renderAlmondClippedMoon3D(tess, mat, ys, halfWs, moonHalf, 1.0F);
        } else if (returnRift) {
            // Serene celestial Aether horizon mist inside the Return Rift
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder mist = tess.getBuilder();
            mist.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            float mh = halfH * 0.24F;
            int mMid = (105 << 24) | 0xC8F4FF;
            int mZero = 0x00C8F4FF;
            addHorizontalMistClipped3D(mist, mat, ys, halfWs, 0.0F, mh, mMid, mZero);
            addHorizontalMistClipped3D(mist, mat, ys, halfWs, -mh, 0.0F, mZero, mMid);
            drawMesh(mist);
        }

        // -------------------------------------------------------------------------
        // LAYER 5: Blazing 3-ribbon feathered additive crystal tear lips (EXACT match to 2D!)
        // -------------------------------------------------------------------------
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder lips = tess.getBuilder();
        lips.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        float glowW = Math.max(0.085F, maxHalfW * 0.28F) * (1.0F + surge * 0.35F);
        float coreW = Math.max(0.018F, maxHalfW * 0.048F) * (1.0F + surge * 0.25F);
        int outerGlow = ((ready ? 185 : 150) << 24) | glowRgb;
        int coreGlow = (255 << 24) | coreRgb;
        int clearGlow = glowRgb; // alpha = 0!

        for (int i = 0; i < STRIPS; i++) {
            float f0 = i / (float) STRIPS;
            float f1 = (i + 1) / (float) STRIPS;
            float tip0 = 0.28F + 0.72F * Mth.sin(f0 * Mth.PI);
            float tip1 = 0.28F + 0.72F * Mth.sin(f1 * Mth.PI);
            float gw0 = glowW * tip0, gw1 = glowW * tip1;
            float cw0 = coreW * tip0, cw1 = coreW * tip1;
            float l0 = -halfWs[i], l1 = -halfWs[i + 1];
            float r0 =  halfWs[i], r1 =  halfWs[i + 1];
            float y0 = ys[i], y1 = ys[i + 1];

            // Left lip: feathered outer glow + blazing white core + feathered inner bloom
            addRibbon3D(lips, mat, l0 - gw0, l0, l1 - gw1, l1, y0, y1, clearGlow, outerGlow);
            addRibbon3D(lips, mat, l0 - cw0, l0 + cw0, l1 - cw1, l1 + cw1, y0, y1, coreGlow, coreGlow);
            addRibbon3D(lips, mat, l0, l0 + gw0 * 0.72F, l1, l1 + gw1 * 0.72F, y0, y1, outerGlow, clearGlow);

            // Right lip: feathered inner bloom + blazing white core + feathered outer glow
            addRibbon3D(lips, mat, r0 - gw0 * 0.72F, r0, r1 - gw1 * 0.72F, r1, y0, y1, clearGlow, outerGlow);
            addRibbon3D(lips, mat, r0 - cw0, r0 + cw0, r1 - cw1, r1 + cw1, y0, y1, coreGlow, coreGlow);
            addRibbon3D(lips, mat, r0, r0 + gw0, r1, r1 + gw1, y0, y1, outerGlow, clearGlow);
        }
        drawMesh(lips);

        // -------------------------------------------------------------------------
        // LAYER 6: Silky feathered needle star-flares anchoring top & bottom tear tips (non-pixel!)
        // -------------------------------------------------------------------------
        BufferBuilder flares = tess.getBuilder();
        flares.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float tipRx = (ready ? 0.14F : 0.08F) * (1.0F + surge * 0.65F);
        float tipRy = (ready ? 0.42F : 0.26F) * (1.0F + surge * 0.65F);
        addSmoothNeedleFlare(flares, mat, 0.0F,  halfH, tipRx, tipRy, coreRgb, glowRgb, ready ? 215 : 145);
        addSmoothNeedleFlare(flares, mat, 0.0F, -halfH, tipRx, tipRy, coreRgb, glowRgb, ready ? 215 : 145);
        drawMesh(flares);

        poseStack.popPose();
    }

    /**
     * Renders the 50/50 pale jade-silver Full Moon (sky upper semicircle + mirrored sea lower semicircle)
     * strictly clipped per strip inside the exact undulating almond tear silhouette!
     */
    private static void renderAlmondClippedMoon3D(Tesselator tess, Matrix4f mat,
                                                  float[] ys, float[] halfWs, float moonHalf, float alpha) {
        if (moonHalf <= 0.05F || alpha <= 0.01F) return;

        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, MOON_TEX);

        int aSky = Mth.clamp((int) (alpha * 250.0F), 0, 255);
        int aRef = Mth.clamp((int) (alpha * 185.0F), 0, 255);
        int colSky = (aSky << 24) | 0xFFFFFF;
        int colRef = (aRef << 24) | 0xB8E2EC;

        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < STRIPS; i++) {
            // ys[i] is upper (larger Y), ys[i+1] is lower (smaller Y)
            float yTop = ys[i];
            float yBot = ys[i + 1];
            if (yBot >= moonHalf || yTop <= -moonHalf) continue;

            float wTop = halfWs[i];
            float wBot = halfWs[i + 1];

            // Upper sky semicircle portion (y in [0, +moonHalf])
            if (yTop > 0.0F && yBot < moonHalf) {
                float ya = Math.min(yTop, moonHalf);
                float yb = Math.max(yBot, 0.0F);
                if (ya > yb + 1.0E-4F) {
                    emitClippedMoonBand3D(buf, mat, yTop, yBot, wTop, wBot, ya, yb, moonHalf, true, colSky);
                }
            }
            // Lower mirrored sea reflection semicircle portion (y in [-moonHalf, 0])
            if (yTop > -moonHalf && yBot < 0.0F) {
                float ya = Math.min(yTop, 0.0F);
                float yb = Math.max(yBot, -moonHalf);
                if (ya > yb + 1.0E-4F) {
                    emitClippedMoonBand3D(buf, mat, yTop, yBot, wTop, wBot, ya, yb, moonHalf, false, colRef);
                }
            }
        }
        drawMesh(buf);

        // Delicate feathered teal horizon mist kissing the 50/50 reflection seam (NO hard white bar!)
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder mist = tess.getBuilder();
        mist.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float mh = Math.max(0.055F, moonHalf * 0.11F);
        int mMid = (Mth.clamp((int) (alpha * 86.0F), 0, 255) << 24) | 0x244A5B;
        int mZero = 0x00244A5B;
        addHorizontalMistClipped3D(mist, mat, ys, halfWs, 0.0F, mh, mMid, mZero);
        addHorizontalMistClipped3D(mist, mat, ys, halfWs, -mh, 0.0F, mZero, mMid);
        drawMesh(mist);
    }

    private static void emitClippedMoonBand3D(BufferBuilder buf, Matrix4f mat,
                                              float yTop, float yBot, float wTop, float wBot,
                                              float ya, float yb, float moonHalf, boolean upperSky, int col) {
        float span = Math.max(1.0E-5F, yTop - yBot);
        float ta = (yTop - ya) / span;
        float tb = (yTop - yb) / span;
        float wa = Math.min(moonHalf, Mth.lerp(ta, wTop, wBot));
        float wb = Math.min(moonHalf, Mth.lerp(tb, wTop, wBot));
        if (wa <= 1.0E-4F && wb <= 1.0E-4F) return;

        float uaL = 0.5F - wa / (2.0F * moonHalf);
        float uaR = 0.5F + wa / (2.0F * moonHalf);
        float ubL = 0.5F - wb / (2.0F * moonHalf);
        float ubR = 0.5F + wb / (2.0F * moonHalf);

        float va = upperSky
                ? 0.5F * (1.0F - ya / moonHalf)
                : 0.5F * (1.0F - (-ya) / moonHalf);
        float vb = upperSky
                ? 0.5F * (1.0F - yb / moonHalf)
                : 0.5F * (1.0F - (-yb) / moonHalf);

        buf.vertex(mat, -wa, ya, 0.0F).uv(uaL, va).color(col).endVertex();
        buf.vertex(mat, -wb, yb, 0.0F).uv(ubL, vb).color(col).endVertex();
        buf.vertex(mat,  wb, yb, 0.0F).uv(ubR, vb).color(col).endVertex();
        buf.vertex(mat,  wa, ya, 0.0F).uv(uaR, va).color(col).endVertex();
    }

    private static void addHorizontalMistClipped3D(BufferBuilder buf, Matrix4f mat,
                                                   float[] ys, float[] halfWs,
                                                   float yLow, float yHigh, int colLow, int colHigh) {
        for (int i = 0; i < STRIPS; i++) {
            float yTop = ys[i];
            float yBot = ys[i + 1];
            if (yBot >= yHigh || yTop <= yLow) continue;
            float ya = Math.min(yTop, yHigh);
            float yb = Math.max(yBot, yLow);
            if (ya <= yb + 1.0E-4F) continue;
            float span = Math.max(1.0E-5F, yTop - yBot);
            float wa = Mth.lerp((yTop - ya) / span, halfWs[i], halfWs[i + 1]);
            float wb = Mth.lerp((yTop - yb) / span, halfWs[i], halfWs[i + 1]);
            float mSpan = Math.max(1.0E-5F, yHigh - yLow);
            int ca = lerpArgb(colLow, colHigh, (ya - yLow) / mSpan);
            int cb = lerpArgb(colLow, colHigh, (yb - yLow) / mSpan);
            buf.vertex(mat, -wa, ya, 0.0F).color(ca).endVertex();
            buf.vertex(mat, -wb, yb, 0.0F).color(cb).endVertex();
            buf.vertex(mat,  wb, yb, 0.0F).color(cb).endVertex();
            buf.vertex(mat,  wa, ya, 0.0F).color(ca).endVertex();
        }
    }

    /**
     * Smooth feathered 4-triangle radial needle lens-flare (alpha fades seamlessly to 0 at every tip).
     */
    private static void addSmoothNeedleFlare(BufferBuilder buf, Matrix4f mat, float cx, float cy,
                                             float rx, float ry, int coreRgb, int glowRgb, int coreAlpha) {
        int cCenter = (coreAlpha << 24) | coreRgb;
        int cZero = glowRgb; // alpha = 0!
        // Four feathered diamond quadrants rendered as degenerate-edge quads fading cleanly to 0
        // Outer soft glow cross
        float gx = rx * 1.9F, gy = ry * 1.45F;
        int gCenter = ((coreAlpha / 2) << 24) | glowRgb;
        addFeatheredDiamond(buf, mat, cx, cy, gx, gy, gCenter, cZero);
        // Inner bright needle flare
        addFeatheredDiamond(buf, mat, cx, cy, rx, ry, cCenter, cZero);
    }

    private static void addFeatheredDiamond(BufferBuilder buf, Matrix4f mat, float cx, float cy,
                                            float rx, float ry, int centerCol, int edgeCol) {
        // Top-right, bottom-right, bottom-left, top-left sectors (as quads with center duplicated cleanly)
        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();
        buf.vertex(mat, cx,      cy + ry, 0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx + rx, cy,      0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();

        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();
        buf.vertex(mat, cx + rx, cy,      0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx,      cy - ry, 0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();

        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();
        buf.vertex(mat, cx,      cy - ry, 0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx - rx, cy,      0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();

        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();
        buf.vertex(mat, cx - rx, cy,      0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx,      cy + ry, 0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();
    }

    private static void projectRiftToScreen(Matrix4f modelView, Matrix4f projection, Matrix4f localPose,
                                            float halfW, float halfH, float moonHalf, boolean freeze) {
        Matrix4f mv = new Matrix4f(modelView).mul(localPose);
        Matrix4f mvp = new Matrix4f(projection).mul(mv);

        Vector4f c = new Vector4f(0.0F, 0.0F, 0.0F, 1.0F).mul(mvp);
        if (c.w <= 0.08F) {
            if (freeze) {
                AstralRiftTransition.freezeProjectionIfNeeded();
            }
            return;
        }
        float u = 0.5F + 0.5F * (c.x / c.w);
        float v = 0.5F - 0.5F * (c.y / c.w);

        Vector4f r = new Vector4f(halfW, 0.0F, 0.0F, 1.0F).mul(mvp);
        Vector4f t = new Vector4f(0.0F, halfH, 0.0F, 1.0F).mul(mvp);
        Vector4f m = new Vector4f(0.0F, moonHalf, 0.0F, 1.0F).mul(mvp);

        float halfU = r.w > 0.08F ? Math.abs((0.5F + 0.5F * (r.x / r.w)) - u) : 0.16F;
        float halfV = t.w > 0.08F ? Math.abs(v - (0.5F - 0.5F * (t.y / t.w))) : 0.36F;
        float moonHalfV = m.w > 0.08F ? Math.abs(v - (0.5F - 0.5F * (m.y / m.w))) : halfV * AstralRiftTransition.MOON_HEIGHT_RATIO;

        AstralRiftTransition.updateProjectedRift(
                Mth.clamp(u, 0.06F, 0.94F),
                Mth.clamp(v, 0.06F, 0.94F),
                Mth.clamp(halfU, 0.03F, 0.65F),
                Mth.clamp(halfV, 0.08F, 0.85F),
                Mth.clamp(moonHalfV, 0.04F, 0.65F),
                freeze
        );
    }

    private static int interiorColorAtY(float y, float halfH, boolean ready, boolean returnRift, int alphaByte) {
        float norm = Mth.clamp(Math.abs(y) / Math.max(0.01F, halfH), 0.0F, 1.0F);
        if (!ready) {
            int rgb = AstralRiftTransition.lerpRgb(0x181F32, 0x060914, norm);
            return (alphaByte << 24) | rgb;
        }
        if (returnRift) {
            int horizonRgb = 0x2B5870;
            int midRgb = 0x122A3E;
            int deepRgb = 0x060E1C;
            int rgb = norm < 0.45F
                    ? AstralRiftTransition.lerpRgb(horizonRgb, midRgb, norm / 0.45F)
                    : AstralRiftTransition.lerpRgb(midRgb, deepRgb, (norm - 0.45F) / 0.55F);
            return (alphaByte << 24) | rgb;
        }
        // Exact same nocturnal-teal sky & mirror-sea palette as AstralRiftTransition & LunarExpanseSkyEffects!
        int horizonRgb = y >= 0.0F ? 0x214556 : 0x173545;
        int midRgb = y >= 0.0F ? 0x0C2030 : 0x091826;
        int deepRgb = 0x040B14;
        int rgb = norm < 0.45F
                ? AstralRiftTransition.lerpRgb(horizonRgb, midRgb, norm / 0.45F)
                : AstralRiftTransition.lerpRgb(midRgb, deepRgb, (norm - 0.45F) / 0.55F);
        return (alphaByte << 24) | rgb;
    }

    private static void addRibbon3D(BufferBuilder buf, Matrix4f mat,
                                    float x0L, float x0R, float x1L, float x1R,
                                    float y0, float y1, int colL, int colR) {
        buf.vertex(mat, x0L, y0, 0.0F).color(colL).endVertex();
        buf.vertex(mat, x1L, y1, 0.0F).color(colL).endVertex();
        buf.vertex(mat, x1R, y1, 0.0F).color(colR).endVertex();
        buf.vertex(mat, x0R, y0, 0.0F).color(colR).endVertex();
    }

    private static int lerpArgb(int c0, int c1, float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        int a = (int) Mth.lerp(t, (c0 >>> 24) & 0xFF, (c1 >>> 24) & 0xFF);
        int rgb = AstralRiftTransition.lerpRgb(c0 & 0xFFFFFF, c1 & 0xFFFFFF, t);
        return (a << 24) | rgb;
    }

    private static void drawMesh(BufferBuilder bb) {
        BufferBuilder.RenderedBuffer mesh = bb.endOrDiscardIfEmpty();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }
}

package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.entity.lunar.AstralLunarisEntity;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.Random;

/**
 * Custom celestial sky for aether_reforged:lunar_expanse (苍月镜海), faithfully recreating
 * Elden Ring's Rennala Phase 2 Full Moon expanse:
 * - Full-sphere nocturnal teal-indigo sky dome seamlessly mirrored across the horizon into the Mirror Sea
 * - Diagonal Milky Way stardust nebula band & 1,100 crisp twinkling stars (both sky & water reflection)
 * - Colossal high-resolution (512x512) pale jade-silver Full Moon towering majestically above the northern
 *   horizon (+14.5° elevation, ~42° angular diameter) with bottom rim gently kissed by the endless sea,
 *   plus a razor-sharp horizon-clipped mirrored Full Moon reflection directly beneath!
 * - Dynamic Phase 2 / Total Eclipse dark shadow disc & glowing corona reflected in real time.
 */
public final class LunarExpanseSkyEffects extends DimensionSpecialEffects {
    public static final ResourceLocation EFFECTS_ID =
            ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "lunar_expanse");

    private static final ResourceLocation FULL_MOON_TEX =
            ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "textures/environment/astral_full_moon.png");

    // Shared 50/50 horizon-bisected Full Moon constants (used by Sky, Mirror Water shader, and Rift Transition!)
    public static final float MOON_ELEV_DEG = 0.0F;
    private static final float MOON_ELEV_RAD = MOON_ELEV_DEG * Mth.DEG_TO_RAD;
    public static final float MOON_DIST = 120.0F;
    public static final float MOON_DISC_RADIUS = 62.0F;
    public static final float MOON_QUAD_HALF = MOON_DISC_RADIUS / 0.805F; // Matches disc_r=0.805 in 512x512 PNG

    private static final int GENERAL_STARS = 720;
    private static final int MILKY_WAY_STARS = 420;
    private static final int STAR_COUNT = GENERAL_STARS + MILKY_WAY_STARS;
    private static final float[] STAR_X = new float[STAR_COUNT];
    private static final float[] STAR_Y = new float[STAR_COUNT];
    private static final float[] STAR_Z = new float[STAR_COUNT];
    private static final float[] STAR_SIZE = new float[STAR_COUNT];
    private static final float[] STAR_PHASE = new float[STAR_COUNT];
    private static final int[] STAR_RGB = new int[STAR_COUNT];

    // Smooth frame-rate-independent eclipse progress animator (144 FPS silky darkening & recovery, zero 20 TPS stutter!)
    private static float smoothedEclipse = 0.0F;
    private static long lastEclipseNanos = 0L;
    private static int lastEclipseDimHash = 0;

    static {
        Random rng = new Random(0x5A7A100AL);
        for (int i = 0; i < GENERAL_STARS; i++) {
            double theta = rng.nextDouble() * Math.PI * 2.0;
            double sinPhi = 0.02 + Math.pow(rng.nextDouble(), 0.78) * 0.97;
            double cosPhi = Math.sqrt(Math.max(0.0, 1.0 - sinPhi * sinPhi));
            STAR_X[i] = (float) (Math.cos(theta) * cosPhi);
            STAR_Y[i] = (float) sinPhi;
            STAR_Z[i] = (float) (Math.sin(theta) * cosPhi);
            STAR_SIZE[i] = 0.10F + (float) Math.pow(rng.nextDouble(), 1.8) * 0.22F;
            STAR_PHASE[i] = rng.nextFloat() * Mth.TWO_PI;
            int pick = i % 11;
            STAR_RGB[i] = pick == 0 ? 0x9EEFF5 : (pick == 3 ? 0xD8E8FF : 0xF0FAFC);
        }
        // Dense shimmering stardust ribbon arching diagonally up-right past the northern Full Moon
        for (int j = 0; j < MILKY_WAY_STARS; j++) {
            int idx = GENERAL_STARS + j;
            double t = rng.nextDouble(); // 0 = near eastern horizon right of moon, 1 = high zenith-west
            double az = Mth.lerp((float) t, -0.58F, 1.35F) - Mth.HALF_PI; // sweeps from NE right of moon upward
            double elev = Mth.lerp((float) t, 0.14F, 1.08F) + (rng.nextGaussian() * 0.11);
            az += rng.nextGaussian() * 0.14;
            elev = Mth.clamp((float) elev, 0.03F, 1.52F);
            double cosE = Math.cos(elev);
            STAR_X[idx] = (float) (Math.cos(az) * cosE);
            STAR_Y[idx] = (float) Math.sin(elev);
            STAR_Z[idx] = (float) (Math.sin(az) * cosE);
            STAR_SIZE[idx] = 0.075F + (float) Math.pow(rng.nextDouble(), 2.1) * 0.18F;
            STAR_PHASE[idx] = rng.nextFloat() * Mth.TWO_PI;
            STAR_RGB[idx] = (j % 4 == 0) ? 0x94ECF4 : ((j % 7 == 0) ? 0xC8D8FF : 0xE8FAFC);
        }
    }

    public LunarExpanseSkyEffects() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }

    public static void clearState() {
        smoothedEclipse = 0.0F;
        lastEclipseNanos = 0L;
        lastEclipseDimHash = 0;
    }

    /**
     * Advances and returns the silky frame-rate-independent eclipse progress (0 = bright Full Moon,
     * 0.45 = Phase 2 amethyst aura, 1.0 = Total Eclipse dark umbra + violet diamond corona).
     */
    public static float queryEclipseProgress() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            clearState();
            return 0.0F;
        }
        int dimHash = mc.level.dimension().location().hashCode();
        if (dimHash != lastEclipseDimHash) {
            smoothedEclipse = 0.0F;
            lastEclipseNanos = System.nanoTime();
            lastEclipseDimHash = dimHash;
        }

        float target = 0.0F;
        for (AstralLunarisEntity boss : mc.level.getEntitiesOfClass(
                AstralLunarisEntity.class, mc.player.getBoundingBox().inflate(128.0))) {
            target = Math.max(target, boss.getEclipseProgress());
        }
        target = Mth.clamp(target, 0.0F, 1.0F);

        long now = System.nanoTime();
        if (lastEclipseNanos == 0L) {
            lastEclipseNanos = now;
            smoothedEclipse = target;
            return smoothedEclipse;
        }
        float dt = (now - lastEclipseNanos) * 1.0e-9F;
        lastEclipseNanos = now;
        if (!mc.isPaused() && dt > 0.0F) {
            dt = Math.min(dt, 0.05F);
            // Smooth exponential damping + bounded ramp so darkening & recovery both glide like cinema!
            float speed = (target > smoothedEclipse) ? 3.2F : 2.6F;
            float factor = 1.0F - (float) Math.exp(-speed * dt);
            float diff = target - smoothedEclipse;
            float maxStep = ((target > smoothedEclipse) ? 0.52F : 0.44F) * dt;
            float delta = Mth.clamp(diff * factor, -maxStep, maxStep);
            if (Math.abs(diff) < 0.0008F) {
                smoothedEclipse = target;
            } else {
                smoothedEclipse = Mth.clamp(smoothedEclipse + delta, 0.0F, 1.0F);
            }
        }
        return smoothedEclipse;
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
        float eclipse = queryEclipseProgress();
        double r = Mth.lerp(eclipse, 0.115, 0.145);
        double g = Mth.lerp(eclipse, 0.245, 0.088);
        double b = Mth.lerp(eclipse, 0.305, 0.255);
        return new Vec3(r, g, b);
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        return false;
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, PoseStack poseStack,
                             Camera camera, Matrix4f projectionMatrix, boolean isFoggy, Runnable setupFog) {
        if (LunarShaderCompat.isRenderingShadowPass() || LunarFinale.isVoid(level)) {
            return true;
        }
        // When an Iris / Oculus shaderpack is active, render the celestial sky dome, Milky Way, stars,
        // and 50/50 Colossal Full Moon cleanly at AFTER_LEVEL (depth == 1.0) so shaderpack sky/fog/cloud passes
        // never erase or overwrite the Rennala Full Moon expanse!
        if (LunarShaderCompat.shouldDeferToAfterLevel()) {
            return true;
        }
        float time = ticks + partialTick;
        float eclipse = queryEclipseProgress();

        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        Matrix4f mat = poseStack.last().pose();
        renderSkyLayers(mat, time, eclipse, false);

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        return true;
    }

    /**
     * Post-composite Iris-compatible sky pass executed at {@code AFTER_LEVEL}:
     * draws strictly onto background sky/water pixels ({@code depth == 1.0}) via {@code glDepthRange(1.0, 1.0)}
     * and {@code GL_LEQUAL}, leaving Boss, Mirrored Boss, Victory Dais, and First-Person Hand untouched!
     */
    public static void renderSkyPostComposite(ClientLevel level, float partialTick, Matrix4f capturedModelView) {
        float time = (level.getGameTime() & 0xFFFFL) + partialTick;
        float eclipse = queryEclipseProgress();

        var mvStack = RenderSystem.getModelViewStack();
        mvStack.pushPose();
        try {
            // Pure camera rotation only (zero translation) so the celestial vault stays infinitely centered around camera
            Matrix4f rotOnly = new Matrix4f(capturedModelView).setTranslation(0.0F, 0.0F, 0.0F);
            mvStack.last().pose().set(rotOnly);
            RenderSystem.applyModelViewMatrix();

            // Scale geometry by 0.5x (max radius 67.5 blocks) so it never clips even at minimal 2-chunk render distance,
            // while glDepthRange(1.0, 1.0) maps every sky fragment cleanly to depth = 1.0!
            Matrix4f mat = new Matrix4f().scale(0.5F);

            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glDepthRange(1.0, 1.0);

            renderSkyLayers(mat, time, eclipse, true);
        } finally {
            GL11.glDepthRange(0.0, 1.0);
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            mvStack.popPose();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void renderSkyLayers(Matrix4f mat, float time, float eclipse, boolean opaqueDomeOverwrite) {
        // 1. Full-sphere midnight teal-indigo sky dome (mirrored cleanly across horizon y = 0)
        if (opaqueDomeOverwrite) {
            RenderSystem.disableBlend();
        } else {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        }
        renderSkyDome(mat, eclipse);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // 2. Diagonal Milky Way stardust nebula veil (sky + water reflection)
        renderMilkyWay(mat, time, eclipse, false);
        renderMilkyWay(mat, time, eclipse, true);

        // 3. Crisp 1,140-star celestial vault (sky + mirrored reflection beneath water)
        renderStars(mat, time, false);
        renderStars(mat, time, true);

        // 4. COLOSSAL RENNALA-SCALE FULL MOON towering high over northern horizon + mirrored underwater reflection!
        renderColossalFullMoon(mat, time, eclipse, false);
        renderColossalFullMoon(mat, time, eclipse, true);

        // 5. Subtle luminous silver-teal horizon mist ribbon uniting sky and endless mirror water
        renderHorizonMist(mat, eclipse);
    }

    private static void renderSkyDome(Matrix4f mat, float eclipse) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        float r = 135.0F;
        int segs = 40;
        // Symmetrical full sphere around horizon y=0 so reflected lower sky matches upper sky seamlessly
        float[] ringY = {-1.0F, -0.52F, -0.20F, -0.04F, 0.0F, 0.04F, 0.20F, 0.52F, 1.0F};
        int cZenith  = lerpArgb(0xFF040B14, 0xFF070414, eclipse);
        int cUpper   = lerpArgb(0xFF081724, 0xFF100824, eclipse);
        int cMid     = lerpArgb(0xFF112A3B, 0xFF1B0F38, eclipse);
        int cLow     = lerpArgb(0xFF1B3B4B, 0xFF231440, eclipse);
        int cHorizon = lerpArgb(0xFF214556, 0xFF281746, eclipse);
        int cRefLow  = lerpArgb(0xFF153242, 0xFF1D1036, eclipse);
        int cRefMid  = lerpArgb(0xFF0C202E, 0xFF130A29, eclipse);
        int cRefDeep = lerpArgb(0xFF06111B, 0xFF090517, eclipse);
        int cNadir   = lerpArgb(0xFF03070D, 0xFF04020B, eclipse);

        int[] colors = {cNadir, cRefDeep, cRefMid, cRefLow, cHorizon, cLow, cMid, cUpper, cZenith};

        for (int band = 0; band < ringY.length - 1; band++) {
            float y0 = ringY[band];
            float y1 = ringY[band + 1];
            float rad0 = (float) Math.sqrt(Math.max(0.0, 1.0 - y0 * y0)) * r;
            float rad1 = (float) Math.sqrt(Math.max(0.0, 1.0 - y1 * y1)) * r;
            int c0 = colors[band];
            int c1 = colors[band + 1];

            for (int i = 0; i < segs; i++) {
                float a0 = (i / (float) segs) * Mth.TWO_PI;
                float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
                float cos0 = Mth.cos(a0), sin0 = Mth.sin(a0);
                float cos1 = Mth.cos(a1), sin1 = Mth.sin(a1);

                buf.vertex(mat, cos0 * rad0, y0 * r, sin0 * rad0).color(c0).endVertex();
                buf.vertex(mat, cos1 * rad0, y0 * r, sin1 * rad0).color(c0).endVertex();
                buf.vertex(mat, cos1 * rad1, y1 * r, sin1 * rad1).color(c1).endVertex();
                buf.vertex(mat, cos0 * rad1, y1 * r, sin0 * rad1).color(c1).endVertex();
            }
        }
        BufferUploader.drawWithShader(buf.end());
    }

    private static void renderMilkyWay(Matrix4f mat, float time, float eclipse, boolean reflected) {
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int segs = 32;
        float dist = 126.0F;
        float ySign = reflected ? -1.0F : 1.0F;
        float alphaMult = reflected ? 0.62F : 1.0F;

        // Soft glowing Milky Way nebula cloud arching up-right of the colossal moon
        for (int layer = 0; layer < 2; layer++) {
            float bandWidth = layer == 0 ? 18.0F : 9.5F;
            float baseAlpha = (layer == 0 ? 30.0F : 40.0F) * alphaMult;
            int rgb = layer == 0
                    ? (lerpArgb(0xFF5CC2D4, 0xFF8A56E8, eclipse) & 0x00FFFFFF)
                    : (lerpArgb(0xFFA8EDF2, 0xFFC69CFF, eclipse) & 0x00FFFFFF);

            for (int i = 0; i < segs; i++) {
                float t0 = i / (float) segs;
                float t1 = (i + 1) / (float) segs;
                float az0 = Mth.lerp(t0, -0.52F, 1.25F) - Mth.HALF_PI;
                float az1 = Mth.lerp(t1, -0.52F, 1.25F) - Mth.HALF_PI;
                float el0 = Mth.lerp(t0, 0.16F, 1.05F) + 0.03F * Mth.sin(t0 * 6.0F + time * 0.008F);
                float el1 = Mth.lerp(t1, 0.16F, 1.05F) + 0.03F * Mth.sin(t1 * 6.0F + time * 0.008F);

                float fade0 = Mth.sin(t0 * Mth.PI);
                float fade1 = Mth.sin(t1 * Mth.PI);
                int a0 = Mth.clamp((int) (baseAlpha * fade0), 0, 255);
                int a1 = Mth.clamp((int) (baseAlpha * fade1), 0, 255);
                int cMid0 = (a0 << 24) | rgb;
                int cMid1 = (a1 << 24) | rgb;
                int cEdge = rgb; // alpha = 0

                float cE0 = Mth.cos(el0), sE0 = Mth.sin(el0);
                float cE1 = Mth.cos(el1), sE1 = Mth.sin(el1);
                float x0 = Mth.cos(az0) * cE0 * dist;
                float y0 = Math.max(0.5F, sE0 * dist);
                float z0 = Mth.sin(az0) * cE0 * dist;
                float x1 = Mth.cos(az1) * cE1 * dist;
                float y1 = Math.max(0.5F, sE1 * dist);
                float z1 = Mth.sin(az1) * cE1 * dist;

                float lowY0 = Math.max(0.0F, y0 - bandWidth);
                float lowY1 = Math.max(0.0F, y1 - bandWidth);
                float hiY0 = y0 + bandWidth;
                float hiY1 = y1 + bandWidth;

                // Lower half of ribbon (edge -> center)
                buf.vertex(mat, x0, lowY0 * ySign, z0).color(cEdge).endVertex();
                buf.vertex(mat, x1, lowY1 * ySign, z1).color(cEdge).endVertex();
                buf.vertex(mat, x1, y1 * ySign, z1).color(cMid1).endVertex();
                buf.vertex(mat, x0, y0 * ySign, z0).color(cMid0).endVertex();

                // Upper half of ribbon (center -> edge)
                buf.vertex(mat, x0, y0 * ySign, z0).color(cMid0).endVertex();
                buf.vertex(mat, x1, y1 * ySign, z1).color(cMid1).endVertex();
                buf.vertex(mat, x1 * 0.94F, hiY1 * ySign, z1 * 0.94F).color(cEdge).endVertex();
                buf.vertex(mat, x0 * 0.94F, hiY0 * ySign, z0 * 0.94F).color(cEdge).endVertex();
            }
        }
        BufferUploader.drawWithShader(buf.end());
        RenderSystem.defaultBlendFunc();
    }

    private static void renderStars(Matrix4f mat, float time, boolean reflected) {
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float dist = 124.0F;
        float ySign = reflected ? -1.0F : 1.0F;
        float alphaScale = reflected ? 0.68F : 1.0F;

        for (int i = 0; i < STAR_COUNT; i++) {
            float sx = STAR_X[i];
            float sy = STAR_Y[i] * ySign;
            float sz = STAR_Z[i];
            float horizonFade = Mth.clamp((STAR_Y[i] - 0.015F) / 0.14F, 0.0F, 1.0F);
            float twinkle = 0.56F + 0.44F * Mth.sin(time * 0.055F + STAR_PHASE[i]);
            int alpha = Mth.clamp((int) (twinkle * horizonFade * 235.0F * alphaScale), 0, 255);
            if (alpha < 12) continue;
            int col = (alpha << 24) | STAR_RGB[i];

            float ux = -sz;
            float uz = sx;
            float uLen = (float) Math.hypot(ux, uz);
            if (uLen < 1e-4F) {
                ux = 1.0F;
                uz = 0.0F;
            } else {
                ux /= uLen;
                uz /= uLen;
            }
            float vx = -sy * uz;
            float vy = sx * uz - sz * ux;
            float vz = sy * ux;
            float half = STAR_SIZE[i] * (0.88F + 0.22F * twinkle);

            float cx = sx * dist, cy = sy * dist, cz = sz * dist;
            buf.vertex(mat, cx - ux * half - vx * half, cy - vy * half, cz - uz * half - vz * half).color(col).endVertex();
            buf.vertex(mat, cx + ux * half - vx * half, cy - vy * half, cz + uz * half - vz * half).color(col).endVertex();
            buf.vertex(mat, cx + ux * half + vx * half, cy + vy * half, cz + uz * half + vz * half).color(col).endVertex();
            buf.vertex(mat, cx - ux * half + vx * half, cy + vy * half, cz - uz * half + vz * half).color(col).endVertex();
        }
        BufferUploader.drawWithShader(buf.end());
        RenderSystem.defaultBlendFunc();
    }

    /**
     * Renders the colossal Rennala-style Full Moon centered RIGHT AT THE HORIZON (y = 0, elev = 0°):
     * - Upper 50% rises majestically above the endless Mirror Sea (+0°..+27.3°)
     * - Lower 50% is reflected symmetrically beneath the water surface (-0°..-27.3°), completing the Full Moon!
     */
    private static void renderColossalFullMoon(Matrix4f mat, float time, float eclipse, boolean reflected) {
        float sinE = Mth.sin(MOON_ELEV_RAD);
        float cosE = Mth.cos(MOON_ELEV_RAD);
        float ySign = reflected ? -1.0F : 1.0F;

        // Center of moon billboard right on the northern horizon (0, 0, -120)
        float cx = 0.0F;
        float cy = MOON_DIST * sinE;
        float cz = -MOON_DIST * cosE;

        float upY = cosE;
        float upZ = sinE;

        // 1. Broad soft ethereal atmospheric moonlight bloom behind the moon (clipped cleanly at y = 0)
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Tesselator tess = Tesselator.getInstance();
        int ringPts = 56;
        float haloR = MOON_DISC_RADIUS * (1.58F + 0.025F * Mth.sin(time * 0.025F));
        int haloCenter = lerpArgb(reflected ? 0x4898DCE4 : 0x58B4EEF2, reflected ? 0x509E5AFF : 0x64B870FF, eclipse);
        int haloEdge = 0x00122A38;

        BufferBuilder halo = tess.getBuilder();
        halo.begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        halo.vertex(mat, cx, Math.max(0.0F, cy) * ySign, cz - 0.6F).color(haloCenter).endVertex();
        for (int i = 0; i <= ringPts; i++) {
            float a = (i / (float) ringPts) * Mth.PI; // 0..PI strictly covers upper half (sin >= 0) -> mirrored to lower half!
            float lx = Mth.cos(a) * haloR;
            float ly = Mth.sin(a) * haloR;
            float py = Math.max(0.0F, cy + upY * ly);
            float pz = cz + upZ * ly - 0.6F;
            halo.vertex(mat, cx + lx, py * ySign, pz).color(haloEdge).endVertex();
        }
        BufferUploader.drawWithShader(halo.end());

        // 2. High-resolution 512x512 textured Colossal Full Moon: upper 50% in sky + exact mirrored 50% in mirror sea!
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, FULL_MOON_TEX);

        float yBotRaw = cy - upY * MOON_QUAD_HALF;
        float zBotRaw = cz - upZ * MOON_QUAD_HALF;
        float yTop = cy + upY * MOON_QUAD_HALF;
        float zTop = cz + upZ * MOON_QUAD_HALF;

        float clipT = 0.0F;
        if (yBotRaw < 0.0F && yTop > 0.0F) {
            clipT = (0.0F - yBotRaw) / (yTop - yBotRaw); // Exact 0.5 at elev = 0°
        }
        float yBot = Mth.lerp(clipT, yBotRaw, yTop);
        float zBot = Mth.lerp(clipT, zBotRaw, zTop);
        float vBot = 1.0F - clipT; // 0.5 at horizon equator, 0.0 at crown

        int moonTint = reflected
                ? lerpArgb(0xF0D8F2F6, 0xE6B8A8FA, eclipse)
                : lerpArgb(0xFFFFFFFF, 0xFFD4C6FF, eclipse);

        BufferBuilder moon = tess.getBuilder();
        moon.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        moon.vertex(mat, -MOON_QUAD_HALF, yBot * ySign, zBot).uv(0.0F, vBot).color(moonTint).endVertex();
        moon.vertex(mat,  MOON_QUAD_HALF, yBot * ySign, zBot).uv(1.0F, vBot).color(moonTint).endVertex();
        moon.vertex(mat,  MOON_QUAD_HALF, yTop * ySign, zTop).uv(1.0F, 0.0F).color(moonTint).endVertex();
        moon.vertex(mat, -MOON_QUAD_HALF, yTop * ySign, zTop).uv(0.0F, 0.0F).color(moonTint).endVertex();
        BufferUploader.drawWithShader(moon.end());

        // 3. Silky multi-ring feathered Total Eclipse umbra & Diamond-Ring Corona (144 FPS smooth darken & restore!)
        // Starts seamlessly from eclipse > 0.45 with feathered penumbra halo so there is zero harsh pop or stepping!
        if (eclipse > 0.452F) {
            float umbraLinear = Mth.clamp((eclipse - 0.452F) / 0.548F, 0.0F, 1.0F);
            // Quintic smootherstep (zero derivative at both start and end -> velvety smooth fade-in and recovery!)
            float umbraT = umbraLinear * umbraLinear * umbraLinear * (umbraLinear * (umbraLinear * 6.0F - 15.0F) + 10.0F);
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);

            float maxDiscR = MOON_DISC_RADIUS * 0.96F;
            float coreR = maxDiscR * (0.18F + 0.82F * umbraT);
            float penumbraR = Math.min(MOON_DISC_RADIUS * 1.03F, coreR + MOON_DISC_RADIUS * (0.20F * (1.0F - 0.55F * umbraT)));
            float scz = cz + 0.45F;

            int coreAlpha = Mth.clamp((int) (umbraT * (reflected ? 228.0F : 248.0F)), 0, 248);
            int midAlpha = Mth.clamp((int) (umbraT * (reflected ? 175.0F : 205.0F)), 0, 220);
            int coreCol = (coreAlpha << 24) | 0x05030D;
            int midCol = (midAlpha << 24) | 0x0E0720;
            int outerClear = 0x001A0C38;

            // Inner solid obsidian eclipse core
            BufferBuilder disc = tess.getBuilder();
            disc.begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
            disc.vertex(mat, cx, 0.0F, scz).color(coreCol).endVertex();
            for (int i = 0; i <= ringPts; i++) {
                float a = (i / (float) ringPts) * Mth.PI;
                float lx = Mth.cos(a) * coreR;
                float ly = Mth.sin(a) * coreR;
                disc.vertex(mat, cx + lx, (cy + upY * ly) * ySign, scz + upZ * ly).color(midCol).endVertex();
            }
            BufferUploader.drawWithShader(disc.end());

            // Feathered penumbra transition ring (eliminates any hard stepped circle border during darken/restore!)
            BufferBuilder penumbra = tess.getBuilder();
            penumbra.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < ringPts; i++) {
                float a0 = (i / (float) ringPts) * Mth.PI;
                float a1 = ((i + 1) / (float) ringPts) * Mth.PI;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                penumbra.vertex(mat, cx + c0 * coreR,     (cy + upY * (s0 * coreR)) * ySign,     scz + upZ * (s0 * coreR)).color(midCol).endVertex();
                penumbra.vertex(mat, cx + c1 * coreR,     (cy + upY * (s1 * coreR)) * ySign,     scz + upZ * (s1 * coreR)).color(midCol).endVertex();
                penumbra.vertex(mat, cx + c1 * penumbraR, (cy + upY * (s1 * penumbraR)) * ySign, scz + upZ * (s1 * penumbraR)).color(outerClear).endVertex();
                penumbra.vertex(mat, cx + c0 * penumbraR, (cy + upY * (s0 * penumbraR)) * ySign, scz + upZ * (s0 * penumbraR)).color(outerClear).endVertex();
            }
            BufferUploader.drawWithShader(penumbra.end());

            // Radiant violet-silver eclipse diamond corona blooming gently as totality completes
            float coronaT = Mth.clamp((umbraT - 0.12F) / 0.88F, 0.0F, 1.0F);
            coronaT = coronaT * coronaT * (3.0F - 2.0F * coronaT);
            if (coronaT > 0.01F) {
                RenderSystem.blendFuncSeparate(
                        GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                        GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
                BufferBuilder corona = tess.getBuilder();
                corona.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                float rIn = MOON_DISC_RADIUS * 0.92F;
                float rOut = MOON_DISC_RADIUS * (1.28F + 0.05F * Mth.sin(time * 0.14F));
                int cInner = (Mth.clamp((int) (coronaT * (reflected ? 190.0F : 235.0F)), 0, 255) << 24) | 0xECC8FF;
                int cOuter = 0x008A48FF;
                for (int i = 0; i < ringPts; i++) {
                    float a0 = (i / (float) ringPts) * Mth.PI;
                    float a1 = ((i + 1) / (float) ringPts) * Mth.PI;
                    float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                    float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

                    corona.vertex(mat, c0 * rIn,  (cy + upY * (s0 * rIn)) * ySign,  cz + upZ * (s0 * rIn) + 0.65F).color(cInner).endVertex();
                    corona.vertex(mat, c1 * rIn,  (cy + upY * (s1 * rIn)) * ySign,  cz + upZ * (s1 * rIn) + 0.65F).color(cInner).endVertex();
                    corona.vertex(mat, c1 * rOut, (cy + upY * (s1 * rOut)) * ySign, cz + upZ * (s1 * rOut) + 0.65F).color(cOuter).endVertex();
                    corona.vertex(mat, c0 * rOut, (cy + upY * (s0 * rOut)) * ySign, cz + upZ * (s0 * rOut) + 0.65F).color(cOuter).endVertex();
                }
                BufferUploader.drawWithShader(corona.end());
                RenderSystem.defaultBlendFunc();
            }
        }
    }

    /**
     * Soft glowing nocturnal mist hugging the horizon line so the giant moon's lower edge
     * blends organically into the endless mirror water horizon.
     */
    private static void renderHorizonMist(Matrix4f mat, float eclipse) {
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        float r = 114.0F;
        int segs = 40;
        int cMid = lerpArgb(0x52214656, 0x5A2A184A, eclipse);
        int cClear = lerpArgb(0x001C3B4B, 0x00241440, eclipse);
        float bandH = 8.5F;

        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
            float x0 = Mth.cos(a0) * r, z0 = Mth.sin(a0) * r;
            float x1 = Mth.cos(a1) * r, z1 = Mth.sin(a1) * r;

            // Upper mist fade
            buf.vertex(mat, x0, 0.0F, z0).color(cMid).endVertex();
            buf.vertex(mat, x1, 0.0F, z1).color(cMid).endVertex();
            buf.vertex(mat, x1, bandH, z1).color(cClear).endVertex();
            buf.vertex(mat, x0, bandH, z0).color(cClear).endVertex();

            // Lower mist fade
            buf.vertex(mat, x0, -bandH * 0.6F, z0).color(cClear).endVertex();
            buf.vertex(mat, x1, -bandH * 0.6F, z1).color(cClear).endVertex();
            buf.vertex(mat, x1, 0.0F, z1).color(cMid).endVertex();
            buf.vertex(mat, x0, 0.0F, z0).color(cMid).endVertex();
        }
        BufferUploader.drawWithShader(buf.end());
    }

    private static int lerpArgb(int c0, int c1, float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        int a = (int) Mth.lerp(t, (c0 >>> 24) & 0xFF, (c1 >>> 24) & 0xFF);
        int r = (int) Mth.lerp(t, (c0 >>> 16) & 0xFF, (c1 >>> 16) & 0xFF);
        int g = (int) Mth.lerp(t, (c0 >>> 8) & 0xFF, (c1 >>> 8) & 0xFF);
        int b = (int) Mth.lerp(t, c0 & 0xFF, c1 & 0xFF);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}

package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.TickEvent.RenderTickEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.client.renderer.AstralRiftBlockEntityRenderer;
import net.xuwu.aetherreforged.network.ModNetworking;
import net.xuwu.aetherreforged.worldgen.lunar.LunarExpanseManager;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * Seamless 3D-to-Fullscreen Non-Pixel Spatial Tear Transition + Cutscene Control Lock:
 * 1. OPENING (0..openTicks):
 *    - Player movement, mouse turning, scrolling, and interactions are locked; camera pans smoothly
 *      dead-center onto the clicked 3D spatial tear while it swells in world space (0.00..HANDOFF_RAW).
 *    - At HANDOFF_RAW, the 3D portal cleanly passes the baton to this visually identical 2D spatial tear
 *      at the exact frozen screen coordinates, dimensions, jagged wave phase, and 50/50 Full Moon scale
 *      — tearing smoothly across the entire screen with zero seam or double-ghosting!
 * 2. HOLDING: Suppresses ReceivingLevelScreen while locking gaze dead-level North (yaw=180°, pitch=0°)
 *    onto the exact FOV-matched 50/50 horizon-bisected Full Moon & nocturnal mirror sea.
 * 3. REVEALING (24 ticks): Dissolves smoothly away while the 2D Full Moon overlaps 1:1 pixel-for-pixel
 *    with the real 3D 50/50 Full Moon in Lunar Expanse, returning full control once the veil clears.
 */
public final class AstralRiftTransition {
    public static final int TEAR_STRIPS = 36;
    public static final float HANDOFF_RAW = 0.16F;
    public static final float MOON_HEIGHT_RATIO = 0.46F;
    public static final float IDLE_JAG_FRAC = 0.085F;

    private static final ResourceLocation FULL_MOON_TEX =
            ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "textures/environment/astral_full_moon.png");

    private enum Phase { IDLE, OPENING, HOLDING, REVEALING }

    private static final int REVEAL_TICKS = 24;
    private static final int REVEAL_LOCK_TICKS = 12;
    private static final int MIN_SETTLE_TICKS = 8;
    private static final int MAX_HOLD_TICKS = 140;

    private static Phase phase = Phase.IDLE;
    private static boolean enteringLunar = true;
    private static int openDuration = LunarExpanseManager.RIFT_OPEN_TICKS;
    private static int phaseTicks = 0;
    private static int totalTicks = 0;
    private static int settleTicks = 0;
    private static boolean sawDimensionSwap = false;

    // Live 3D portal position & exact frozen handoff projection for zero-seam 3D -> 2D takeover
    @Nullable
    private static BlockPos activeRiftPos = null;
    private static float projU = 0.5F;
    private static float projV = 0.5F;
    private static float projHalfU = 0.16F;
    private static float projHalfV = 0.38F;
    private static float projMoonHalfV = 0.38F * MOON_HEIGHT_RATIO;
    private static boolean hasProjection = false;
    private static boolean projectionFrozen = false;

    // Authoritative camera-lock angles during the transition cutscene
    private static float lockedYaw = 0.0F;
    private static float lockedPitch = 0.0F;
    private static float prevLockedYaw = 0.0F;
    private static float prevLockedPitch = 0.0F;
    private static boolean hasCameraLock = false;

    private static final int STAR_N = 110;
    private static final float[] SX = new float[STAR_N];
    private static final float[] SY = new float[STAR_N];
    private static final float[] SS = new float[STAR_N];
    private static final float[] SP = new float[STAR_N];

    static {
        Random r = new Random(0xA574A17FL);
        for (int i = 0; i < STAR_N; i++) {
            SX[i] = r.nextFloat();
            SY[i] = r.nextFloat() * 0.48F; // Upper sky hemisphere (mirrored cleanly below horizon!)
            SS[i] = 0.9F + r.nextFloat() * 1.5F;
            SP[i] = r.nextFloat() * Mth.TWO_PI;
        }
    }

    private AstralRiftTransition() {}

    public static void onPacket(ModNetworking.AstralRiftTransitionPayload payload) {
        enteringLunar = payload.toLunar();
        openDuration = Math.max(18, payload.openTicks());
        activeRiftPos = new BlockPos(payload.riftX(), payload.riftY(), payload.riftZ());
        projU = 0.5F;
        projV = 0.5F;
        projHalfU = 0.16F;
        projHalfV = 0.38F;
        projMoonHalfV = projHalfV * MOON_HEIGHT_RATIO;
        hasProjection = false;
        projectionFrozen = false;
        phase = Phase.OPENING;
        phaseTicks = 0;
        totalTicks = 0;
        settleTicks = 0;
        sawDimensionSwap = false;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            lockedYaw = mc.player.getYRot();
            lockedPitch = mc.player.getXRot();
            prevLockedYaw = lockedYaw;
            prevLockedPitch = lockedPitch;
            hasCameraLock = true;
            mc.player.setSprinting(false);
        } else {
            hasCameraLock = false;
        }
        KeyMapping.releaseAll();
    }

    public static boolean isActive() {
        return phase != Phase.IDLE;
    }

    public static boolean isEnteringLunar() {
        return enteringLunar;
    }

    @Nullable
    public static BlockPos getActiveRiftPos() {
        return phase == Phase.OPENING ? activeRiftPos : null;
    }

    public static boolean isActiveRift(BlockPos pos) {
        return phase == Phase.OPENING && activeRiftPos != null && activeRiftPos.equals(pos);
    }

    /**
     * Returns true while player movement, camera turning, scrolling, and interactions must be locked.
     */
    public static boolean isLockingControls() {
        return phase == Phase.OPENING
                || phase == Phase.HOLDING
                || (phase == Phase.REVEALING && phaseTicks < REVEAL_LOCK_TICKS);
    }

    /**
     * Shared continuous wave clock used by BOTH 3D AstralRiftBlockEntityRenderer and 2D AstralRiftTransition
     * so the shimmering spatial tear edge never twitches on the 3D -> 2D handoff frame!
     */
    public static float getSharedWaveTime(@Nullable Level level, float partialTick) {
        if (level != null) {
            return (level.getGameTime() & 0xFFFFL) + partialTick;
        }
        return totalTicks + partialTick;
    }

    /**
     * Shared smooth undulating spatial-tear half-width profile used by BOTH 3D and 2D renderers.
     */
    public static float computeTearHalfWidth(float f, float maxHalfW, float waveTime,
                                             float jagAmpFrac, float rectMix) {
        float almond = Mth.sin(f * Mth.PI);
        float profile = Mth.lerp(rectMix, almond, 1.0F);
        float wave = Mth.sin(f * 19.0F + waveTime * 0.24F) * 0.55F
                + Mth.cos(f * 33.0F - waveTime * 0.36F) * 0.45F;
        float jag = wave * (maxHalfW * jagAmpFrac) * almond;
        return Math.max(maxHalfW * 0.015F, maxHalfW * profile + jag);
    }

    /**
     * Returns 0..1 expansion progress for the clicked 3D portal.
     */
    public static float getWorldRiftExpansion(BlockPos pos, float partialTick) {
        if (!isActiveRift(pos)) return 0.0F;
        return Mth.clamp((phaseTicks + partialTick) / (float) openDuration, 0.0F, 1.0F);
    }

    public static void updateProjectedRift(float u, float v, float halfU, float halfV,
                                           float moonHalfV, boolean freeze) {
        if (projectionFrozen) return;
        projU = u;
        projV = v;
        projHalfU = halfU;
        projHalfV = halfV;
        projMoonHalfV = moonHalfV;
        hasProjection = true;
        if (freeze) {
            projectionFrozen = true;
        }
    }

    public static void freezeProjectionIfNeeded() {
        projectionFrozen = true;
    }

    public static boolean isSuppressingLoadingScreen(Minecraft mc) {
        return phase == Phase.OPENING || phase == Phase.HOLDING;
    }

    public static void clearAll() {
        phase = Phase.IDLE;
        activeRiftPos = null;
        hasProjection = false;
        projectionFrozen = false;
        hasCameraLock = false;
        phaseTicks = 0;
        totalTicks = 0;
        settleTicks = 0;
        sawDimensionSwap = false;
    }

    public static void clientTick() {
        if (phase == Phase.IDLE) return;
        Minecraft mc = Minecraft.getInstance();
        totalTicks++;
        phaseTicks++;

        boolean inTargetDim = mc.level != null && (enteringLunar
                ? LunarExpanseManager.isInLunarExpanse(mc.level)
                : !LunarExpanseManager.isInLunarExpanse(mc.level));

        if (inTargetDim && totalTicks > 4) {
            sawDimensionSwap = true;
        }

        switch (phase) {
            case OPENING -> {
                if (phaseTicks >= openDuration) {
                    phase = Phase.HOLDING;
                    phaseTicks = 0;
                    settleTicks = 0;
                }
            }
            case HOLDING -> {
                if (sawDimensionSwap && mc.level != null && mc.player != null
                        && mc.level.isLoaded(mc.player.blockPosition())) {
                    settleTicks++;
                    if (settleTicks >= MIN_SETTLE_TICKS) {
                        phase = Phase.REVEALING;
                        phaseTicks = 0;
                    }
                } else if (phaseTicks >= MAX_HOLD_TICKS) {
                    phase = Phase.REVEALING;
                    phaseTicks = 0;
                }
            }
            case REVEALING -> {
                if (phaseTicks >= REVEAL_TICKS) {
                    clearAll();
                    return;
                }
            }
            case IDLE -> {
                return;
            }
        }

        if (isLockingControls() && mc.player != null) {
            consumeLockedKeys(mc);
            mc.player.setSprinting(false);
            updateLockedCameraAngles(mc);
        }
    }

    private static void updateLockedCameraAngles(Minecraft mc) {
        if (mc.player == null) return;
        if (!hasCameraLock) {
            lockedYaw = mc.player.getYRot();
            lockedPitch = mc.player.getXRot();
            prevLockedYaw = lockedYaw;
            prevLockedPitch = lockedPitch;
            hasCameraLock = true;
        }
        prevLockedYaw = lockedYaw;
        prevLockedPitch = lockedPitch;

        if (phase == Phase.OPENING && activeRiftPos != null) {
            Vec3 eye = mc.player.getEyePosition();
            double dx = (activeRiftPos.getX() + 0.5) - eye.x;
            double dy = (activeRiftPos.getY() + AstralRiftBlockEntityRenderer.PORTAL_CENTER_Y) - eye.y;
            double dz = (activeRiftPos.getZ() + 0.5) - eye.z;
            double horiz = Math.hypot(dx, dz);
            if (horiz > 0.25) {
                float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                float targetPitch = (float) Mth.clamp(-Math.toDegrees(Math.atan2(dy, horiz)), -50.0, 50.0);
                lockedYaw = Mth.rotLerp(0.32F, lockedYaw, targetYaw);
                lockedPitch = Mth.lerp(0.32F, lockedPitch, targetPitch);
            }
        } else {
            // Lock gaze dead-level North (180°, 0°) into Lunar Expanse so 2D & 3D 50/50 Full Moons align 1:1!
            float targetYaw = enteringLunar ? 180.0F : 0.0F;
            lockedYaw = targetYaw;
            prevLockedYaw = targetYaw;
            lockedPitch = 0.0F;
            prevLockedPitch = 0.0F;
        }

        mc.player.setYRot(lockedYaw);
        mc.player.setXRot(lockedPitch);
        mc.player.yRotO = prevLockedYaw;
        mc.player.xRotO = prevLockedPitch;
        mc.player.yHeadRot = lockedYaw;
        mc.player.yHeadRotO = prevLockedYaw;
    }

    private static void consumeLockedKeys(Minecraft mc) {
        if (mc.options == null) return;
        drainKey(mc.options.keyAttack);
        drainKey(mc.options.keyUse);
        drainKey(mc.options.keyPickItem);
        drainKey(mc.options.keyDrop);
        drainKey(mc.options.keySwapOffhand);
        drainKey(mc.options.keyInventory);
        drainKey(mc.options.keyJump);
        drainKey(mc.options.keyShift);
        drainKey(mc.options.keySprint);
        drainKey(mc.options.keyUp);
        drainKey(mc.options.keyDown);
        drainKey(mc.options.keyLeft);
        drainKey(mc.options.keyRight);
        for (KeyMapping hotbar : mc.options.keyHotbarSlots) {
            drainKey(hotbar);
        }
    }

    private static void drainKey(KeyMapping key) {
        key.setDown(false);
        while (key.consumeClick()) {
            // Discard buffered clicks while cutscene control lock is active
        }
    }

    // --- Client Input & Camera Lock Event Listeners (registered in ClientEvents) ---

    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!isLockingControls()) return;
        Input input = event.getInput();
        input.forwardImpulse = 0.0F;
        input.leftImpulse = 0.0F;
        input.up = false;
        input.down = false;
        input.left = false;
        input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    public static void onInteractionTriggered(InputEvent.InteractionKeyMappingTriggered event) {
        if (!isLockingControls()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        if (!isLockingControls()) return;
        event.setCanceled(true);
    }

    public static void onRenderFramePre(RenderTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.START) return;
        if (!isLockingControls() || !hasCameraLock) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.isPaused()) return;
        float pt = mc.getFrameTime();
        float yaw = Mth.rotLerp(pt, prevLockedYaw, lockedYaw);
        float pitch = Mth.lerp(pt, prevLockedPitch, lockedPitch);
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yRotO = yaw;
        mc.player.xRotO = pitch;
        mc.player.yHeadRot = yaw;
        mc.player.yHeadRotO = yaw;
    }

    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!isLockingControls() || !hasCameraLock) return;
        float pt = (float) event.getPartialTick();
        event.setYaw(Mth.rotLerp(pt, prevLockedYaw, lockedYaw));
        event.setPitch(Mth.lerp(pt, prevLockedPitch, lockedPitch));
        event.setRoll(0.0F);
    }

    // --- Seamless Fullscreen Overlay Rendering ---

    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        if (phase == Phase.IDLE) return;
        GuiGraphics g = event.getGuiGraphics();
        float pt = event.getPartialTick();
        renderOverlay(g, g.guiWidth(), g.guiHeight(), pt);
    }

    /**
     * Computes the exact GUI pixel half-size matching the 3D 50/50 Full Moon in LunarExpanseSkyEffects
     * for the player's current live FOV, ensuring pixel-for-pixel overlap upon dimension reveal!
     */
    private static float computeExactSkyMoonQuadHalfPx(int h) {
        Minecraft mc = Minecraft.getInstance();
        double fovDeg = mc.options != null ? mc.options.fov().get() : 70.0;
        double fovRad = Math.toRadians(Mth.clamp(fovDeg, 30.0, 110.0));
        float tanHalf = (float) Math.tan(fovRad * 0.5);
        return (h * 0.5F) * (LunarExpanseSkyEffects.MOON_QUAD_HALF / LunarExpanseSkyEffects.MOON_DIST) / Math.max(0.15F, tanHalf);
    }

    public static void renderOverlay(GuiGraphics g, int w, int h, float partialTick) {
        if (phase == Phase.IDLE || w <= 0 || h <= 0) return;

        Minecraft mc = Minecraft.getInstance();
        float waveTime = getSharedWaveTime(mc.level, partialTick);
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 800.0F);
        Matrix4f mat = g.pose().last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        float exactMoonHalf = computeExactSkyMoonQuadHalfPx(h);

        try {
            if (phase == Phase.OPENING) {
                float raw = Mth.clamp((phaseTicks + partialTick) / (float) openDuration, 0.0F, 1.0F);
                // 0.00..HANDOFF_RAW: The actual 3D non-pixel portal swells in-world; at HANDOFF_RAW we seamlessly take over!
                if (raw >= HANDOFF_RAW) {
                    float expandT = Mth.clamp((raw - HANDOFF_RAW) / (1.0F - HANDOFF_RAW), 0.0F, 1.0F);
                    float easedPos = expandT * expandT * (3.0F - 2.0F * expandT);
                    float easedSize = (float) Math.pow(expandT, 1.75);

                    float startCx = hasProjection ? (projU * w) : (w * 0.5F);
                    float startCy = hasProjection ? (projV * h) : (h * 0.5F);
                    float startHalfW = hasProjection ? (projHalfU * w) : (w * 0.16F);
                    // Keep initial 2D tear height cleanly inside viewport at handoff so top/bottom diamond tips never clip flat!
                    float startHalfH = hasProjection ? Math.min(projHalfV * h, h * 0.46F) : (h * 0.38F);
                    float startMoonHalf = hasProjection ? (projMoonHalfV * h) : (startHalfH * MOON_HEIGHT_RATIO);

                    float cx = Mth.lerp(easedPos, startCx, w * 0.5F);
                    float cy = Mth.lerp(easedPos, startCy, h * 0.5F);
                    float halfW = Mth.lerp(easedSize, startHalfW, Math.max(w, h) * 0.85F);
                    float halfH = Mth.lerp(easedSize, startHalfH, h * 1.15F);
                    float moonHalf = Mth.lerp(easedPos, startMoonHalf, exactMoonHalf);

                    renderExpandingPortalTear(mat, w, h, cx, cy, halfW, halfH, moonHalf, waveTime, 1.0F, expandT);
                }
            } else if (phase == Phase.HOLDING) {
                renderFullMoonHorizonVeil(mat, w, h, exactMoonHalf, waveTime, 1.0F);
            } else if (phase == Phase.REVEALING) {
                float t = Mth.clamp((phaseTicks + partialTick) / (float) REVEAL_TICKS, 0.0F, 1.0F);
                float alpha = 1.0F - (t * t * (3.0F - 2.0F * t));
                renderFullMoonHorizonVeil(mat, w, h, exactMoonHalf, waveTime, alpha);
            }
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            g.pose().popPose();
        }
    }

    private static void renderExpandingPortalTear(Matrix4f mat, int w, int h,
                                                  float cx, float cy, float halfW, float halfH,
                                                  float moonHalf, float waveTime, float alpha, float expandT) {
        int strips = TEAR_STRIPS;
        float topY = cy - halfH;
        float botY = cy + halfH;
        if (expandT > 0.72F) {
            float fullSnap = (expandT - 0.72F) / 0.28F;
            topY = Mth.lerp(fullSnap, topY, -2.0F);
            botY = Mth.lerp(fullSnap, botY, h + 2.0F);
        }

        // Keep crisp diamond tips until the tear tips have cleanly cleared past the top & bottom of the viewport!
        float rectMix = Mth.clamp((expandT - 0.48F) / 0.38F, 0.0F, 1.0F);
        float jagFrac = Mth.lerp(expandT, IDLE_JAG_FRAC, 0.018F);

        float[] leftX = new float[strips + 1];
        float[] rightX = new float[strips + 1];
        float[] ys = new float[strips + 1];

        for (int i = 0; i <= strips; i++) {
            float f = i / (float) strips;
            ys[i] = Mth.lerp(f, topY, botY);
            float localHalf = computeTearHalfWidth(f, halfW, waveTime, jagFrac, rectMix);
            if (expandT > 0.84F) {
                float snap = (expandT - 0.84F) / 0.16F;
                localHalf = Mth.lerp(snap, localHalf, Math.max(w, h) * 0.90F);
            }
            leftX[i] = cx - localHalf;
            rightX[i] = cx + localHalf;
        }

        int glowRgb = enteringLunar ? 0x52E2FF : 0x8CE8FF;
        int coreRgb = 0xECFCFF;
        Tesselator tess = Tesselator.getInstance();

        // 1. Wide silky feathered outer atmospheric aura (matches 3D Layer 1 identically, fades as edges sweep offscreen)
        if (expandT < 0.94F) {
            float edgeFade = Mth.clamp((0.94F - expandT) / 0.24F, 0.0F, 1.0F) * alpha;
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder aura = tess.getBuilder();
            aura.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            float outerSpread = Math.min(w * 0.22F, halfW * 0.42F + 14.0F);
            int auraCol = ((int) (edgeFade * 125.0F) << 24) | glowRgb;
            int auraZero = glowRgb; // alpha = 0
            for (int i = 0; i < strips; i++) {
                float f0 = i / (float) strips;
                float f1 = (i + 1) / (float) strips;
                float tap0 = Mth.lerp(rectMix, 0.22F + 0.78F * Mth.sin(f0 * Mth.PI), 1.0F);
                float tap1 = Mth.lerp(rectMix, 0.22F + 0.78F * Mth.sin(f1 * Mth.PI), 1.0F);
                float o0 = outerSpread * tap0;
                float o1 = outerSpread * tap1;
                addRibbonQuad(aura, mat, leftX[i] - o0, leftX[i], leftX[i + 1] - o1, leftX[i + 1], ys[i], ys[i + 1], auraZero, auraCol);
                addRibbonQuad(aura, mat, rightX[i], rightX[i] + o0, rightX[i + 1], rightX[i + 1] + o1, ys[i], ys[i + 1], auraCol, auraZero);
            }
            drawMesh(aura);
            RenderSystem.defaultBlendFunc();
        }

        // 2. Deep nocturnal-teal cosmos + mirrored sea interior (matches 3D Layer 2 & LunarExpanseSkyEffects!)
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder interior = tess.getBuilder();
        interior.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float gradHalfSpan = Mth.lerp(Mth.clamp(expandT * 1.25F, 0.0F, 1.0F), Math.max(1.0F, halfH), Math.max(1.0F, h * 0.5F));
        for (int i = 0; i < strips; i++) {
            int c0 = skyColorAtScreenY(ys[i], cy, gradHalfSpan, enteringLunar, a);
            int c1 = skyColorAtScreenY(ys[i + 1], cy, gradHalfSpan, enteringLunar, a);
            interior.vertex(mat, leftX[i],     ys[i],     0.0F).color(c0).endVertex();
            interior.vertex(mat, leftX[i + 1], ys[i + 1], 0.0F).color(c1).endVertex();
            interior.vertex(mat, rightX[i + 1], ys[i + 1], 0.0F).color(c1).endVertex();
            interior.vertex(mat, rightX[i],     ys[i],     0.0F).color(c0).endVertex();
        }
        drawMesh(interior);

        // 3. Pinpoint diamond stars & mirrored sea stars strictly masked inside the tear (matches 3D Layer 3!)
        renderStarsMasked(mat, w, h, cy, ys, leftX, rightX, strips, waveTime, alpha);

        // 4. Per-strip almond-clipped 50/50 Full Moon + feathered horizon mist (matches 3D Layer 4 identically!)
        if (enteringLunar) {
            renderAlmondClippedMoon2D(tess, mat, cx, cy, ys, leftX, rightX, strips, moonHalf, alpha);
        } else {
            // Return Rift ethereal Aether horizon glow
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder mist = tess.getBuilder();
            mist.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            float mh = Math.max(12.0F, halfH * 0.24F);
            int mMid = (Mth.clamp((int) (alpha * 105.0F), 0, 255) << 24) | 0xC8F4FF;
            int mZero = 0x00C8F4FF;
            addHorizontalMistClipped2D(mist, mat, ys, leftX, rightX, strips, cy - mh, cy, mZero, mMid);
            addHorizontalMistClipped2D(mist, mat, ys, leftX, rightX, strips, cy, cy + mh, mMid, mZero);
            drawMesh(mist);
            RenderSystem.defaultBlendFunc();
        }

        // 5. Blazing 3-ribbon feathered crystal tear lips + smooth needle tip flares (matches 3D Layers 5 & 6!)
        if (expandT < 0.94F) {
            float edgeFade = Mth.clamp((0.94F - expandT) / 0.22F, 0.0F, 1.0F) * alpha;
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder edges = tess.getBuilder();
            edges.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

            int outerGlow = ((int) (edgeFade * 185.0F) << 24) | glowRgb;
            int coreGlow = ((int) (edgeFade * 255.0F) << 24) | coreRgb;
            int clear = glowRgb; // alpha = 0
            float glowW = Math.min(w * 0.10F, Math.max(10.0F, halfW * 0.26F));
            float coreW = Math.min(7.0F, Math.max(2.2F, halfW * 0.045F));

            for (int i = 0; i < strips; i++) {
                float f0 = i / (float) strips;
                float f1 = (i + 1) / (float) strips;
                float tip0 = Mth.lerp(rectMix, 0.28F + 0.72F * Mth.sin(f0 * Mth.PI), 1.0F);
                float tip1 = Mth.lerp(rectMix, 0.28F + 0.72F * Mth.sin(f1 * Mth.PI), 1.0F);
                float gw0 = glowW * tip0, gw1 = glowW * tip1;
                float cw0 = coreW * tip0, cw1 = coreW * tip1;
                float y0 = ys[i], y1 = ys[i + 1];

                addRibbonQuad(edges, mat, leftX[i] - gw0, leftX[i], leftX[i + 1] - gw1, leftX[i + 1], y0, y1, clear, outerGlow);
                addRibbonQuad(edges, mat, leftX[i] - cw0, leftX[i] + cw0, leftX[i + 1] - cw1, leftX[i + 1] + cw1, y0, y1, coreGlow, coreGlow);
                addRibbonQuad(edges, mat, leftX[i], leftX[i] + gw0 * 0.72F, leftX[i + 1], leftX[i + 1] + gw1 * 0.72F, y0, y1, outerGlow, clear);

                addRibbonQuad(edges, mat, rightX[i] - gw0 * 0.72F, rightX[i], rightX[i + 1] - gw1 * 0.72F, rightX[i + 1], y0, y1, clear, outerGlow);
                addRibbonQuad(edges, mat, rightX[i] - cw0, rightX[i] + cw0, rightX[i + 1] - cw1, rightX[i + 1] + cw1, y0, y1, coreGlow, coreGlow);
                addRibbonQuad(edges, mat, rightX[i], rightX[i] + gw0, rightX[i + 1], rightX[i + 1] + gw1, y0, y1, outerGlow, clear);
            }
            drawMesh(edges);

            // Silky needle flares at top/bottom tips while tips are still on screen (fade out cleanly as rectMix -> 1)
            float tipFlareAlpha = (1.0F - rectMix) * edgeFade;
            if (tipFlareAlpha > 0.02F) {
                BufferBuilder flares = tess.getBuilder();
                flares.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                float rx = Math.max(8.0F, halfW * 0.16F);
                float ry = Math.max(22.0F, halfH * 0.24F);
                int cA = Mth.clamp((int) (tipFlareAlpha * 215.0F), 0, 255);
                addSmoothNeedleFlare2D(flares, mat, cx, topY, rx, ry, coreRgb, glowRgb, cA);
                addSmoothNeedleFlare2D(flares, mat, cx, botY, rx, ry, coreRgb, glowRgb, cA);
                drawMesh(flares);
            }
            RenderSystem.defaultBlendFunc();
        }
    }

    private static void renderFullMoonHorizonVeil(Matrix4f mat, int w, int h,
                                                  float exactMoonHalf, float waveTime, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        if (a <= 0) return;

        float cy = h * 0.5F;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder bg = tess.getBuilder();
        bg.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        // Multi-band sky + mirror sea backdrop matching LunarExpanseSkyEffects colors!
        float[] bandY = {0.0F, h * 0.24F, h * 0.44F, cy, h * 0.56F, h * 0.76F, (float) h};
        int[] cols = enteringLunar
                ? new int[]{
                        (a << 24) | 0x040B14,
                        (a << 24) | 0x0B1E2E,
                        (a << 24) | 0x193949,
                        (a << 24) | 0x214556,
                        (a << 24) | 0x132E3E,
                        (a << 24) | 0x0A1C2A,
                        (a << 24) | 0x040B14
                }
                : new int[]{
                        (a << 24) | 0x060E1C,
                        (a << 24) | 0x122A3E,
                        (a << 24) | 0x224960,
                        (a << 24) | 0x2B5870,
                        (a << 24) | 0x224960,
                        (a << 24) | 0x122A3E,
                        (a << 24) | 0x060E1C
                };
        for (int i = 0; i < bandY.length - 1; i++) {
            bg.vertex(mat, 0, bandY[i], 0).color(cols[i]).endVertex();
            bg.vertex(mat, 0, bandY[i + 1], 0).color(cols[i + 1]).endVertex();
            bg.vertex(mat, w, bandY[i + 1], 0).color(cols[i + 1]).endVertex();
            bg.vertex(mat, w, bandY[i], 0).color(cols[i]).endVertex();
        }
        drawMesh(bg);

        renderStarsMasked(mat, w, h, cy, null, null, null, 0, waveTime, alpha);
        if (enteringLunar) {
            renderBisectedFullMoonFull(tess, mat, w * 0.5F, cy, exactMoonHalf, w * 0.5F, alpha);
        }
    }

    /**
     * Renders the 50/50 pale jade-silver Full Moon strictly clipped per strip inside the exact
     * undulating almond silhouette of the expanding 2D tear!
     */
    private static void renderAlmondClippedMoon2D(Tesselator tess, Matrix4f mat, float cx, float cy,
                                                  float[] ys, float[] leftX, float[] rightX, int strips,
                                                  float moonHalf, float alpha) {
        if (alpha <= 0.01F || moonHalf <= 2.0F) return;

        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, FULL_MOON_TEX);

        int aSky = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        int aRef = Mth.clamp((int) (alpha * 185.0F), 0, 255);
        int colSky = (aSky << 24) | 0xFFFFFF;
        int colRef = (aRef << 24) | 0xB8E2EC;

        float moonTop = cy - moonHalf;
        float moonBot = cy + moonHalf;

        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < strips; i++) {
            float y0 = ys[i];
            float y1 = ys[i + 1];
            if (y1 <= moonTop || y0 >= moonBot) continue;

            // Upper sky semicircle (y in [moonTop, cy])
            if (y0 < cy && y1 > moonTop) {
                float ya = Math.max(y0, moonTop);
                float yb = Math.min(y1, cy);
                if (yb > ya + 0.05F) {
                    emitClippedMoonBand2D(buf, mat, cx, cy, y0, y1, leftX[i], rightX[i], leftX[i + 1], rightX[i + 1],
                            ya, yb, moonHalf, true, colSky);
                }
            }
            // Lower mirrored sea reflection semicircle (y in [cy, moonBot])
            if (y0 < moonBot && y1 > cy) {
                float ya = Math.max(y0, cy);
                float yb = Math.min(y1, moonBot);
                if (yb > ya + 0.05F) {
                    emitClippedMoonBand2D(buf, mat, cx, cy, y0, y1, leftX[i], rightX[i], leftX[i + 1], rightX[i + 1],
                            ya, yb, moonHalf, false, colRef);
                }
            }
        }
        drawMesh(buf);

        // Delicate feathered teal horizon mist kissing the 50/50 water seam
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder mist = tess.getBuilder();
        mist.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float mh = Math.max(4.0F, moonHalf * 0.10F);
        int mMid = (Mth.clamp((int) (alpha * 82.0F), 0, 255) << 24) | 0x244A5B;
        int mZero = 0x00244A5B;
        addHorizontalMistClipped2D(mist, mat, ys, leftX, rightX, strips, cy - mh, cy, mZero, mMid);
        addHorizontalMistClipped2D(mist, mat, ys, leftX, rightX, strips, cy, cy + mh, mMid, mZero);
        drawMesh(mist);
    }

    private static void emitClippedMoonBand2D(BufferBuilder buf, Matrix4f mat, float cx, float cy,
                                              float y0, float y1, float l0, float r0, float l1, float r1,
                                              float ya, float yb, float moonHalf, boolean upperSky, int col) {
        float span = Math.max(1.0E-4F, y1 - y0);
        float ta = (ya - y0) / span;
        float tb = (yb - y0) / span;

        float xaL = Math.max(cx - moonHalf, Mth.lerp(ta, l0, l1));
        float xaR = Math.min(cx + moonHalf, Mth.lerp(ta, r0, r1));
        float xbL = Math.max(cx - moonHalf, Mth.lerp(tb, l0, l1));
        float xbR = Math.min(cx + moonHalf, Mth.lerp(tb, r0, r1));
        if (xaR <= xaL + 0.05F && xbR <= xbL + 0.05F) return;
        if (xaR < xaL) xaR = xaL;
        if (xbR < xbL) xbR = xbL;

        float uaL = 0.5F + (xaL - cx) / (2.0F * moonHalf);
        float uaR = 0.5F + (xaR - cx) / (2.0F * moonHalf);
        float ubL = 0.5F + (xbL - cx) / (2.0F * moonHalf);
        float ubR = 0.5F + (xbR - cx) / (2.0F * moonHalf);

        float va = upperSky
                ? 0.5F * (1.0F - (cy - ya) / moonHalf)
                : 0.5F * (1.0F - (ya - cy) / moonHalf);
        float vb = upperSky
                ? 0.5F * (1.0F - (cy - yb) / moonHalf)
                : 0.5F * (1.0F - (yb - cy) / moonHalf);

        buf.vertex(mat, xaL, ya, 0.0F).uv(uaL, va).color(col).endVertex();
        buf.vertex(mat, xbL, yb, 0.0F).uv(ubL, vb).color(col).endVertex();
        buf.vertex(mat, xbR, yb, 0.0F).uv(ubR, vb).color(col).endVertex();
        buf.vertex(mat, xaR, ya, 0.0F).uv(uaR, va).color(col).endVertex();
    }

    private static void addHorizontalMistClipped2D(BufferBuilder buf, Matrix4f mat,
                                                   float[] ys, float[] leftX, float[] rightX, int strips,
                                                   float yTopBand, float yBotBand, int colTop, int colBot) {
        float bSpan = Math.max(1.0E-4F, yBotBand - yTopBand);
        for (int i = 0; i < strips; i++) {
            float y0 = ys[i];
            float y1 = ys[i + 1];
            if (y1 <= yTopBand || y0 >= yBotBand) continue;
            float ya = Math.max(y0, yTopBand);
            float yb = Math.min(y1, yBotBand);
            if (yb <= ya + 0.05F) continue;
            float span = Math.max(1.0E-4F, y1 - y0);
            float la = Mth.lerp((ya - y0) / span, leftX[i], leftX[i + 1]);
            float ra = Mth.lerp((ya - y0) / span, rightX[i], rightX[i + 1]);
            float lb = Mth.lerp((yb - y0) / span, leftX[i], leftX[i + 1]);
            float rb = Mth.lerp((yb - y0) / span, rightX[i], rightX[i + 1]);
            int ca = lerpArgb(colTop, colBot, (ya - yTopBand) / bSpan);
            int cb = lerpArgb(colTop, colBot, (yb - yTopBand) / bSpan);
            buf.vertex(mat, la, ya, 0.0F).color(ca).endVertex();
            buf.vertex(mat, lb, yb, 0.0F).color(cb).endVertex();
            buf.vertex(mat, rb, yb, 0.0F).color(cb).endVertex();
            buf.vertex(mat, ra, ya, 0.0F).color(ca).endVertex();
        }
    }

    private static void renderBisectedFullMoonFull(Tesselator tess, Matrix4f mat, float cx, float cy,
                                                   float moonHalf, float maxHalfW, float alpha) {
        if (alpha <= 0.01F || moonHalf <= 2.0F) return;

        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, FULL_MOON_TEX);

        int aSky = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        int aRef = Mth.clamp((int) (alpha * 185.0F), 0, 255);
        int colSky = (aSky << 24) | 0xFFFFFF;
        int colRef = (aRef << 24) | 0xB8E2EC;

        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.vertex(mat, cx - moonHalf, cy - moonHalf, 0.0F).uv(0.0F, 0.0F).color(colSky).endVertex();
        buf.vertex(mat, cx - moonHalf, cy,            0.0F).uv(0.0F, 0.5F).color(colSky).endVertex();
        buf.vertex(mat, cx + moonHalf, cy,            0.0F).uv(1.0F, 0.5F).color(colSky).endVertex();
        buf.vertex(mat, cx + moonHalf, cy - moonHalf, 0.0F).uv(1.0F, 0.0F).color(colSky).endVertex();

        buf.vertex(mat, cx - moonHalf, cy,            0.0F).uv(0.0F, 0.5F).color(colRef).endVertex();
        buf.vertex(mat, cx - moonHalf, cy + moonHalf, 0.0F).uv(0.0F, 0.0F).color(colRef).endVertex();
        buf.vertex(mat, cx + moonHalf, cy + moonHalf, 0.0F).uv(1.0F, 0.0F).color(colRef).endVertex();
        buf.vertex(mat, cx + moonHalf, cy,            0.0F).uv(1.0F, 0.5F).color(colRef).endVertex();
        drawMesh(buf);

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder mist = tess.getBuilder();
        mist.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int mMid = (Mth.clamp((int) (alpha * 78.0F), 0, 255) << 24) | 0x244A5B;
        int mClear = 0x00244A5B;
        float mh = Math.max(4.0F, moonHalf * 0.09F);
        mist.vertex(mat, cx - maxHalfW, cy - mh, 0.0F).color(mClear).endVertex();
        mist.vertex(mat, cx - maxHalfW, cy,      0.0F).color(mMid).endVertex();
        mist.vertex(mat, cx + maxHalfW, cy,      0.0F).color(mMid).endVertex();
        mist.vertex(mat, cx + maxHalfW, cy - mh, 0.0F).color(mClear).endVertex();

        mist.vertex(mat, cx - maxHalfW, cy,      0.0F).color(mMid).endVertex();
        mist.vertex(mat, cx - maxHalfW, cy + mh, 0.0F).color(mClear).endVertex();
        mist.vertex(mat, cx + maxHalfW, cy + mh, 0.0F).color(mClear).endVertex();
        mist.vertex(mat, cx + maxHalfW, cy,      0.0F).color(mMid).endVertex();
        drawMesh(mist);
    }

    private static int skyColorAtScreenY(float y, float cy, float halfSpan, boolean toLunar, int alphaByte) {
        float norm = Mth.clamp(Math.abs(y - cy) / Math.max(1.0F, halfSpan), 0.0F, 1.0F);
        if (!toLunar) {
            int horizonRgb = 0x2B5870;
            int midRgb = 0x122A3E;
            int deepRgb = 0x060E1C;
            int rgb = norm < 0.45F
                    ? lerpRgb(horizonRgb, midRgb, norm / 0.45F)
                    : lerpRgb(midRgb, deepRgb, (norm - 0.45F) / 0.55F);
            return (alphaByte << 24) | rgb;
        }
        int horizonRgb = y <= cy ? 0x214556 : 0x173545;
        int midRgb = y <= cy ? 0x0C2030 : 0x091826;
        int deepRgb = 0x040B14;
        int rgb = norm < 0.45F
                ? lerpRgb(horizonRgb, midRgb, norm / 0.45F)
                : lerpRgb(midRgb, deepRgb, (norm - 0.45F) / 0.55F);
        return (alphaByte << 24) | rgb;
    }

    private static void renderStarsMasked(Matrix4f mat, int w, int h, float cy,
                                          @Nullable float[] ys, @Nullable float[] leftX, @Nullable float[] rightX,
                                          int strips, float waveTime, float alpha) {
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < STAR_N; i++) {
            float x = SX[i] * w;
            float ySky = SY[i] * h;
            float yRef = cy + (cy - ySky);
            float tw = 0.50F + 0.50F * Mth.sin(waveTime * 0.12F + SP[i]);
            int rgb = (i % 5 == 0) ? 0x98ECF4 : 0xF0FAFC;
            float r = SS[i];

            for (int pass = 0; pass < 2; pass++) {
                float y = pass == 0 ? ySky : yRef;
                if (y < 0.0F || y > h) continue;
                if (ys != null && leftX != null && rightX != null && strips > 0) {
                    if (y < ys[0] || y > ys[strips]) continue;
                    int idx = Mth.clamp((int) (((y - ys[0]) / Math.max(1.0F, ys[strips] - ys[0])) * strips), 0, strips);
                    if (x < leftX[idx] + 2.5F || x > rightX[idx] - 2.5F) continue;
                }
                int sa = Mth.clamp((int) (tw * alpha * (pass == 0 ? 225.0F : 135.0F)), 0, 255);
                if (sa <= 4) continue;
                int col = (sa << 24) | rgb;
                // Delicate pinpoint diamond star matching 3D Layer 3
                buf.vertex(mat, x,     y - r * 1.25F, 0.0F).color(col).endVertex();
                buf.vertex(mat, x - r, y,             0.0F).color(col).endVertex();
                buf.vertex(mat, x,     y + r * 1.25F, 0.0F).color(col).endVertex();
                buf.vertex(mat, x + r, y,             0.0F).color(col).endVertex();
            }
        }
        drawMesh(buf);
        RenderSystem.defaultBlendFunc();
    }

    private static void addSmoothNeedleFlare2D(BufferBuilder buf, Matrix4f mat, float cx, float cy,
                                               float rx, float ry, int coreRgb, int glowRgb, int coreAlpha) {
        int cCenter = (coreAlpha << 24) | coreRgb;
        int gCenter = ((coreAlpha / 2) << 24) | glowRgb;
        int cZero = glowRgb; // alpha = 0
        addFeatheredDiamond2D(buf, mat, cx, cy, rx * 1.9F, ry * 1.45F, gCenter, cZero);
        addFeatheredDiamond2D(buf, mat, cx, cy, rx, ry, cCenter, cZero);
    }

    private static void addFeatheredDiamond2D(BufferBuilder buf, Matrix4f mat, float cx, float cy,
                                              float rx, float ry, int centerCol, int edgeCol) {
        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();
        buf.vertex(mat, cx,      cy - ry, 0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx + rx, cy,      0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();

        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();
        buf.vertex(mat, cx + rx, cy,      0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx,      cy + ry, 0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();

        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();
        buf.vertex(mat, cx,      cy + ry, 0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx - rx, cy,      0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();

        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();
        buf.vertex(mat, cx - rx, cy,      0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx,      cy - ry, 0.0F).color(edgeCol).endVertex();
        buf.vertex(mat, cx,      cy,      0.0F).color(centerCol).endVertex();
    }

    private static void addRibbonQuad(BufferBuilder buf, Matrix4f mat,
                                      float x0L, float x0R, float x1L, float x1R,
                                      float y0, float y1, int colL, int colR) {
        buf.vertex(mat, x0L, y0, 0.0F).color(colL).endVertex();
        buf.vertex(mat, x1L, y1, 0.0F).color(colL).endVertex();
        buf.vertex(mat, x1R, y1, 0.0F).color(colR).endVertex();
        buf.vertex(mat, x0R, y0, 0.0F).color(colR).endVertex();
    }

    public static int lerpRgb(int c0, int c1, float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        int r = (int) Mth.lerp(t, (c0 >>> 16) & 0xFF, (c1 >>> 16) & 0xFF);
        int g = (int) Mth.lerp(t, (c0 >>> 8) & 0xFF, (c1 >>> 8) & 0xFF);
        int b = (int) Mth.lerp(t, c0 & 0xFF, c1 & 0xFF);
        return (r << 16) | (g << 8) | b;
    }

    private static int lerpArgb(int c0, int c1, float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        int a = (int) Mth.lerp(t, (c0 >>> 24) & 0xFF, (c1 >>> 24) & 0xFF);
        int rgb = lerpRgb(c0 & 0xFFFFFF, c1 & 0xFFFFFF, t);
        return (a << 24) | rgb;
    }

    private static void drawMesh(BufferBuilder bb) {
        BufferBuilder.RenderedBuffer mesh = bb.endOrDiscardIfEmpty();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }
}

package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent.RenderTickEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.xuwu.aetherreforged.client.renderer.AstralRiftBlockEntityRenderer;
import net.xuwu.aetherreforged.worldgen.lunar.LunarExpanseManager;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Full Iris / Oculus shaderpack compatibility coordinator for all Lunar Expanse, Astral Lunaris,
 * Diamond Acropolis, and custom-GLSL-shader rendering systems.
 * <p>
 * When no shaderpack is active, every renderer runs along its exact zero-overhead vanilla path.
 * When an Iris / Oculus shaderpack IS active:
 * <ol>
 *   <li>All custom VFX / mirror / portal renderers skip Iris's shadow pass cleanly.</li>
 *   <li>Custom core GLSL shaders ({@code lunar_spell_energy}, {@code lunar_mirror_water},
 *       {@code lunar_arena_barrier}) never write into Iris's MRT G-buffer (which would corrupt
 *       normals/lightmaps or be overwritten/blacked out by deferred/composite passes).</li>
 *   <li>At {@link RenderLevelStageEvent.Stage#AFTER_ENTITIES}, we capture the exact 3D camera
 *       ModelView &amp; Projection matrices while Iris's world depth buffer is populated.</li>
 *   <li>At {@link RenderLevelStageEvent.Stage#AFTER_LEVEL} — right after Iris finishes its
 *       {@code deferred}, {@code hand}, {@code composite}, and {@code final} passes and binds
 *       {@code mainRenderTarget} with intact scene + hand depth ({@code depthtex0}) — we composite
 *       all 6 layers in strict back-to-front order with full depth occlusion against terrain,
 *       shader-lit entities, and the first-person hand:
 *       Sky &amp; 50/50 Full Moon (at depth=1.0) -&gt; Mirrored Custom-Shader VFX -&gt;
 *       GLSL Mirror Water Plane -&gt; Main Custom-Shader Entity VFX -&gt;
 *       World Spell VFX / Ribbons / Particles / Air Wall -&gt; Daylight Dome &amp; Astral Rift!</li>
 * </ol>
 */
public final class LunarShaderCompat {
    private static final Matrix4f CAPTURED_MODEL_VIEW = new Matrix4f();
    private static final Matrix4f CAPTURED_PROJECTION = new Matrix4f();

    private static boolean activeThisFrame = false;
    private static boolean matricesCaptured = false;

    private LunarShaderCompat() {}

    /** True if an Iris / Oculus shaderpack is currently enabled and compiled. */
    public static boolean isShaderPackActive() {
        return SolarShaderBridge.enabled();
    }

    /** True during Iris / Oculus sun/moon shadow-map rendering passes. */
    public static boolean isRenderingShadowPass() {
        return SolarShaderBridge.shadowPass();
    }

    /**
     * Frame-latched flag telling Lunar / Acropolis custom-shader renderers to defer
     * drawing until our coordinated post-composite {@code AFTER_LEVEL} pass.
     */
    public static boolean shouldDeferToAfterLevel() {
        return activeThisFrame && !SolarShaderBridge.shadowPass();
    }

    public static void clearAll() {
        activeThisFrame = false;
        matricesCaptured = false;
        LunarSpellShaders.clearDeferred();
    }

    public static void onRenderFramePre(RenderTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.START) return;
        // Release any leftover deferred meshes if a previous frame exited early (e.g., world change / menu).
        LunarSpellShaders.clearDeferred();
        matricesCaptured = false;
        activeThisFrame = SolarShaderBridge.enabled();
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if ((!activeThisFrame && !LunarFinale.isVoid(Minecraft.getInstance().level)) || SolarShaderBridge.shadowPass()) {
            return;
        }
        RenderLevelStageEvent.Stage stage = event.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            captureCameraMatrices(event);
            return;
        }
        if (stage != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !matricesCaptured) {
            LunarSpellShaders.clearDeferred();
            AstralRiftBlockEntityRenderer.clearQueue();
            matricesCaptured = false;
            return;
        }

        matricesCaptured = false;
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float pt = event.getPartialTick();
        boolean inLunar = LunarExpanseManager.isInLunarExpanse(level);

        // Bind Minecraft's mainRenderTarget (color = final shaderpack scene + hand, depth = full depthtex0!)
        mc.getMainRenderTarget().bindWrite(true);
        GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);

        var mvStack = RenderSystem.getModelViewStack();
        Matrix4f prevProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting prevSorting = RenderSystem.getVertexSorting();
        var prevShader = RenderSystem.getShader();

        mvStack.pushPose();
        try {
            mvStack.last().pose().set(CAPTURED_MODEL_VIEW);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(CAPTURED_PROJECTION, VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.enableDepthTest();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            PoseStack identityPose = new PoseStack();

            // Vanilla and shader packs use the same camera for the idle rift and
            // its expansion. Darken the world first so the portal is never masked.
            if (LunarFinale.isVoid(level)) {
                Matrix4f clip = new Matrix4f(CAPTURED_PROJECTION).mul(CAPTURED_MODEL_VIEW);
                if (clip.isFinite() && Math.abs(clip.determinant()) > 1.0e-8F) {
                    LunarFinale.compose(level, cam, pt, clip);
                }
                AstralRiftBlockEntityRenderer.renderQueuedRifts(level, camera, pt, identityPose,
                        CAPTURED_MODEL_VIEW, CAPTURED_PROJECTION);
                return;
            }

            // LAYER 1 (Lunar Expanse): Midnight Sky Dome, Milky Way, 1,140 Stars & 50/50 Colossal Full Moon
            // Rendered cleanly at depth == 1.0 (glDepthRange 1.0..1.0 + GL_LEQUAL) so shaderpacks NEVER erase the moon
            // while Boss, Mirrored Boss, Victory Dais, and First-Person Hand (depth < 1.0) stay 100% intact!
            if (inLunar) {
                LunarExpanseSkyEffects.renderSkyPostComposite(level, pt, CAPTURED_MODEL_VIEW);
                // Re-apply world ModelView after sky rotation-only pass
                mvStack.last().pose().set(CAPTURED_MODEL_VIEW);
                RenderSystem.applyModelViewMatrix();
            }

            // LAYER 2 (Lunar Expanse): Queued Mirrored Custom-Shader Entity VFX below WATER_Y (with CW winding)
            if (inLunar && cam.y >= LunarMirrorWaterRenderer.WATER_Y - 0.02) {
                GL11.glFrontFace(GL11.GL_CW);
                try {
                    LunarSpellShaders.flushDeferred(true);
                } finally {
                    GL11.glFrontFace(GL11.GL_CCW);
                }
            } else {
                LunarSpellShaders.discardDeferred(true);
            }

            // LAYER 3 (Lunar Expanse): Shimmering Liquid-Silver GLSL Mirror Water Plane at WATER_Y
            if (inLunar && cam.y >= LunarMirrorWaterRenderer.WATER_Y - 0.02) {
                LunarMirrorWaterRenderer.renderMirrorWaterPlaneDeferred(level, cam, pt, identityPose);
            }

            // LAYER 4 (All Dimensions): Queued Main Custom-Shader Entity VFX
            // (Dual-Layer Moon Cubes, Astral Mirrors, Crescent Waves, Danmaku Bolts, Lances, Comets, Boss Tendrils)
            LunarSpellShaders.flushDeferred(false);

            // LAYER 5 (All Dimensions): World-Space Illusioner Spell VFX, Silk Ribbons, Star Particles & Mirror Air Wall
            CataclysmLunarVfx.renderAll(level, camera, pt, identityPose);
            if (inLunar && mc.player != null) {
                LunarArenaBarrierRenderer.renderBarrier(level, mc.player, camera, pt, identityPose);
            }

            // LAYER 6 (All Dimensions): Diamond Acropolis Daylight Dome & Feathered 3D Astral Rift Portal
            DaylightDomeRenderer.renderDomes(level, mc.player, camera, pt, identityPose);
            AstralRiftBlockEntityRenderer.renderQueuedRifts(level, camera, pt, identityPose,
                    CAPTURED_MODEL_VIEW, CAPTURED_PROJECTION);
        } finally {
            LunarSpellShaders.clearDeferred();
            AstralRiftBlockEntityRenderer.clearQueue();
            GL11.glDepthRange(0.0, 1.0);
            GL11.glFrontFace(GL11.GL_CCW);
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            mvStack.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(prevProj, prevSorting);
            RenderSystem.setShader(() -> prevShader);
        }
    }

    /**
     * The water and barrier shaders need world-relative Position values before camera rotation.
     * Forge 1.20.1 supplies that rotation in the event pose instead of ModelViewMat.
     */
    static void withWorldView(PoseStack pose, Runnable draw) {
        PoseStack matrices = RenderSystem.getModelViewStack();
        matrices.pushPose();
        try {
            matrices.mulPoseMatrix(pose.last().pose());
            RenderSystem.applyModelViewMatrix();
            draw.run();
        } finally {
            matrices.popPose();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void captureCameraMatrices(RenderLevelStageEvent event) {
        worldMatrices(event, CAPTURED_MODEL_VIEW, CAPTURED_PROJECTION);
        matricesCaptured = true;
    }

    static void worldMatrices(RenderLevelStageEvent event, Matrix4f view, Matrix4f projection) {
        Camera camera = event.getCamera();
        view.set(event.getPoseStack().last().pose());
        var look = camera.getLookVector();
        float alignment = -(view.m02() * look.x()
                + view.m12() * look.y()
                + view.m22() * look.z());
        // Preserve the complete world transform (including hurt shake and roll).
        // Only reconstruct a missing camera rotation for an identity event pose.
        if (!view.isFinite() || ((view.properties() & Matrix4f.PROPERTY_IDENTITY) != 0 && alignment < 0.995F)) {
            view.rotationX(camera.getXRot() * Mth.DEG_TO_RAD)
                    .rotateY((camera.getYRot() + 180.0F) * Mth.DEG_TO_RAD);
        }
        projection.set(event.getProjectionMatrix());
        if (!projection.isFinite() || projection.m23() == 0.0F) {
            projection.set(RenderSystem.getProjectionMatrix());
        }
    }
}

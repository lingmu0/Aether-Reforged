package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.xuwu.aetherreforged.AetherReforged;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Brief monochrome accent with a warm return to the visible gold wave. */
public final class ExcaliburImpactFrame {
    private static final String VERT_SRC = """
            #version 330 core
            out vec2 vUv;
            void main() {
                vec2 pos = vec2((gl_VertexID == 1) ? 3.0 : -1.0, (gl_VertexID == 2) ? 3.0 : -1.0);
                vUv = pos * 0.5 + 0.5;
                gl_Position = vec4(pos, 0.0, 1.0);
            }
            """;

    private static final String FRAG_SRC = """
            #version 330 core
            uniform sampler2D uScene;
            uniform float uBwMix;
            uniform float uInvertMix;
            uniform float uContrast;
            uniform float uGoldFlash;
            in vec2 vUv;
            out vec4 fragColor;
            void main() {
                vec4 src = texture(uScene, vUv);
                float lum = dot(src.rgb, vec3(0.299, 0.587, 0.114));
                float hiContrast = smoothstep(0.5 - 0.5 / uContrast, 0.5 + 0.5 / uContrast, lum);

                // Radial anime focus-line accent along outer screen edges during peak impact frame
                vec2 centered = vUv - vec2(0.5);
                float dist = length(centered);
                float angle = atan(centered.y, centered.x);
                float rays = sin(angle * 48.0) * 0.5 + 0.5;
                float edgeMask = smoothstep(0.32, 0.78, dist) * rays;

                float bw = mix(lum, hiContrast, 0.78);
                bw = clamp(bw + edgeMask * 0.22 * uBwMix, 0.0, 1.0);
                float invBw = 1.0 - bw;
                vec3 mono = vec3(mix(bw, invBw, uInvertMix));

                // Blend back smoothly to original scene color + subtle fiery golden flash
                vec3 outRgb = mix(src.rgb, mono, uBwMix);
                vec3 flashTint = mix(vec3(1.0, 0.78, 0.24), vec3(1.0, 0.68, 0.08), smoothstep(0.25, 0.75, dist));
                outRgb = mix(outRgb, flashTint, uGoldFlash * 0.32);
                fragColor = vec4(clamp(outRgb, 0.0, 1.0), 1.0);
            }
            """;

    private static int activeTicks = 0;
    private static int maxTicks = 16;

    private static boolean glInitAttempted = false;
    private static boolean glReady = false;
    private static int programId = 0;
    private static int vaoId = 0;
    private static int copyTexId = 0;
    private static int copyW = 0;
    private static int copyH = 0;
    private static int uSceneLoc = -1;
    private static int uBwMixLoc = -1;
    private static int uInvertMixLoc = -1;
    private static int uContrastLoc = -1;
    private static int uGoldFlashLoc = -1;

    private ExcaliburImpactFrame() {}

    public static void trigger(int durationTicks) {
        maxTicks = Math.max(10, durationTicks);
        activeTicks = maxTicks;
    }

    public static void clientTick() {
        if (activeTicks > 0 && !Minecraft.getInstance().isPaused()) {
            if (--activeTicks == 0) freeCopy();
        }
    }

    public static void clearAll() {
        activeTicks = 0;
        freeCopy();
    }

    private static void freeCopy() {
        if (copyTexId != 0) {
            GL11.glDeleteTextures(copyTexId);
            copyTexId = 0;
        }
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || activeTicks <= 0
                || LunarShaderCompat.isRenderingShadowPass()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        RenderTarget target = mc.getMainRenderTarget();
        if (target == null || target.width <= 0 || target.height <= 0) {
            return;
        }
        ensureGl();
        if (!glReady) {
            return;
        }

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float elapsed = (maxTicks - activeTicks) + partialTick;

        // Hold a negative, then a positive high-contrast silhouette before returning through gold.
        float recovery = Mth.clamp((elapsed - 8.0F) / (maxTicks - 8.0F), 0, 1);
        float bwMix = 1 - Mth.clamp((elapsed - 7.5F) / 3.5F, 0, 1);
        float invertMix = 1 - Mth.clamp((elapsed - 3.3F) / 1.15F, 0, 1);
        float contrast = 1 + 4.0F * bwMix;
        float goldFlash = Mth.sin(recovery * Mth.PI) * 0.60F;
        if (bwMix <= 0.005F && goldFlash <= 0.005F) {
            return;
        }

        int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        int prevTex2D = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int prevReadFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean prevMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean prevDepth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean prevCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        try {
            int w = target.width;
            int h = target.height;
            if (copyTexId == 0 || copyW != w || copyH != h) {
                if (copyTexId == 0) {
                    copyTexId = GL11.glGenTextures();
                }
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, copyTexId);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                copyW = w;
                copyH = h;
            }

            // Copy live rendered 3D scene from main framebuffer into scratch texture
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, target.frameBufferId);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, copyTexId);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);

            // Render fullscreen B&W Impact Frame pass back into main framebuffer
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target.frameBufferId);
            GL11.glViewport(0, 0, w, h);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDepthMask(false);

            GL20.glUseProgram(programId);
            GL20.glUniform1i(uSceneLoc, 0);
            GL20.glUniform1f(uBwMixLoc, bwMix);
            GL20.glUniform1f(uInvertMixLoc, invertMix);
            GL20.glUniform1f(uContrastLoc, contrast);
            GL20.glUniform1f(uGoldFlashLoc, goldFlash);

            GL30.glBindVertexArray(vaoId);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        } catch (Throwable ex) {
            glReady = false;
            AetherReforged.LOGGER.warn("Disabling Excalibur B&W impact frame shader after GL error", ex);
        } finally {
            GL11.glDepthMask(prevMask);
            if (prevDepth) GL11.glEnable(GL11.GL_DEPTH_TEST); else GL11.glDisable(GL11.GL_DEPTH_TEST);
            if (prevBlend) GL11.glEnable(GL11.GL_BLEND); else GL11.glDisable(GL11.GL_BLEND);
            if (prevCull) GL11.glEnable(GL11.GL_CULL_FACE); else GL11.glDisable(GL11.GL_CULL_FACE);
            GL30.glBindVertexArray(prevVao);
            GL20.glUseProgram(prevProgram);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex2D);
            GL13.glActiveTexture(prevActiveTex);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
        }
    }

    private static void ensureGl() {
        if (glInitAttempted) {
            return;
        }
        glInitAttempted = true;
        int vs = 0;
        int fs = 0;
        try {
            vs = compileShader(GL20.GL_VERTEX_SHADER, VERT_SRC);
            fs = compileShader(GL20.GL_FRAGMENT_SHADER, FRAG_SRC);
            if (vs == 0 || fs == 0) {
                return;
            }
            int prog = GL20.glCreateProgram();
            GL20.glAttachShader(prog, vs);
            GL20.glAttachShader(prog, fs);
            GL20.glLinkProgram(prog);
            if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                AetherReforged.LOGGER.warn("Excalibur impact shader link error: {}", GL20.glGetProgramInfoLog(prog));
                GL20.glDeleteProgram(prog);
                return;
            }
            programId = prog;
            vaoId = GL30.glGenVertexArrays();
            uSceneLoc = GL20.glGetUniformLocation(prog, "uScene");
            uBwMixLoc = GL20.glGetUniformLocation(prog, "uBwMix");
            uInvertMixLoc = GL20.glGetUniformLocation(prog, "uInvertMix");
            uContrastLoc = GL20.glGetUniformLocation(prog, "uContrast");
            uGoldFlashLoc = GL20.glGetUniformLocation(prog, "uGoldFlash");
            glReady = true;
        } catch (Throwable ex) {
            AetherReforged.LOGGER.warn("Failed to initialize Excalibur impact frame GLSL shader", ex);
        } finally {
            if (vs != 0) GL20.glDeleteShader(vs);
            if (fs != 0) GL20.glDeleteShader(fs);
        }
    }

    private static int compileShader(int type, String src) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, src);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            AetherReforged.LOGGER.warn("Excalibur impact shader compile error: {}", GL20.glGetShaderInfoLog(s));
            GL20.glDeleteShader(s);
            return 0;
        }
        return s;
    }
}

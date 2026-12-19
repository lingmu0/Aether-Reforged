package net.xuwu.aetherreforged.client.vfx;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

import static net.xuwu.aetherreforged.worldgen.lunar.LunarExpanseManager.*;
import static org.lwjgl.opengl.GL33C.*;

/** Scratch color attachment keeps both scene textures read-only during the fracture pass. */
final class LunarGlass implements AutoCloseable {
    private static final int SHARD_COUNT = 16 * 10 * 2;
    private final int program;
    private final int vao;
    private final int fbo;
    private final int sheet;
    private int shardFbo, shardDepth;
    private int width, height;

    LunarGlass(String vertex, String fragment) {
        int vs = compile(GL_VERTEX_SHADER, vertex);
        int fs = 0;
        program = glCreateProgram();
        try {
            fs = compile(GL_FRAGMENT_SHADER, fragment);
            glAttachShader(program, vs);
            glAttachShader(program, fs);
            glLinkProgram(program);
            if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE)
                throw new IllegalStateException(glGetProgramInfoLog(program));
        } catch (RuntimeException e) {
            glDeleteProgram(program);
            throw e;
        } finally {
            glDeleteShader(vs);
            if (fs != 0) glDeleteShader(fs);
        }
        vao = glGenVertexArrays();
        fbo = glGenFramebuffers();
        sheet = glGenTextures();
    }

    private static int compile(int type, String source) {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) {
            String log = glGetShaderInfoLog(shader);
            glDeleteShader(shader);
            throw new IllegalStateException(log);
        }
        return shader;
    }

    private int uniform(String name) {
        return glGetUniformLocation(program, name);
    }

    boolean hasScene() { return width > 0; }

    // Share just the main colour attachment. A private depth buffer lets the caps
    // occlude their own cut edges without clearing terrain or first-person depth.
    private void bindShards(int scene) {
        if (shardFbo == 0) {
            shardFbo = glGenFramebuffers();
            shardDepth = glGenRenderbuffers();
            int old = glGetInteger(GL_RENDERBUFFER_BINDING);
            try {
                glBindRenderbuffer(GL_RENDERBUFFER, shardDepth);
                glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, width, height);
            } finally {
                glBindRenderbuffer(GL_RENDERBUFFER, old);
            }
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, shardFbo);
            glFramebufferRenderbuffer(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, shardDepth);
        } else {
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, shardFbo);
        }
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, scene, 0);
        if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
            throw new IllegalStateException("Incomplete lunar shard framebuffer");
    }

    private void releaseShards() {
        if (shardFbo == 0) return;
        glDeleteFramebuffers(shardFbo);
        glDeleteRenderbuffers(shardDepth);
        shardFbo = shardDepth = 0;
    }

    private void resize(int w, int h) {
        releaseShards();
        glBindTexture(GL_TEXTURE_2D, sheet);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, sheet, 0);
        if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
            throw new IllegalStateException("Incomplete lunar mirror framebuffer");
        width = w;
        height = h;
    }

    void draw(int target, int scene, int depth, int w, int h, Matrix4f inverseClip, Vec3 impact, Vec3 portal,
              float age, boolean capture) {
        int oldProgram = glGetInteger(GL_CURRENT_PROGRAM), oldVao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int unit = glGetInteger(GL_ACTIVE_TEXTURE);
        boolean zTest = glIsEnabled(GL_DEPTH_TEST), blend = glIsEnabled(GL_BLEND), cull = glIsEnabled(GL_CULL_FACE);
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        glActiveTexture(GL_TEXTURE1);
        int tex1 = glGetInteger(GL_TEXTURE_BINDING_2D);
        glActiveTexture(GL_TEXTURE0);
        int tex0 = glGetInteger(GL_TEXTURE_BINDING_2D);
        try (var stack = MemoryStack.stackPush()) {
            var viewport = stack.mallocInt(4);
            glGetIntegerv(GL_VIEWPORT, viewport);
            try {
                glDisable(GL_DEPTH_TEST);
                glDisable(GL_BLEND);
                glDisable(GL_CULL_FACE);
                glDisable(GL_SCISSOR_TEST);
                glViewport(0, 0, w, h);
                glUseProgram(program);
                glBindVertexArray(vao);
                boolean broken = age >= SHATTER_TICK && age < VOID_TICK;
                if (width != w || height != h) {
                    resize(w, h);
                    capture = true;
                }
                glUniform1i(uniform("Scene"), 0);
                glUniform1i(uniform("Depth"), 1);
                glUniformMatrix4fv(uniform("InverseClip"), false, inverseClip.get(stack.mallocFloat(16)));
                glUniform3f(uniform("Impact"), (float)impact.x, (float)impact.y, (float)impact.z);
                glUniform3f(uniform("Portal"), (float)portal.x, (float)portal.y, (float)portal.z);
                glUniform2f(uniform("Size"), w, h);
                glUniform1f(uniform("Spread"), (age - IMPACT_TICK) / (SHATTER_TICK - IMPACT_TICK));
                glUniform1f(uniform("Fall"), (age - SHATTER_TICK) / (VOID_TICK - SHATTER_TICK));
                glUniform1f(uniform("Reveal"), (age - VOID_TICK) / 16.0F);
                if (!broken || capture) {
                    glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fbo);
                    glBindTexture(GL_TEXTURE_2D, scene);
                    glActiveTexture(GL_TEXTURE1);
                    glBindTexture(GL_TEXTURE_2D, depth);
                    glActiveTexture(GL_TEXTURE0);
                    glUniform1i(uniform("Pass"), age >= VOID_TICK ? 2 : 0);
                    glDrawArrays(GL_TRIANGLES, 0, age >= VOID_TICK ? 3 : SHARD_COUNT * 3);
                }
                if (broken) {
                    bindShards(scene);
                    glClearBufferfv(GL_COLOR, 0, stack.floats(0, 0, 0, 1));
                    glBindTexture(GL_TEXTURE_2D, sheet);
                    glActiveTexture(GL_TEXTURE1);
                    glBindTexture(GL_TEXTURE_2D, 0);
                    glActiveTexture(GL_TEXTURE0);
                    glUniform1i(uniform("Pass"), 1);
                    boolean mask = glGetBoolean(GL_DEPTH_WRITEMASK);
                    int func = glGetInteger(GL_DEPTH_FUNC);
                    try {
                        glEnable(GL_DEPTH_TEST);
                        glDepthMask(true);
                        glDepthFunc(GL_LESS);
                        glClearBufferfv(GL_DEPTH, 0, stack.floats(1F));
                        glDrawArrays(GL_TRIANGLES, 0, SHARD_COUNT * 24);
                    } finally {
                        glDepthFunc(func);
                        glDepthMask(mask);
                        glDisable(GL_DEPTH_TEST);
                    }
                } else {
                    glBindFramebuffer(GL_DRAW_FRAMEBUFFER, target);
                    releaseShards();
                    glBindFramebuffer(GL_READ_FRAMEBUFFER, fbo);
                    glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_NEAREST);
                }
            } finally {
                glViewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
            }
        } finally {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            glUseProgram(oldProgram);
            glBindVertexArray(oldVao);
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, tex1);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, tex0);
            glActiveTexture(unit);
            if (zTest) glEnable(GL_DEPTH_TEST);
            if (blend) glEnable(GL_BLEND);
            if (cull) glEnable(GL_CULL_FACE);
            if (scissor) glEnable(GL_SCISSOR_TEST);
        }
    }

    @Override
    public void close() {
        releaseShards();
        glDeleteTextures(sheet);
        glDeleteFramebuffers(fbo);
        glDeleteVertexArrays(vao);
        glDeleteProgram(program);
    }
}

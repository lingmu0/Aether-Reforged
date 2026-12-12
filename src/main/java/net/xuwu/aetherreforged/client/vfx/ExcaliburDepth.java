package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/** Keep opaque terrain depth, but composite the charging blade after atmospheric clouds. */
final class ExcaliburDepth {
    private int frameBuffer;
    private int depth;
    private int width, height, color;
    private boolean captured;

    void capture(RenderTarget main) {
        captured = false;
        if (!main.useDepth || main.width <= 0 || main.height <= 0) return;
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            if (depth == 0 || width != main.width || height != main.height || color != main.getColorTextureId()) {
                release();
                width = main.width;
                height = main.height;
                color = main.getColorTextureId();
                depth = GL11.glGenTextures();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, depth);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24, width, height,
                        0, GL11.GL_DEPTH_COMPONENT, GL11.GL_UNSIGNED_INT, 0L);
                frameBuffer = GL30.glGenFramebuffers();
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, frameBuffer);
                GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depth, 0);
                GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, color, 0);
                if (GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                    release();
                    return;
                }
            }
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, depth);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
            captured = true;
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        }
    }

    void composite(RenderTarget main, Runnable drawBlade) {
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            boolean ready = captured && color == main.getColorTextureId() && width == main.width && height == main.height;
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, ready ? frameBuffer : main.frameBufferId);
            drawBlade.run();
        } finally {
            captured = false;
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        }
    }

    void release() {
        if (frameBuffer != 0) GL30.glDeleteFramebuffers(frameBuffer);
        if (depth != 0) GL11.glDeleteTextures(depth);
        frameBuffer = depth = 0;
        captured = false;
    }
}

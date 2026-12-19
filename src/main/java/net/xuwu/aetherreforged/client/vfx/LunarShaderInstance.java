package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.lwjgl.opengl.GL14;

import java.io.IOException;

/** In 1.20.1 ShaderInstance.apply() can overwrite a blend mode set before drawing. */
final class LunarShaderInstance extends ShaderInstance {
    private boolean additive;

    LunarShaderInstance(ResourceProvider resources, ResourceLocation name, VertexFormat format) throws IOException {
        super(resources, name, format);
    }

    void setAdditive(boolean additive) {
        this.additive = additive;
    }

    @Override
    public void apply() {
        super.apply();
        // Apply the selected pass after the vanilla JSON blend state, just before the draw.
        RenderSystem.enableBlend();
        RenderSystem.blendEquation(GL14.GL_FUNC_ADD);
        if (additive) {
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        } else {
            RenderSystem.defaultBlendFunc();
        }
    }
}

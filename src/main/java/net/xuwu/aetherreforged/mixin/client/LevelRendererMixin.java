package net.xuwu.aetherreforged.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.pipeline.RenderTarget;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.xuwu.aetherreforged.client.vfx.SeamlessSolarTransferScreen;
import net.xuwu.aetherreforged.client.vfx.SolarPortalRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Shadow
    private PostChain transparencyChain;

    @Unique
    private static final ObjectArrayList<RenderSection> aetherreforged$NO_TERRAIN = new ObjectArrayList<>(0);

    @Inject(method = "compileSections(Lnet/minecraft/client/Camera;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetherreforged$compileArrival(Camera camera, CallbackInfo ci) {
        if (SolarPortalRenderer.compileArrival(camera)) ci.cancel();
    }

    // Hide only the draw lists. The real list is still populated for occlusion, section
    // compilation and block entities, and all NeoForge layer events still fire.
    @ModifyExpressionValue(
            method = "renderSectionLayer(Lnet/minecraft/client/renderer/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/LevelRenderer;"
                    + "visibleSections:Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"), require = 0)
    private ObjectArrayList<RenderSection> aetherreforged$terrainForFrame(ObjectArrayList<RenderSection> sections) {
        return SolarPortalRenderer.usePreviewTerrain() ? aetherreforged$NO_TERRAIN : sections;
    }

    @WrapWithCondition(
            method = "allChanged()V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;graphicsChanged()V"),
            require = 0
    )
    private boolean aetherreforged$refreshTransparency(LevelRenderer renderer) {
        Minecraft mc = Minecraft.getInstance();
        // The existing Fabulous targets still refer to the same main target and window.
        // Retain them only during setLevel, before the destination player is installed.
        if ((mc.screen != null && !(mc.screen instanceof SeamlessSolarTransferScreen))
                || mc.player == null || mc.player.level() == mc.level
                || !SolarPortalRenderer.isDestinationHandoffActive(mc)) return true;
        RenderTarget translucent = renderer.getTranslucentTarget();
        RenderTarget main = mc.getMainRenderTarget();
        return this.transparencyChain == null || !Minecraft.useShaderTransparency() || translucent == null
                || translucent.isStencilEnabled() != main.isStencilEnabled()
                || translucent.width != main.width || translucent.height != main.height;
    }
}

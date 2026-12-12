package net.xuwu.aetherreforged.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.xuwu.aetherreforged.client.vfx.SolarPortalRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@Mixin(RenderSection.class)
abstract class RenderSectionMixin {
    @Shadow @Final private Map<RenderType, VertexBuffer> buffers;
    @Unique private boolean aetherreforged$deferred;

    // ViewArea eagerly generates three GL names per layer for every section in the grid.
    // During the pit swap start with an empty, per-section map, even for the distant void.
    @ModifyExpressionValue(method = "<init>(Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;IIII)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderType;chunkBufferLayers()Ljava/util/List;"),
            require = 0)
    private List<RenderType> aetherreforged$deferArrivalBuffers(List<RenderType> layers) {
        this.aetherreforged$deferred = SolarPortalRenderer.isDestinationHandoffActive(Minecraft.getInstance());
        return this.aetherreforged$deferred ? List.of() : layers;
    }

    // Both vanilla compilation paths create the task on the render thread. Populate all
    // layers before submitting the task, so the worker's getBuffer call remains read-only.
    @Inject(method = "createCompileTask(Lnet/minecraft/client/renderer/chunk/RenderRegionCache;)"
            + "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection$CompileTask;", at = @At("HEAD"))
    private void aetherreforged$beforeCompile(RenderRegionCache cache, CallbackInfoReturnable<?> ci) {
        if (this.aetherreforged$deferred) aetherreforged$allocateLayers();
    }

    @Inject(method = "getBuffer(Lnet/minecraft/client/renderer/RenderType;)Lcom/mojang/blaze3d/vertex/VertexBuffer;",
            at = @At("HEAD"))
    private void aetherreforged$beforeExternalLookup(RenderType layer, CallbackInfoReturnable<VertexBuffer> ci) {
        if (this.aetherreforged$deferred && RenderSystem.isOnRenderThread()) aetherreforged$allocateLayers();
    }

    @Unique
    private void aetherreforged$allocateLayers() {
        RenderSystem.assertOnRenderThread();
        for (RenderType type : RenderType.chunkBufferLayers()) {
            this.buffers.put(type, new VertexBuffer(VertexBuffer.Usage.STATIC));
        }
        this.aetherreforged$deferred = false;
    }

    // Vanilla reset() has already cancelled both tasks. Never recycle a buffer into the
    // destination: an already queued source upload can still hold a reference to it.
    @WrapWithCondition(method = "releaseBuffers()V", require = 0,
            at = @At(value = "INVOKE", target = "Ljava/util/Collection;forEach(Ljava/util/function/Consumer;)V", remap = false))
    private boolean aetherreforged$deferSourceDisposal(Collection<VertexBuffer> values, Consumer<VertexBuffer> action) {
        this.aetherreforged$deferred = false;
        return !SolarPortalRenderer.deferSourceBuffers(values);
    }
}

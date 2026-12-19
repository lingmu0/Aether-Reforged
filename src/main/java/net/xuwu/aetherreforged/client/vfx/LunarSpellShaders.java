package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.xuwu.aetherreforged.AetherReforged;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Registers and binds the custom multi-mode GLSL spell shader ({@code shaders/core/lunar_spell_energy.*})
 * powering Illusioner vector rings, silk motion ribbons, star-flares, dual-layer cosmic shader moon cubes,
 * crackling starfield rifts, and cartoon cel-shaded Minecraft voxels with inverted-hull thick outlines!
 */
public final class LunarSpellShaders {
    /** Mode 0: Silky feathered plasma ribbon trails, razor laser beams &amp; crackling electric arcs. */
    public static final float MODE_SILK_RIBBON = 0.0F;
    /** Mode 1: Screen-space AA razor-thin glowing concentric vector rings with unobstructed interior. */
    public static final float MODE_VECTOR_RING = 1.0F;
    /** Mode 2: Crisp 4-pointed diamond astronomical star-flare (✦) + intersecting lens spikes. */
    public static final float MODE_STAR_FLARE = 2.0F;
    /** Mode 3: Dual-layer shader Moon Cube — solid cosmic nebula inner core cube. */
    public static final float MODE_MOON_CUBE_INNER = 3.0F;
    /** Mode 4: Dual-layer shader Moon Cube — translucent plasma-glass outer wireframe shell cube. */
    public static final float MODE_MOON_CUBE_OUTER = 4.0F;
    /** Mode 5: Crackling jagged starfield cosmic void spatial rift aperture. */
    public static final float MODE_PLASMA_RIFT = 5.0F;
    /** Mode 6: Sleek obsidian-astral crystal prisms &amp; diamond lances with razor neon edges. */
    public static final float MODE_CRYSTAL_PRISM = 6.0F;
    /** Mode 7: Celestial Reflective Astral Mirror surface (parallax starfield + silver glass sweep + focal ripples). */
    public static final float MODE_ASTRAL_MIRROR = 7.0F;
    /** Flat per-face lighting for the Acropolis guards, including post-composite replay. */
    public static final float MODE_GUARD_VOXEL = 8.0F;

    // Backwards-compatible aliases
    public static final float MODE_ENERGY_BEAM = MODE_SILK_RIBBON;
    public static final float MODE_RUNE_DISC = MODE_VECTOR_RING;
    public static final float MODE_CELESTIAL_ORB = MODE_MOON_CUBE_INNER;
    public static final float MODE_VOXEL_CRYSTAL = MODE_CRYSTAL_PRISM;
    public static final float MODE_SHADER_VOXEL_INNER = MODE_CRYSTAL_PRISM;

    @Nullable
    private static ShaderInstance spellEnergyShader;

    private static final int MAX_DEFERRED_DRAWS = 512;
    private static final List<ByteBufferBuilder> BUFFER_POOL = new ArrayList<>();
    private static int poolCursor = 0;
    private static final List<DeferredDraw> DEFERRED_MIRROR = new ArrayList<>();
    private static final List<DeferredDraw> DEFERRED_MAIN = new ArrayList<>();

    private record DeferredDraw(MeshData mesh, float mode, float timeSec, float intensity,
                                boolean additive, boolean cullFace, boolean depthWrite) {}

    private LunarSpellShaders() {}

    public static void registerShaders(RegisterShadersEvent event) {
        spellEnergyShader = null;
        try {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "lunar_spell_energy");
            var file = ModList.get().getModFileById(AetherReforged.MOD_ID).getFile();
            var resources = new SolarPreviewResources(event.getResourceProvider(), file.findResource(""));
            event.registerShader(new ShaderInstance(resources, id, DefaultVertexFormat.POSITION_TEX_COLOR),
                    shader -> spellEnergyShader = shader);
        } catch (IOException ex) {
            AetherReforged.LOGGER.warn("Lunar Spell Energy shader registration failed; falling back to standard shader", ex);
        }
    }

    @Nullable
    public static ShaderInstance getSpellEnergyShader() {
        return spellEnergyShader;
    }

    public static boolean bind(float mode, float timeSec, float intensity) {
        ShaderInstance shader = spellEnergyShader;
        if (shader == null) {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            return false;
        }
        set1f(shader, "SpellTime", timeSec);
        set1f(shader, "StyleMode", mode);
        set1f(shader, "Intensity", intensity);
        RenderSystem.setShader(() -> shader);
        return true;
    }

    /**
     * Immediately renders a shader-powered mesh batch inside an EntityRenderer (culling disabled).
     */
    public static void drawImmediate(float mode, float timeSec, float intensity, boolean additive,
                                     Consumer<BufferBuilder> emitter) {
        drawImmediateEx(mode, timeSec, intensity, additive, false, !additive, emitter);
    }

    /**
     * Immediately renders a shader-powered mesh batch with explicit back-face culling and depth-mask control
     * (essential for cartoon inverted-hull thick outlines and solid dual-layer shader cubes!).
     * <p>
     * When an Iris / Oculus shaderpack is active, vertices are built immediately (capturing live PoseStack matrices)
     * and queued for post-composite replay at {@code AFTER_LEVEL} so Iris's MRT G-buffer is never corrupted.
     */
    public static void drawImmediateEx(float mode, float timeSec, float intensity,
                                       boolean additive, boolean cullFace, boolean depthWrite,
                                       Consumer<BufferBuilder> emitter) {
        if (LunarShaderCompat.isRenderingShadowPass()) {
            return;
        }
        if (LunarShaderCompat.shouldDeferToAfterLevel()) {
            queueDeferred(mode, timeSec, intensity, additive, cullFace, depthWrite,
                    LunarMirrorWaterRenderer.isRenderingMirror(), emitter);
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(depthWrite);
        if (cullFace) {
            RenderSystem.enableCull();
        } else {
            RenderSystem.disableCull();
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        if (additive) {
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        } else {
            RenderSystem.defaultBlendFunc();
        }
        try {
            bind(mode, timeSec, intensity);
            Tesselator tess = Tesselator.getInstance();
            BufferBuilder buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            emitter.accept(buf);
            MeshData mesh = buf.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void queueDeferred(float mode, float timeSec, float intensity,
                                      boolean additive, boolean cullFace, boolean depthWrite,
                                      boolean mirrored, Consumer<BufferBuilder> emitter) {
        if (poolCursor >= MAX_DEFERRED_DRAWS) {
            return;
        }
        ByteBufferBuilder bb = borrowBuffer();
        BufferBuilder buf = new BufferBuilder(bb, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        emitter.accept(buf);
        MeshData mesh = buf.build();
        if (mesh == null) {
            bb.clear();
            return;
        }
        DeferredDraw draw = new DeferredDraw(mesh, mode, timeSec, intensity, additive, cullFace, depthWrite);
        if (mirrored) {
            DEFERRED_MIRROR.add(draw);
        } else {
            DEFERRED_MAIN.add(draw);
        }
    }

    private static ByteBufferBuilder borrowBuffer() {
        if (poolCursor < BUFFER_POOL.size()) {
            ByteBufferBuilder reused = BUFFER_POOL.get(poolCursor++);
            reused.clear();
            return reused;
        }
        ByteBufferBuilder created = new ByteBufferBuilder(4096);
        BUFFER_POOL.add(created);
        poolCursor++;
        return created;
    }

    /** Replays queued deferred draws (either mirrored below-water draws or main above-water draws) at AFTER_LEVEL. */
    public static void flushDeferred(boolean mirrored) {
        List<DeferredDraw> queue = mirrored ? DEFERRED_MIRROR : DEFERRED_MAIN;
        if (queue.isEmpty()) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        try {
            for (DeferredDraw draw : queue) {
                RenderSystem.depthMask(draw.depthWrite);
                if (draw.cullFace) {
                    RenderSystem.enableCull();
                } else {
                    RenderSystem.disableCull();
                }
                if (draw.additive) {
                    RenderSystem.blendFuncSeparate(
                            GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                            GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
                } else {
                    RenderSystem.defaultBlendFunc();
                }
                bind(draw.mode, draw.timeSec, draw.intensity);
                BufferUploader.drawWithShader(draw.mesh);
            }
        } finally {
            for (DeferredDraw draw : queue) {
                try {
                    draw.mesh.close();
                } catch (Throwable ignored) {}
            }
            queue.clear();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    public static void discardDeferred(boolean mirrored) {
        List<DeferredDraw> queue = mirrored ? DEFERRED_MIRROR : DEFERRED_MAIN;
        for (DeferredDraw draw : queue) {
            try {
                draw.mesh.close();
            } catch (Throwable ignored) {}
        }
        queue.clear();
    }

    public static void clearDeferred() {
        discardDeferred(true);
        discardDeferred(false);
        for (int i = 0; i < poolCursor && i < BUFFER_POOL.size(); i++) {
            BUFFER_POOL.get(i).clear();
        }
        poolCursor = 0;
    }

    public static void releaseBuffers() {
        clearDeferred();
        for (ByteBufferBuilder bb : BUFFER_POOL) {
            try {
                bb.close();
            } catch (Throwable ignored) {}
        }
        BUFFER_POOL.clear();
    }

    private static void set1f(ShaderInstance s, String name, float v) {
        Uniform u = s.getUniform(name);
        if (u != null) {
            u.set(v);
        }
    }
}

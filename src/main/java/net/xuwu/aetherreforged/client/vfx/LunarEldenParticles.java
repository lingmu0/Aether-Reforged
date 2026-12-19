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
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.AetherReforged;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure Elden Ring 3D Pixel-Art Particle Engine powered directly by the MIT-licensed
 * {@code Iron-Elden-Ring-Particle-library} (Copyright (c) 2026 shuimo0413).
 * <p>
 * Supports up to 2,400 concurrent animated 3D particles across 3 projection modes:
 * <ul>
 *   <li>{@link Mode#BILLBOARD}: Camera-facing sparks, flares, motes, dust, mist, stardust &amp; swirls</li>
 *   <li>{@link Mode#FLAT_GROUND}: Horizontal Mirror-Sea ripples, waves &amp; magic rings</li>
 *   <li>{@link Mode#ORIENTED_STREAK}: Velocity-aligned 3D crossed-quad shards, needles &amp; comet jets</li>
 * </ul>
 */
public final class LunarEldenParticles {
    // --- Magic Circle Sigils (64x64) ---
    public static final ResourceLocation SIGIL_LUNAR         = elden("sigil_lunar.png");
    public static final ResourceLocation SIGIL_CONSTELLATION = elden("sigil_constellation.png");
    public static final ResourceLocation SIGIL_OCTAGRAM      = elden("sigil_octagram.png");
    public static final ResourceLocation SIGIL_VOID          = elden("sigil_void.png");
    public static final ResourceLocation SIGIL_SPIRAL        = elden("sigil_spiral.png");
    public static final ResourceLocation SIGIL_ARCANE        = elden("sigil_arcane.png");
    public static final ResourceLocation SIGIL_GOLD          = elden("sigil_gold.png");
    public static final ResourceLocation SIGIL_RUNIC         = elden("sigil_runic.png");
    public static final ResourceLocation SIGIL_FROST         = elden("sigil_frost.png");
    public static final ResourceLocation SIGIL_STORM         = elden("sigil_storm.png");

    // --- Carian Full Moon & Crescent Sorcery (32x32) ---
    public static final ResourceLocation CARIAN_ARC          = elden("carian_arc.png");
    public static final ResourceLocation CARIAN_SLASH        = elden("carian_slash.png");
    public static final ResourceLocation CARIAN_CRESCENT     = elden("carian_crescent.png");
    public static final ResourceLocation CRESCENT_WAKE       = elden("crescent_wake.png");
    public static final ResourceLocation CARIAN_CRYSTAL      = elden("carian_crystal.png");
    public static final ResourceLocation CARIAN_SHARD        = elden("carian_shard.png");
    public static final ResourceLocation CARIAN_NEEDLE       = elden("carian_needle.png");
    public static final ResourceLocation CARIAN_COMET        = elden("carian_comet.png");
    public static final ResourceLocation CARIAN_CORE         = elden("carian_core.png");
    public static final ResourceLocation CARIAN_ECLIPSE      = elden("carian_eclipse.png");
    public static final ResourceLocation CARIAN_RING         = elden("carian_ring.png");
    public static final ResourceLocation CARIAN_HALO         = elden("carian_halo.png");
    public static final ResourceLocation CARIAN_NOVA         = elden("carian_nova.png");
    public static final ResourceLocation CARIAN_FLARE        = elden("carian_flare.png");
    public static final ResourceLocation CARIAN_GLINT        = elden("carian_glint.png");
    public static final ResourceLocation CARIAN_GLOW         = elden("carian_glow.png");
    public static final ResourceLocation CARIAN_BLOOM        = elden("carian_bloom.png");
    public static final ResourceLocation CARIAN_SPARK        = elden("carian_spark.png");
    public static final ResourceLocation CARIAN_FILAMENT     = elden("carian_filament.png");
    public static final ResourceLocation CARIAN_STREAK       = elden("carian_streak.png");
    public static final ResourceLocation CARIAN_SPIRAL       = elden("carian_spiral.png");
    public static final ResourceLocation CARIAN_VORTEX       = elden("carian_vortex.png");
    public static final ResourceLocation CARIAN_MIST         = elden("carian_mist.png");
    public static final ResourceLocation CARIAN_DUST         = elden("carian_dust.png");
    public static final ResourceLocation CARIAN_WISP         = elden("carian_wisp.png");
    public static final ResourceLocation CARIAN_WAKE         = elden("carian_wake.png");
    public static final ResourceLocation CARIAN_VEIL         = elden("carian_veil.png");
    public static final ResourceLocation CARIAN_LENS         = elden("carian_lens.png");
    public static final ResourceLocation CARIAN_RUNE         = elden("carian_rune.png");
    public static final ResourceLocation CARIAN_SIGIL        = elden("carian_sigil.png");
    public static final ResourceLocation CARIAN_CLUSTER      = elden("carian_cluster.png");
    public static final ResourceLocation CARIAN_SPRAY        = elden("carian_spray.png");
    public static final ResourceLocation[] CARIAN_MOTE       = {elden("carian_mote_0.png"), elden("carian_mote_1.png"), elden("carian_mote_2.png")};
    public static final ResourceLocation[] CARIAN_RIPPLE     = {elden("carian_ripple_0.png"), elden("carian_ripple_1.png"), elden("carian_ripple_2.png")};

    // --- Comet Azur Official Elden Ring Suite (32x32) ---
    public static final ResourceLocation COMET_HEAD          = elden("comet_azur_head.png");
    public static final ResourceLocation COMET_JET_CORE      = elden("comet_azur_jet_core.png");
    public static final ResourceLocation COMET_JET_STREAM    = elden("comet_azur_jet_stream.png");
    public static final ResourceLocation COMET_CORKSCREW     = elden("comet_azur_corkscrew.png");
    public static final ResourceLocation COMET_DARK_CORE     = elden("comet_azur_dark_core.png");
    public static final ResourceLocation COMET_FILAMENT      = elden("comet_azur_filament.png");
    public static final ResourceLocation COMET_IMPACT        = elden("comet_azur_impact.png");
    public static final ResourceLocation COMET_LENS          = elden("comet_azur_lens.png");
    public static final ResourceLocation COMET_VORTEX        = elden("comet_azur_vortex.png");
    public static final ResourceLocation COMET_VORTEX_FIELD  = elden("comet_azur_vortex_field.png");
    public static final ResourceLocation COMET_GLOW          = elden("comet_azur_glow.png");
    public static final ResourceLocation COMET_MIST          = elden("comet_azur_mist.png");
    public static final ResourceLocation COMET_DUST          = elden("comet_azur_dust.png");
    public static final ResourceLocation[] COMET_MOTE        = {elden("comet_azur_mote_0.png"), elden("comet_azur_mote_1.png"), elden("comet_azur_mote_2.png")};
    public static final ResourceLocation[] COMET_SHRINK      = {elden("comet_azur_shrink_0.png"), elden("comet_azur_shrink_1.png"), elden("comet_azur_shrink_2.png")};

    // --- Star River & Glintstone (32x32) ---
    public static final ResourceLocation[] STAR_RIVER_RIPPLE = {elden("star_river_ripple_0.png"), elden("star_river_ripple_1.png"), elden("star_river_ripple_2.png")};
    public static final ResourceLocation STAR_RIVER_SPRAY    = elden("star_river_spray.png");
    public static final ResourceLocation STAR_RIVER_MIST     = elden("star_river_mist.png");
    public static final ResourceLocation GLINTSTONE_SHARD    = elden("glintstone_shard.png");
    public static final ResourceLocation GLINTSTONE_FLARE    = elden("glintstone_flare.png");
    public static final ResourceLocation GLINTSTONE_GLOW     = elden("glintstone_glow.png");
    public static final ResourceLocation GLINTSTONE_MIST     = elden("glintstone_mist.png");
    public static final ResourceLocation GLINTSTONE_SPARK    = elden("glintstone_spark.png");
    public static final ResourceLocation[] GLINTSTONE_MOTE   = {elden("glintstone_mote_0.png"), elden("glintstone_mote_1.png"), elden("glintstone_mote_2.png")};
    public static final ResourceLocation STAR_CLUSTER        = elden("star_cluster.png");
    public static final ResourceLocation STAR_STREAK         = elden("star_streak.png");
    public static final ResourceLocation NOVA_STAR           = elden("nova_star.png");

    // --- Phase 2 Eclipse / Gravity / Nebula / Spatial Rift / Holy (32x32) ---
    public static final ResourceLocation ECLIPSE_RING        = elden("eclipse_ring.png");
    public static final ResourceLocation GRAVITY_ECLIPSE     = elden("gravity_eclipse.png");
    public static final ResourceLocation GRAVITY_RING        = elden("gravity_ring.png");
    public static final ResourceLocation GRAVITY_CORE        = elden("gravity_core.png");
    public static final ResourceLocation GRAVITY_GLOW        = elden("gravity_glow.png");
    public static final ResourceLocation GRAVITY_MIST        = elden("gravity_mist.png");
    public static final ResourceLocation GRAVITY_FILAMENT    = elden("gravity_filament.png");
    public static final ResourceLocation GRAVITY_VORTEX      = elden("gravity_vortex.png");
    public static final ResourceLocation GRAVITY_SPARK       = elden("gravity_spark.png");
    public static final ResourceLocation GRAVITY_STREAK      = elden("gravity_streak.png");
    public static final ResourceLocation[] GRAVITY_MOTE      = {elden("gravity_mote_0.png"), elden("gravity_mote_1.png"), elden("gravity_mote_2.png")};
    public static final ResourceLocation NEBULA_BLOOM        = elden("nebula_bloom.png");
    public static final ResourceLocation NEBULA_CLOUD_CORE   = elden("nebula_cloud_core.png");
    public static final ResourceLocation NEBULA_CLOUD_RIFT   = elden("nebula_cloud_rift.png");
    public static final ResourceLocation NEBULA_CLOUD_HAZE   = elden("nebula_cloud_haze.png");
    public static final ResourceLocation NEBULA_CLOUD_PUFF   = elden("nebula_cloud_puff.png");
    public static final ResourceLocation NEBULA_CLOUD_CIRRUS = elden("nebula_cloud_cirrus.png");
    public static final ResourceLocation NEBULA_STARDUST     = elden("nebula_cloud_stardust.png");
    public static final ResourceLocation NEBULA_SPIRAL       = elden("nebula_spiral.png");
    public static final ResourceLocation NEBULA_VEIL         = elden("nebula_veil.png");
    public static final ResourceLocation NEBULA_VEIL_WISP    = elden("nebula_veil_wisp.png");
    public static final ResourceLocation VOID_CORE           = elden("void_core.png");
    public static final ResourceLocation[] VOID_MOTE         = {elden("void_mote_0.png"), elden("void_mote_1.png"), elden("void_mote_2.png")};
    public static final ResourceLocation VIOLET_SHARD        = elden("violet_shard.png");
    public static final ResourceLocation ABYSS_FLARE         = elden("abyss_flare.png");
    public static final ResourceLocation DARK_FILAMENT       = elden("dark_filament.png");
    public static final ResourceLocation SLASH_ARC           = elden("slash_arc.png");
    public static final ResourceLocation HOLY_CRYSTAL        = elden("holy_crystal.png");
    public static final ResourceLocation HOLY_FLARE          = elden("holy_flare.png");
    public static final ResourceLocation HOLY_GLOW           = elden("holy_glow.png");
    public static final ResourceLocation HOLY_HALO           = elden("holy_halo.png");
    public static final ResourceLocation HOLY_ORB            = elden("holy_orb.png");
    public static final ResourceLocation HOLY_SHARD          = elden("holy_shard.png");
    public static final ResourceLocation HOLY_SPARK          = elden("holy_spark.png");
    public static final ResourceLocation HOLY_STAR           = elden("holy_star.png");
    public static final ResourceLocation HOLY_STARDUST       = elden("holy_stardust.png");
    public static final ResourceLocation LIGHTNING_BOLT      = elden("lightning_bolt.png");
    public static final ResourceLocation LIGHTNING_SPARK     = elden("lightning_spark.png");
    public static final ResourceLocation WATER_SPLASH        = elden("water_splash.png");
    public static final ResourceLocation BASE_GLOW           = elden("base_glow.png");
    public static final ResourceLocation BASE_RING           = elden("base_ring.png");
    public static final ResourceLocation BASE_SPARK          = elden("base_spark.png");
    public static final ResourceLocation BASE_STAR           = elden("base_star.png");

    // --- Lunar Hoarfrost Spires (暗月霜华 · 镜海冰棘阵) ---
    public static final ResourceLocation FROST_AURA          = elden("frost_aura.png");
    public static final ResourceLocation FROST_CRYSTAL       = elden("frost_crystal.png");
    public static final ResourceLocation FROST_FLARE         = elden("frost_flare.png");
    public static final ResourceLocation FROST_GLOW          = elden("frost_glow.png");
    public static final ResourceLocation FROST_HALO          = elden("frost_halo.png");
    public static final ResourceLocation FROST_MIST          = elden("frost_mist.png");
    public static final ResourceLocation[] FROST_MOTE        = {elden("frost_mote_0.png"), elden("frost_mote_1.png"), elden("frost_mote_2.png")};
    public static final ResourceLocation FROST_SHARD         = elden("frost_shard.png");
    public static final ResourceLocation FROST_SNOWFLAKE     = elden("frost_snowflake.png");
    public static final ResourceLocation FROST_SPARK         = elden("frost_spark.png");
    public static final ResourceLocation FROST_SPARKLE       = elden("frost_sparkle.png");
    public static final ResourceLocation FROST_STAR          = elden("frost_star.png");
    public static final ResourceLocation FROST_STARDUST      = elden("frost_stardust.png");
    public static final ResourceLocation CARIAN_THORN        = elden("carian_thorn.png");

    // --- Rellana's Twin Moons (双月坠击 · 满月与暗月) ---
    public static final ResourceLocation BINARY_STAR         = elden("binary_star.png");
    public static final ResourceLocation CARIAN_BINARY       = elden("carian_binary.png");
    public static final ResourceLocation CARIAN_TWIN         = elden("carian_twin.png");
    public static final ResourceLocation NEBULA_CLOUD_TWIN   = elden("nebula_cloud_twin.png");
    public static final ResourceLocation TWIN_DUST           = elden("twin_dust.png");

    public enum Mode { BILLBOARD, FLAT_GROUND, ORIENTED_STREAK }

    private static final int MAX_PARTICLES = 2400;
    private static final List<Particle> PARTICLES = new ArrayList<>(768);

    private LunarEldenParticles() {}

    private static ResourceLocation elden(String name) {
        return ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "textures/entity/lunar_vfx/elden/" + name);
    }

    public static void spawn(ResourceLocation tex, Vec3 pos, Vec3 vel,
                             float startSize, float endSize, int lifeTicks,
                             float r, float g, float b, float alpha,
                             float rotSpeed, float drag, float gravity,
                             boolean additive, Mode mode) {
        spawnFrames(new ResourceLocation[]{tex}, pos, vel, startSize, endSize, lifeTicks,
                r, g, b, alpha, rotSpeed, drag, gravity, additive, mode);
    }

    public static void spawnFrames(ResourceLocation[] frames, Vec3 pos, Vec3 vel,
                                   float startSize, float endSize, int lifeTicks,
                                   float r, float g, float b, float alpha,
                                   float rotSpeed, float drag, float gravity,
                                   boolean additive, Mode mode) {
        if (PARTICLES.size() >= MAX_PARTICLES) {
            PARTICLES.remove(0);
        }
        float initRot = (float) (Math.random() * Mth.TWO_PI);
        PARTICLES.add(new Particle(frames, pos, vel, startSize, endSize, Math.max(2, lifeTicks),
                r, g, b, alpha, initRot, rotSpeed, drag, gravity, additive, mode));
    }

    public static void clientTick() {
        if (Minecraft.getInstance().isPaused()) return;
        for (int i = PARTICLES.size() - 1; i >= 0; i--) {
            Particle p = PARTICLES.get(i);
            p.prevX = p.x;
            p.prevY = p.y;
            p.prevZ = p.z;
            p.prevRot = p.rot;
            p.x += p.vx;
            p.y += p.vy;
            p.z += p.vz;
            p.vx *= p.drag;
            p.vy = p.vy * p.drag + p.gravity;
            p.vz *= p.drag;
            p.rot += p.rotSpeed;
            if (++p.age >= p.maxAge) {
                PARTICLES.remove(i);
            }
        }
    }

    public static void clearAll() {
        PARTICLES.clear();
    }

    public static void render(PoseStack ps, Camera camera, float partialTick) {
        if (PARTICLES.isEmpty()) return;

        Vec3 camPos = camera.getPosition();
        Quaternionf camRot = camera.rotation();
        Vector3f camRight = new Vector3f(1, 0, 0).rotate(camRot);
        Vector3f camUp = new Vector3f(0, 1, 0).rotate(camRot);
        Matrix4f mat = ps.last().pose();

        Map<ResourceLocation, List<Particle>> alphaMap = new LinkedHashMap<>();
        Map<ResourceLocation, List<Particle>> addMap = new LinkedHashMap<>();

        for (Particle p : PARTICLES) {
            float prog = Mth.clamp((p.age + partialTick) / p.maxAge, 0.0F, 1.0F);
            int idx = Math.min(p.frames.length - 1, (int) (prog * p.frames.length));
            ResourceLocation tex = p.frames[idx];
            (p.additive ? addMap : alphaMap).computeIfAbsent(tex, k -> new ArrayList<>()).add(p);
        }

        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);

        try {
            RenderSystem.defaultBlendFunc();
            flush(alphaMap, mat, camPos, camRight, camUp, partialTick);

            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            RenderSystem.setShaderColor(0.76F, 0.80F, 0.88F, 0.72F);
            flush(addMap, mat, camPos, camRight, camUp, partialTick);
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void flush(Map<ResourceLocation, List<Particle>> map, Matrix4f mat,
                              Vec3 camPos, Vector3f camRight, Vector3f camUp, float pt) {
        Tesselator tess = Tesselator.getInstance();
        for (Map.Entry<ResourceLocation, List<Particle>> e : map.entrySet()) {
            List<Particle> list = e.getValue();
            if (list.isEmpty()) continue;
            RenderSystem.setShaderTexture(0, e.getKey());
            BufferBuilder buf = tess.getBuilder();
            buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (Particle p : list) {
                float prog = Mth.clamp((p.age + pt) / p.maxAge, 0.0F, 1.0F);
                float fadeIn = prog < 0.14F ? (prog / 0.14F) : 1.0F;
                float fadeOut = prog > 0.56F ? (1.0F - (prog - 0.56F) / 0.44F) : 1.0F;
                float a = p.alpha * fadeIn * fadeOut;
                if (a <= 0.015F) continue;

                float sz = Mth.lerp(prog, p.startSize, p.endSize);
                float px = (float) (Mth.lerp(pt, p.prevX, p.x) - camPos.x);
                float py = (float) (Mth.lerp(pt, p.prevY, p.y) - camPos.y);
                float pz = (float) (Mth.lerp(pt, p.prevZ, p.z) - camPos.z);
                float rot = Mth.lerp(pt, p.prevRot, p.rot);

                if (p.mode == Mode.FLAT_GROUND) {
                    float c = Mth.cos(rot) * sz;
                    float s = Mth.sin(rot) * sz;
                    buf.vertex(mat, px - c + s, py, pz - s - c).uv(0, 0).color(p.r, p.g, p.b, a).endVertex();
                    buf.vertex(mat, px + c + s, py, pz + s - c).uv(1, 0).color(p.r, p.g, p.b, a).endVertex();
                    buf.vertex(mat, px + c - s, py, pz + s + c).uv(1, 1).color(p.r, p.g, p.b, a).endVertex();
                    buf.vertex(mat, px - c - s, py, pz - s + c).uv(0, 1).color(p.r, p.g, p.b, a).endVertex();
                } else if (p.mode == Mode.ORIENTED_STREAK) {
                    // Align 45°-diagonal Elden Ring shard/needle/jet sprite strictly along live 3D velocity vector!
                    Vec3 dir = new Vec3(p.vx, p.vy, p.vz);
                    float dLen = (float) dir.length();
                    if (dLen < 1e-4F) dir = new Vec3(0, 1, 0);
                    else dir = dir.scale(1.0 / dLen);
                    Matrix4f axis = LunarVoxelFx.axisMatrix(mat, new Vec3(px, py, pz), dir, 1.0F);
                    LunarVoxelFx.crossedDiagonalBlade(buf, false, axis, -sz * 1.4F, sz * 1.4F, sz * 0.52F,
                            2, rot, p.r, p.g, p.b, a);
                } else {
                    float c = Mth.cos(rot) * sz;
                    float s = Mth.sin(rot) * sz;
                    float rx = camRight.x * c - camUp.x * s;
                    float ry = camRight.y * c - camUp.y * s;
                    float rz = camRight.z * c - camUp.z * s;
                    float ux = camRight.x * s + camUp.x * c;
                    float uy = camRight.y * s + camUp.y * c;
                    float uz = camRight.z * s + camUp.z * c;

                    buf.vertex(mat, px - rx - ux, py - ry - uy, pz - rz - uz).uv(0, 1).color(p.r, p.g, p.b, a).endVertex();
                    buf.vertex(mat, px + rx - ux, py + ry - uy, pz + rz - uz).uv(1, 1).color(p.r, p.g, p.b, a).endVertex();
                    buf.vertex(mat, px + rx + ux, py + ry + uy, pz + rz + uz).uv(1, 0).color(p.r, p.g, p.b, a).endVertex();
                    buf.vertex(mat, px - rx + ux, py - ry + uy, pz - rz + uz).uv(0, 0).color(p.r, p.g, p.b, a).endVertex();
                }
            }
            BufferBuilder.RenderedBuffer mesh = buf.endOrDiscardIfEmpty();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
        }
    }

    private static final class Particle {
        final ResourceLocation[] frames;
        double x, y, z, prevX, prevY, prevZ;
        double vx, vy, vz;
        final float startSize, endSize;
        final int maxAge;
        final float r, g, b, alpha;
        float rot, prevRot;
        final float rotSpeed, drag, gravity;
        final boolean additive;
        final Mode mode;
        int age = 0;

        Particle(ResourceLocation[] frames, Vec3 pos, Vec3 vel,
                 float startSize, float endSize, int maxAge,
                 float r, float g, float b, float alpha,
                 float initRot, float rotSpeed, float drag, float gravity,
                 boolean additive, Mode mode) {
            this.frames = frames;
            this.x = this.prevX = pos.x;
            this.y = this.prevY = pos.y;
            this.z = this.prevZ = pos.z;
            this.vx = vel.x;
            this.vy = vel.y;
            this.vz = vel.z;
            this.startSize = startSize;
            this.endSize = endSize;
            this.maxAge = maxAge;
            this.r = r;
            this.g = g;
            this.b = b;
            this.alpha = alpha;
            this.rot = this.prevRot = initRot;
            this.rotSpeed = rotSpeed;
            this.drag = drag;
            this.gravity = gravity;
            this.additive = additive;
            this.mode = mode;
        }
    }
}

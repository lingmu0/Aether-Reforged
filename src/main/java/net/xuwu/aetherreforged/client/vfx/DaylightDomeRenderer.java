package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.worldgen.lunar.AetherTimeHelper;
import net.xuwu.aetherreforged.worldgen.lunar.DaylightDomeManager;
import net.xuwu.aetherreforged.worldgen.lunar.StarCircuit;
import net.xuwu.aetherreforged.worldgen.lunar.StarTrials;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.Collection;

/**
 * Redesigned Radiant Solar / Daylight Celestial Barrier Dome + Acropolis Trial Circuit Coordinator:
 * <ul>
 *   <li>Custom GLSL Solar Barrier Shader ({@code shaders/core/daylight_dome.*}) in pure sunlit gold /
 *       solar ivory / warm honey-amber — silky Fresnel grazing glass, procedural hexagonal solar honeycomb
 *       filigree, 12 rotating solar meridian arcs, equatorial sun-dial band, ascending sunlit corona waves,
 *       live molten-gold forcefield contact ripples, and silky dusk evaporation edge!</li>
 *   <li>Paired with pure-solar {@link LunarSpellShaders} Zenith Astrolabe Crown &amp; 12 Equatorial Solar
 *       Diamond Nodes (✦) — zero icy blue on the daylight dome!</li>
 *   <li>Invokes {@link AcropolisCircuitVfx} for all Diamond Acropolis Scheme-A Mirror/Node/Seal VFX so both
 *       run seamlessly at {@code AFTER_PARTICLES} (vanilla) and {@code AFTER_LEVEL} Layer 6 (Iris/Oculus)!</li>
 * </ul>
 */
public final class DaylightDomeRenderer {
    private static final int AZIMUTH_SEGS = 64;
    private static final int ELEV_SEGS = 28;

    private static final float SOLAR_GOLD_R = 1.00F, SOLAR_GOLD_G = 0.84F, SOLAR_GOLD_B = 0.36F;
    private static final float SOLAR_IVORY_R = 1.00F, SOLAR_IVORY_G = 0.98F, SOLAR_IVORY_B = 0.84F;
    private static final float SOLAR_AMBER_R = 0.98F, SOLAR_AMBER_G = 0.68F, SOLAR_AMBER_B = 0.20F;

    @Nullable
    private static ShaderInstance domeShader;

    private DaylightDomeRenderer() {}

    public static void registerShader(RegisterShadersEvent event) {
        domeShader = null;
        try {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "daylight_dome");
            var file = ModList.get().getModFileById(AetherReforged.MOD_ID).getFile();
            var resources = new SolarPreviewResources(event.getResourceProvider(), file.findResource(""));
            event.registerShader(new ShaderInstance(resources, id, DefaultVertexFormat.POSITION_TEX_COLOR),
                    shader -> domeShader = shader);
        } catch (IOException ex) {
            AetherReforged.LOGGER.warn("Daylight Dome shader registration failed; falling back to sunlit position-color shell", ex);
        }
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (LunarShaderCompat.isRenderingShadowPass() || LunarShaderCompat.shouldDeferToAfterLevel()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        renderDomes(level, mc.player, event.getCamera(), partialTick, event.getPoseStack());
    }

    /** Renders all active Solar Daylight Barrier Domes + Diamond Acropolis Illusioner Trial Circuit VFX. */
    public static void renderDomes(ClientLevel level, @Nullable Player player, Camera camera,
                                   float partialTick, PoseStack poseStack) {
        Collection<BlockPos> domes = DaylightDomeManager.getActiveDomes(level);
        if (domes.isEmpty()) return;

        float barrierAlpha = AetherTimeHelper.getDaylightBarrierAlpha(level);
        Vec3 cam = camera.getPosition();
        float timeSec = ((level.getGameTime() % 72000L) + partialTick) * 0.05F;
        Matrix4f worldMat = poseStack.last().pose();

        for (BlockPos center : domes) {
            double cx = center.getX() + 0.5;
            double cy = center.getY();
            double cz = center.getZ() + 0.5;
            double distSq = cam.distanceToSqr(cx, cy, cz);
            if (distSq > 440.0 * 440.0) continue;

            // 1. Always-visible Diamond Acropolis Trial Circuit (Mirrors, Nodes, Seals, Cross-City Bridges)
            BlockPos origin = center.subtract(StarCircuit.DOME);
            StarCircuit state = StarTrials.view(level, origin);
            if (distSq < 210.0 * 210.0) {
                AcropolisCircuitVfx.render(level, origin, state, camera, partialTick, poseStack);
            }

            // 2. Daytime Radiant Solar Celestial Sanctuary Dome
            if (!state.open() && barrierAlpha > 0.01F) {
                renderSolarDome(worldMat, cx, cy, cz, cam, player, barrierAlpha, timeSec);
            }
        }
    }

    private static void renderSolarDome(Matrix4f worldMat, double cx, double cy, double cz,
                                        Vec3 cam, @Nullable Player player,
                                        float barrierAlpha, float timeSec) {
        float relCx = (float) (cx - cam.x);
        float relCy = (float) (cy - cam.y);
        float relCz = (float) (cz - cam.z);

        float rx = (float) DaylightDomeManager.RADIUS_X;
        float ryUp = (float) DaylightDomeManager.RADIUS_Y_UP;
        float ryDown = (float) DaylightDomeManager.RADIUS_Y_DOWN;
        float rz = (float) DaylightDomeManager.RADIUS_Z;

        // Compute nearest point on dome surface if survival/adventure player approaches the shell
        float hitX = 0.0F, hitY = 0.0F, hitZ = 0.0F, hitProx = 0.0F;
        if (player != null && !player.isCreative() && !player.isSpectator()) {
            double dx = player.getX() - cx;
            double dy = (player.getY() + 1.0) - cy;
            double dz = player.getZ() - cz;
            double norm = Math.sqrt(DaylightDomeManager.normalizedDistSq(dx, dy, dz));
            if (Math.abs(norm - 1.0) < 0.22 && norm > 1e-4) {
                double inv = 1.0 / norm;
                hitX = (float) (dx * inv);
                hitY = (float) (dy * inv);
                hitZ = (float) (dz * inv);
                float raw = Mth.clamp(1.0F - (float) (Math.abs(norm - 1.0) / 0.22), 0.0F, 1.0F);
                hitProx = raw * raw * (3.0F - 2.0F * raw);
            }
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        try {
            // PASS A: Custom GLSL Solar Honeycomb & Astrolabe Barrier Dome Shell
            if (domeShader != null) {
                ShaderInstance s = domeShader;
                set1f(s, "DomeTime", timeSec);
                set1f(s, "BarrierAlpha", barrierAlpha);
                set3f(s, "DomeCenterRel", relCx, relCy, relCz);
                set4f(s, "DomeRadii", rx, ryUp, ryDown, rz);
                set4f(s, "PlayerHitRel", hitX, hitY, hitZ, hitProx);
                RenderSystem.setShader(() -> s);

                BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                float dissolveFloor = -1.08F + (1.0F - barrierAlpha) * 2.16F;
                for (int j = 0; j < ELEV_SEGS; j++) {
                    float v0 = (float) j / ELEV_SEGS;
                    float v1 = (float) (j + 1) / ELEV_SEGS;
                    float phi0 = (v0 - 0.5F) * Mth.PI;
                    float phi1 = (v1 - 0.5F) * Mth.PI;
                    float sin0 = Mth.sin(phi0), cos0 = Mth.cos(phi0);
                    float sin1 = Mth.sin(phi1), cos1 = Mth.cos(phi1);
                    if (sin1 < dissolveFloor - 0.16F) continue;

                    float y0 = relCy + sin0 * (sin0 >= 0.0F ? ryUp : ryDown);
                    float y1 = relCy + sin1 * (sin1 >= 0.0F ? ryUp : ryDown);

                    for (int i = 0; i < AZIMUTH_SEGS; i++) {
                        float u0 = (float) i / AZIMUTH_SEGS;
                        float u1 = (float) (i + 1) / AZIMUTH_SEGS;
                        float th0 = u0 * Mth.TWO_PI;
                        float th1 = u1 * Mth.TWO_PI;
                        float cTh0 = Mth.cos(th0), sTh0 = Mth.sin(th0);
                        float cTh1 = Mth.cos(th1), sTh1 = Mth.sin(th1);

                        bb.addVertex(worldMat, relCx + cTh0 * cos0 * rx, y0, relCz + sTh0 * cos0 * rz)
                                .setUv(u0, sin0).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                        bb.addVertex(worldMat, relCx + cTh1 * cos0 * rx, y0, relCz + sTh1 * cos0 * rz)
                                .setUv(u1, sin0).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                        bb.addVertex(worldMat, relCx + cTh1 * cos1 * rx, y1, relCz + sTh1 * cos1 * rz)
                                .setUv(u1, sin1).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                        bb.addVertex(worldMat, relCx + cTh0 * cos1 * rx, y1, relCz + sTh0 * cos1 * rz)
                                .setUv(u0, sin1).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                    }
                }
                MeshData mesh = bb.build();
                if (mesh != null) BufferUploader.drawWithShader(mesh);
            } else {
                renderSolarFallbackShell(worldMat, relCx, relCy, relCz, rx, ryUp, ryDown, rz, barrierAlpha);
            }

            // PASS B: Pure Solar-Gold Zenith Astrolabe Crown Halo & 12 Equatorial Sun-Diamond Nodes (✦)
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);

            Matrix4f domeMat = new Matrix4f(worldMat).translate(relCx, relCy, relCz);

            // 1. Concentric Rotating Solar Zenith Crown Rings (pure Sun-Gold & Sun-Ivory)
            LunarSpellShaders.bind(LunarSpellShaders.MODE_VECTOR_RING, timeSec, 0.90F);
            BufferBuilder ringBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            float crownY = ryUp + 0.65F;
            Matrix4f crownM = new Matrix4f(domeMat).translate(0.0F, crownY, 0.0F);
            LunarVoxelMeshes.vectorRingQuad(ringBuf, crownM, 15.5F, SOLAR_GOLD_R, SOLAR_GOLD_G, SOLAR_GOLD_B, 0.92F * barrierAlpha);
            LunarVoxelMeshes.vectorRingQuad(ringBuf, crownM, 11.2F, SOLAR_IVORY_R, SOLAR_IVORY_G, SOLAR_IVORY_B, 0.85F * barrierAlpha);
            Matrix4f crownTilt = new Matrix4f(crownM).rotateX(0.18F * Mth.sin(timeSec * 0.45F)).rotateZ(0.16F * Mth.cos(timeSec * 0.40F));
            LunarVoxelMeshes.vectorRingQuad(ringBuf, crownTilt, 19.0F, SOLAR_AMBER_R, SOLAR_AMBER_G, SOLAR_AMBER_B, 0.64F * barrierAlpha);

            // 12 Equatorial Solar Medallion Vector Rings along the rim
            for (int i = 0; i < 12; i++) {
                float th = i * (Mth.TWO_PI / 12.0F) - timeSec * 0.022F;
                float ex = Mth.cos(th) * rx;
                float ez = Mth.sin(th) * rz;
                Matrix4f eqM = new Matrix4f(domeMat).translate(ex, 0.0F, ez)
                        .rotateY(-th + Mth.HALF_PI).rotateX(Mth.HALF_PI);
                LunarVoxelMeshes.vectorRingQuad(ringBuf, eqM, 3.8F, SOLAR_GOLD_R, SOLAR_GOLD_G, SOLAR_GOLD_B, 0.78F * barrierAlpha);
            }
            MeshData ringMesh = ringBuf.build();
            if (ringMesh != null) BufferUploader.drawWithShader(ringMesh);

            // 2. Radiant Zenith Sun-Star + 12 Equatorial Solar Diamond Flares (✦)
            LunarSpellShaders.bind(LunarSpellShaders.MODE_STAR_FLARE, timeSec, 0.94F);
            BufferBuilder flareBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            LunarVoxelMeshes.starFlareBillboard(flareBuf, domeMat, 0.0F, crownY + 0.4F, 0.0F,
                    7.8F, timeSec * 0.25F, SOLAR_IVORY_R, SOLAR_IVORY_G, SOLAR_IVORY_B, 0.95F * barrierAlpha);
            for (int i = 0; i < 12; i++) {
                float th = i * (Mth.TWO_PI / 12.0F) - timeSec * 0.022F;
                float ex = Mth.cos(th) * rx;
                float ez = Mth.sin(th) * rz;
                float pulse = 0.85F + 0.15F * Mth.sin(timeSec * 2.4F + i);
                LunarVoxelMeshes.starFlareBillboard(flareBuf, domeMat, ex, 0.0F, ez,
                        3.4F * pulse, timeSec * 0.4F + i, SOLAR_GOLD_R, SOLAR_GOLD_G, SOLAR_GOLD_B, 0.90F * barrierAlpha);
            }
            MeshData flareMesh = flareBuf.build();
            if (flareMesh != null) BufferUploader.drawWithShader(flareMesh);
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void renderSolarFallbackShell(Matrix4f mat, float relCx, float relCy, float relCz,
                                                 float rx, float ryUp, float ryDown, float rz, float alpha) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int j = 0; j < 18; j++) {
            float phi0 = ((float) j / 18 - 0.5F) * Mth.PI;
            float phi1 = ((float) (j + 1) / 18 - 0.5F) * Mth.PI;
            float s0 = Mth.sin(phi0), c0 = Mth.cos(phi0);
            float s1 = Mth.sin(phi1), c1 = Mth.cos(phi1);
            float y0 = relCy + s0 * (s0 >= 0 ? ryUp : ryDown);
            float y1 = relCy + s1 * (s1 >= 0 ? ryUp : ryDown);
            for (int i = 0; i < 36; i++) {
                float th0 = i * Mth.TWO_PI / 36.0F;
                float th1 = (i + 1) * Mth.TWO_PI / 36.0F;
                float a = 0.16F * alpha;
                bb.addVertex(mat, relCx + Mth.cos(th0) * c0 * rx, y0, relCz + Mth.sin(th0) * c0 * rz).setColor(SOLAR_GOLD_R, SOLAR_GOLD_G, SOLAR_GOLD_B, a);
                bb.addVertex(mat, relCx + Mth.cos(th1) * c0 * rx, y0, relCz + Mth.sin(th1) * c0 * rz).setColor(SOLAR_GOLD_R, SOLAR_GOLD_G, SOLAR_GOLD_B, a);
                bb.addVertex(mat, relCx + Mth.cos(th1) * c1 * rx, y1, relCz + Mth.sin(th1) * c1 * rz).setColor(SOLAR_IVORY_R, SOLAR_IVORY_G, SOLAR_IVORY_B, a);
                bb.addVertex(mat, relCx + Mth.cos(th0) * c1 * rx, y1, relCz + Mth.sin(th0) * c1 * rz).setColor(SOLAR_IVORY_R, SOLAR_IVORY_G, SOLAR_IVORY_B, a);
            }
        }
        MeshData mesh = bb.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    private static void set1f(ShaderInstance s, String name, float v) {
        Uniform u = s.getUniform(name);
        if (u != null) u.set(v);
    }

    private static void set3f(ShaderInstance s, String name, float x, float y, float z) {
        Uniform u = s.getUniform(name);
        if (u != null) u.set(x, y, z);
    }

    private static void set4f(ShaderInstance s, String name, float x, float y, float z, float w) {
        Uniform u = s.getUniform(name);
        if (u != null) u.set(x, y, z, w);
    }
}

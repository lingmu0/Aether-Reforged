package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.entity.lunar.AstralLunarisEntity;
import net.xuwu.aetherreforged.worldgen.lunar.LunarExpanseManager;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.io.IOException;

/**
 * Renders the Elden Ring Rennala Phase 2-inspired endless Mirror Sea in aether_reforged:lunar_expanse:
 * 1. Real-time planar mirrored 3D reflections of Astral Lunaris, Players, Crescent Waves, Lunar Orbs,
 *    Mirages, and Falling Moon upside-down across Y = WATER_Y (with flipped CW front-face winding).
 * 2. Seamless procedural GLSL shallow mirror-water surface (shaders/core/lunar_mirror_water.*)
 *    with animated multi-octave ripples, Fresnel reflectivity, shimmering liquid-silver moonlight path
 *    stretching from the colossal northern Full Moon right up to the player's feet, live footstep splash
 *    rings, boss tidal aura rings, Eclipse color sync, and seamless infinite horizon mist blend!
 */
public final class LunarMirrorWaterRenderer {
    public static final double WATER_Y = LunarExpanseManager.ARENA_FLOOR_Y + 0.995;
    private static final float PLANE_HALF_EXTENT = 220.0F;
    private static final int GRID_DIVS = 12;
    private static final int MAX_RIPPLES = 8;
    private static final int MAX_REFLECTED_ENTITIES = 48;

    private static final class FootstepRipple {
        double worldX;
        double worldZ;
        float ageSec = 99.0F;
        float strength = 0.0F;
    }

    private static final FootstepRipple[] RIPPLES = new FootstepRipple[MAX_RIPPLES];
    private static int nextRippleSlot = 0;
    private static int stepRippleCooldown = 0;
    private static double lastStepX = Double.NaN;
    private static double lastStepZ = Double.NaN;

    @Nullable
    private static ShaderInstance waterShader;
    private static boolean renderingMirror = false;

    public static boolean isRenderingMirror() {
        return renderingMirror;
    }

    static {
        for (int i = 0; i < MAX_RIPPLES; i++) {
            RIPPLES[i] = new FootstepRipple();
        }
    }

    private LunarMirrorWaterRenderer() {}

    public static void registerShader(RegisterShadersEvent event) {
        waterShader = null;
        try {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "lunar_mirror_water");
            var file = ModList.get().getModFileById(AetherReforged.MOD_ID).getFile();
            var resources = new SolarPreviewResources(event.getResourceProvider(), file.findResource(""));
            event.registerShader(new LunarShaderInstance(resources, id, DefaultVertexFormat.POSITION),
                    shader -> waterShader = shader);
        } catch (IOException ex) {
            AetherReforged.LOGGER.warn("Lunar Mirror Water shader registration failed; falling back to flat water", ex);
        }
    }

    public static void clearAll() {
        for (FootstepRipple r : RIPPLES) {
            r.ageSec = 99.0F;
            r.strength = 0.0F;
        }
        nextRippleSlot = 0;
        stepRippleCooldown = 0;
        lastStepX = Double.NaN;
        lastStepZ = Double.NaN;
    }

    public static void clientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        ClientLevel level = mc.level;
        if (level == null || !LunarExpanseManager.isInLunarExpanse(level) || LunarFinale.isVoid(level)) {
            return;
        }
        for (FootstepRipple r : RIPPLES) {
            if (r.strength > 0.001F) {
                r.ageSec += 0.05F;
                if (r.ageSec > 3.0F) {
                    r.strength = 0.0F;
                }
            }
        }
        if (stepRippleCooldown > 0) stepRippleCooldown--;

        Player player = mc.player;
        if (player != null && !player.isSpectator() && Math.abs(player.getY() - (LunarExpanseManager.ARENA_FLOOR_Y + 1.0)) < 0.35) {
            double px = player.getX();
            double pz = player.getZ();
            if (Double.isNaN(lastStepX)) {
                lastStepX = px;
                lastStepZ = pz;
            }
            double moved = Math.hypot(px - lastStepX, pz - lastStepZ);
            if (moved >= 0.42 && stepRippleCooldown <= 0) {
                spawnRipple(px, pz, Mth.clamp((float) (moved * 1.15), 0.55F, 1.0F));
                lastStepX = px;
                lastStepZ = pz;
                stepRippleCooldown = 10;
            }
        }
    }

    private static void spawnRipple(double x, double z, float strength) {
        FootstepRipple r = RIPPLES[nextRippleSlot];
        nextRippleSlot = (nextRippleSlot + 1) % MAX_RIPPLES;
        r.worldX = x;
        r.worldZ = z;
        r.ageSec = 0.0F;
        r.strength = strength;
    }

    /**
     * Triggers an expanding luminous shock-ripple directly in the GLSL Mirror Sea water shader
     * whenever an Astral Lunaris spell impacts or erupts through the water surface!
     */
    public static void spawnImpactRipple(double worldX, double worldZ, float strength) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !LunarExpanseManager.isInLunarExpanse(mc.level)) {
            return;
        }
        spawnRipple(worldX, worldZ, Mth.clamp(strength, 1.2F, 2.0F));
    }

    /**
     * Triggers a footstep-speed water ripple right at the base of the Mirror-Sea air wall
     * so ripples on the vertical barrier and horizontal floor expand together seamlessly!
     */
    public static void spawnTouchRipple(double worldX, double worldZ, float strength) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !LunarExpanseManager.isInLunarExpanse(mc.level)) {
            return;
        }
        spawnRipple(worldX, worldZ, Mth.clamp(strength, 0.45F, 1.05F));
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || renderingMirror
                || LunarShaderCompat.isRenderingShadowPass()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !LunarExpanseManager.isInLunarExpanse(level) || LunarFinale.isVoid(level)) {
            return;
        }
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        if (cam.y < WATER_Y - 0.02) {
            return;
        }

        float partialTick = event.getPartialTick();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        // Ensure all real entities above the water have finished flushing into color & depth buffers first!
        bufferSource.endBatch();

        // 1. Render real-time 3D planar mirrored entity reflections below WATER_Y
        //    (Under Iris, GeckoLib Boss & Players render cleanly into Iris's G-buffer with full shaderpack lighting,
        //     while custom-shader mirrored VFX queue automatically for AFTER_LEVEL Layer 2!)
        renderMirroredEntities(mc, level, cam, partialTick, poseStack, bufferSource);

        // 2. Render endless animated shimmering GLSL Mirror Water surface at WATER_Y
        //    (Deferred to AFTER_LEVEL Layer 3 when an Iris / Oculus shaderpack is active!)
        if (!LunarShaderCompat.shouldDeferToAfterLevel()) {
            LunarShaderCompat.withWorldView(event.getPoseStack(),
                    () -> renderMirrorWaterPlane(level, cam, partialTick, new PoseStack()));
        }
    }

    /** Called by {@link LunarShaderCompat} at AFTER_LEVEL Layer 3 when an Iris / Oculus shaderpack is active. */
    public static void renderMirrorWaterPlaneDeferred(ClientLevel level, Vec3 cam, float partialTick, PoseStack poseStack) {
        renderMirrorWaterPlane(level, cam, partialTick, poseStack);
    }

    private static void renderMirroredEntities(Minecraft mc, ClientLevel level, Vec3 cam,
                                               float partialTick, PoseStack poseStack,
                                               MultiBufferSource.BufferSource bufferSource) {
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        renderingMirror = true;
        boolean prevShadow = true;
        int reflectedCount = 0;
        int packedLight = LightTexture.pack(13, 15);

        try {
            dispatcher.setRenderShadow(false);
            GL11.glFrontFace(GL11.GL_CW);

            for (Entity entity : level.entitiesForRendering()) {
                if (reflectedCount >= MAX_REFLECTED_ENTITIES) break;
                if (entity == null || entity.isInvisible() || entity.isSpectator()) continue;
                if (entity.getBoundingBox().maxY < WATER_Y + 0.02) continue;
                if (entity.getY() < WATER_Y - 1.2) continue;

                double ex = Mth.lerp(partialTick, entity.xOld, entity.getX());
                double ey = Mth.lerp(partialTick, entity.yOld, entity.getY());
                double ez = Mth.lerp(partialTick, entity.zOld, entity.getZ());
                double dx = ex - cam.x;
                double dz = ez - cam.z;
                if (dx * dx + dz * dz > 74.0 * 74.0) continue;

                float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
                poseStack.pushPose();
                try {
                    poseStack.translate(dx, (2.0 * WATER_Y - ey) - cam.y, dz);
                    poseStack.scale(1.0F, -1.0F, 1.0F);
                    renderTypedMirrored(dispatcher, entity, yaw, partialTick, poseStack, bufferSource, packedLight);
                    reflectedCount++;
                } catch (Throwable ignored) {
                    // Protect mirror pass from any third-party entity renderer assumptions
                } finally {
                    poseStack.popPose();
                }
            }
            // Flush all mirrored entity draw batches BEFORE restoring GL_CCW winding!
            bufferSource.endBatch();
        } finally {
            GL11.glFrontFace(GL11.GL_CCW);
            dispatcher.setRenderShadow(prevShadow);
            renderingMirror = false;
        }
    }

    private static <T extends Entity> void renderTypedMirrored(EntityRenderDispatcher dispatcher, T entity,
                                                               float yaw, float partialTick, PoseStack poseStack,
                                                               MultiBufferSource bufferSource, int packedLight) {
        EntityRenderer<? super T> renderer = dispatcher.getRenderer(entity);
        Vec3 offset = renderer.getRenderOffset(entity, partialTick);
        if (offset.x != 0.0 || offset.y != 0.0 || offset.z != 0.0) {
            poseStack.translate(offset.x, offset.y, offset.z);
        }
        renderer.render(entity, yaw, partialTick, poseStack, bufferSource, packedLight);
    }

    private static void renderMirrorWaterPlane(ClientLevel level, Vec3 cam, float partialTick, PoseStack poseStack) {
        float timeSec = ((level.getGameTime() % 72000L) + partialTick) * 0.05F;
        float eclipse = LunarExpanseSkyEffects.queryEclipseProgress();
        float relY = (float) (WATER_Y - cam.y);

        // Locate nearest live Astral Lunaris for subtle underwater celestial tide ripples
        float bossRelX = 0.0F;
        float bossRelZ = 0.0F;
        float bossStrength = 0.0F;
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof AstralLunarisEntity boss && boss.isAlive()) {
                double bx = Mth.lerp(partialTick, boss.xOld, boss.getX());
                double bz = Mth.lerp(partialTick, boss.zOld, boss.getZ());
                bossRelX = (float) (bx - cam.x);
                bossRelZ = (float) (bz - cam.z);
                bossStrength = boss.getPhase() >= 2 ? 1.0F : 0.72F;
                break;
            }
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        Matrix4f mat = poseStack.last().pose();
        Tesselator tess = Tesselator.getInstance();

        if (waterShader != null) {
            ShaderInstance shader = waterShader;
            set1f(shader, "WaterTime", timeSec);
            set1f(shader, "Eclipse", eclipse);
            // Anchor wave coordinates to the nearest arena slot origin so crossing x=0 or z=0 NEVER wraps/jitters!
            double slotCenterX = LunarExpanseManager.slotOriginX(LunarExpanseManager.nearestSlotIndex(cam.x));
            set2f(shader, "CamXZMod", (float) (cam.x - slotCenterX), (float) cam.z);
            set3f(shader, "BossRelXZ", bossRelX, bossRelZ, bossStrength);
            for (int i = 0; i < MAX_RIPPLES; i++) {
                FootstepRipple r = RIPPLES[i];
                float age = r.ageSec + partialTick * 0.05F;
                set4f(shader, "Ripple" + i,
                        (float) (r.worldX - cam.x),
                        (float) (r.worldZ - cam.z),
                        age,
                        r.strength);
            }

            RenderSystem.setShader(() -> shader);
            BufferBuilder bb = tess.getBuilder();
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            float step = (PLANE_HALF_EXTENT * 2.0F) / GRID_DIVS;
            for (int gx = 0; gx < GRID_DIVS; gx++) {
                float x0 = -PLANE_HALF_EXTENT + gx * step;
                float x1 = x0 + step;
                for (int gz = 0; gz < GRID_DIVS; gz++) {
                    float z0 = -PLANE_HALF_EXTENT + gz * step;
                    float z1 = z0 + step;
                    bb.vertex(mat, x0, relY, z0).endVertex();
                    bb.vertex(mat, x0, relY, z1).endVertex();
                    bb.vertex(mat, x1, relY, z1).endVertex();
                    bb.vertex(mat, x1, relY, z0).endVertex();
                }
            }
            BufferUploader.drawWithShader(bb.end());
        } else {
            // Clean translucent nocturnal teal mirror fallback if custom shader is unavailable
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder bb = tess.getBuilder();
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            int col = eclipse > 0.35F ? 0x6E1A1038 : 0x68102C3D;
            bb.vertex(mat, -PLANE_HALF_EXTENT, relY, -PLANE_HALF_EXTENT).color(col).endVertex();
            bb.vertex(mat, -PLANE_HALF_EXTENT, relY,  PLANE_HALF_EXTENT).color(col).endVertex();
            bb.vertex(mat,  PLANE_HALF_EXTENT, relY,  PLANE_HALF_EXTENT).color(col).endVertex();
            bb.vertex(mat,  PLANE_HALF_EXTENT, relY, -PLANE_HALF_EXTENT).color(col).endVertex();
            BufferUploader.drawWithShader(bb.end());
        }

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void set1f(ShaderInstance s, String name, float v) {
        Uniform u = s.getUniform(name);
        if (u != null) u.set(v);
    }

    private static void set2f(ShaderInstance s, String name, float x, float y) {
        Uniform u = s.getUniform(name);
        if (u != null) u.set(x, y);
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

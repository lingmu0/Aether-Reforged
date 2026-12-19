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
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.worldgen.lunar.LunarExpanseManager;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.io.IOException;

/**
 * Proximity-revealed nocturnal liquid-mirror air wall around the circular Mirror Sea combat boundary
 * ({@code R = LunarExpanseManager.ARENA_PLAY_RADIUS}):
 * <ul>
 *   <li>Completely invisible when far from the edge so the endless Rennala Moon horizon stays pristine</li>
 *   <li>Smoothly materializes as a translucent liquid-silver / Eclipse-violet mirror veil when approaching within ~9 blocks</li>
 *   <li>Smoothly slides survival players along the circular boundary with zero rubberbanding</li>
 *   <li>Emits live concentric expanding moonlight water ripples directly on the vertical air wall (and matching floor
 *       ripples on {@link LunarMirrorWaterRenderer}) whenever the player presses against or slides along the edge!</li>
 * </ul>
 */
public final class LunarArenaBarrierRenderer {
    private static final double WALL_RADIUS = LunarExpanseManager.ARENA_PLAY_RADIUS;
    private static final double PLAYER_CLAMP_RADIUS = WALL_RADIUS - 0.35;
    private static final double REVEAL_RANGE = 10.5;
    private static final double TOUCH_RANGE = 1.45;
    private static final float WALL_HEIGHT = 14.0F;
    private static final int MAX_TOUCHES = 4;

    private static final class TouchRipple {
        double wx, wy, wz;
        float ageSec = 99.0F;
    }

    private static final TouchRipple[] TOUCHES = new TouchRipple[MAX_TOUCHES];
    private static int nextTouchSlot = 0;
    private static int touchCooldown = 0;
    private static boolean wasTouching = false;
    private static double lastTouchAngle = Double.NaN;
    private static double lastTouchY = Double.NaN;

    @Nullable
    private static ShaderInstance barrierShader;

    static {
        for (int i = 0; i < MAX_TOUCHES; i++) {
            TOUCHES[i] = new TouchRipple();
        }
    }

    private LunarArenaBarrierRenderer() {}

    public static void registerShader(RegisterShadersEvent event) {
        barrierShader = null;
        try {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "lunar_arena_barrier");
            var file = ModList.get().getModFileById(AetherReforged.MOD_ID).getFile();
            var resources = new SolarPreviewResources(event.getResourceProvider(), file.findResource(""));
            event.registerShader(new LunarShaderInstance(resources, id, DefaultVertexFormat.POSITION_TEX_COLOR),
                    shader -> barrierShader = shader);
        } catch (IOException ex) {
            AetherReforged.LOGGER.warn("Lunar Arena Barrier shader registration failed; falling back to flat veil", ex);
        }
    }

    public static void clearAll() {
        for (TouchRipple t : TOUCHES) {
            t.ageSec = 99.0F;
        }
        nextTouchSlot = 0;
        touchCooldown = 0;
        wasTouching = false;
        lastTouchAngle = Double.NaN;
        lastTouchY = Double.NaN;
    }

    public static void clientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        ClientLevel level = mc.level;
        if (level == null || !LunarExpanseManager.isInLunarExpanse(level) || LunarFinale.isVoid(level)) {
            return;
        }

        for (TouchRipple t : TOUCHES) {
            if (t.ageSec < 3.0F) {
                t.ageSec += 0.05F;
            }
        }
        if (touchCooldown > 0) touchCooldown--;

        LocalPlayer player = mc.player;
        if (player == null || player.isSpectator()) return;

        int slotIdx = LunarExpanseManager.nearestSlotIndex(player.getX());
        double ox = LunarExpanseManager.slotOriginX(slotIdx) + 0.5;
        double oz = 0.5;
        double dx = player.getX() - ox;
        double dz = player.getZ() - oz;
        double dist = Math.hypot(dx, dz);
        if (dist < 0.01) return;

        double nx = dx / dist;
        double nz = dz / dist;

        // 1. Smooth client-side circular air-wall collision (zero rubberband, lets player slide cleanly along the curve!)
        if (!player.isCreative() && dist > PLAYER_CLAMP_RADIUS) {
            double cx = ox + nx * PLAYER_CLAMP_RADIUS;
            double cz = oz + nz * PLAYER_CLAMP_RADIUS;
            player.setPos(cx, player.getY(), cz);
            Vec3 vel = player.getDeltaMovement();
            double outDot = vel.x * nx + vel.z * nz;
            if (outDot > 0.0) {
                player.setDeltaMovement(vel.x - nx * outDot, vel.y, vel.z - nz * outDot);
            }
            dx = cx - ox;
            dz = cz - oz;
            dist = PLAYER_CLAMP_RADIUS;
        }

        // 2. Live Touch Ripple emission whenever pressed tightly against the barrier (works in Survival AND Creative!)
        double distToWall = Math.abs(WALL_RADIUS - dist);
        boolean touching = distToWall <= TOUCH_RANGE
                && player.getY() >= LunarMirrorWaterRenderer.WATER_Y - 1.5
                && player.getY() <= LunarMirrorWaterRenderer.WATER_Y + WALL_HEIGHT;

        if (touching) {
            double ang = Math.atan2(dz, dx);
            double contactX = ox + nx * WALL_RADIUS;
            double contactZ = oz + nz * WALL_RADIUS;
            double contactY = Mth.clamp(player.getY() + 1.05, LunarMirrorWaterRenderer.WATER_Y + 0.35,
                    LunarMirrorWaterRenderer.WATER_Y + WALL_HEIGHT - 1.0);

            boolean movedAlong = Double.isNaN(lastTouchAngle)
                    || Math.abs(Mth.wrapDegrees((float) Math.toDegrees(ang - lastTouchAngle))) * (WALL_RADIUS * Math.PI / 180.0) >= 0.42
                    || Math.abs(contactY - lastTouchY) >= 0.42;

            boolean pressingOutward = (player.getDeltaMovement().x * nx + player.getDeltaMovement().z * nz) > 0.005
                    || player.input.forwardImpulse != 0.0F || player.input.leftImpulse != 0.0F;

            if (!wasTouching || (touchCooldown <= 0 && (movedAlong || pressingOutward))) {
                spawnTouchRipple(contactX, contactY, contactZ);
                // Synchronized floor ripple right at the base of the air wall so wall & floor ripples connect seamlessly!
                LunarMirrorWaterRenderer.spawnTouchRipple(contactX, contactZ, 0.92F);
                if (!wasTouching || touchCooldown <= 0) {
                    player.playSound(SoundEvents.PLAYER_SPLASH, 0.16F, 1.55F + (level.random.nextFloat() - 0.5F) * 0.15F);
                }
                lastTouchAngle = ang;
                lastTouchY = contactY;
                touchCooldown = movedAlong ? 8 : 15;
            }
        }
        wasTouching = touching;
    }

    private static void spawnTouchRipple(double x, double y, double z) {
        TouchRipple r = TOUCHES[nextTouchSlot];
        nextTouchSlot = (nextTouchSlot + 1) % MAX_TOUCHES;
        r.wx = x;
        r.wy = y;
        r.wz = z;
        r.ageSec = 0.0F;
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        if (LunarShaderCompat.isRenderingShadowPass() || LunarShaderCompat.shouldDeferToAfterLevel()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null || !LunarExpanseManager.isInLunarExpanse(level) || LunarFinale.isVoid(level)) {
            return;
        }
        float pt = event.getPartialTick();
        LunarShaderCompat.withWorldView(event.getPoseStack(),
                () -> renderBarrier(level, player, event.getCamera(), pt, new PoseStack()));
    }

    /** Renders the proximity-revealed Mirror-Sea liquid air wall & live contact ripples. */
    public static void renderBarrier(ClientLevel level, LocalPlayer player, Camera camera, float pt, PoseStack poseStack) {
        double px = Mth.lerp(pt, player.xOld, player.getX());
        double py = Mth.lerp(pt, player.yOld, player.getY());
        double pz = Mth.lerp(pt, player.zOld, player.getZ());

        int slotIdx = LunarExpanseManager.nearestSlotIndex(px);
        double ox = LunarExpanseManager.slotOriginX(slotIdx) + 0.5;
        double oz = 0.5;
        double dx = px - ox;
        double dz = pz - oz;
        double dist = Math.hypot(dx, dz);
        double distToWall = Math.abs(WALL_RADIUS - dist);

        boolean anyActiveTouch = false;
        for (TouchRipple t : TOUCHES) {
            if (t.ageSec < 2.4F) {
                anyActiveTouch = true;
                break;
            }
        }

        // Completely invisible & zero draw calls when far from the boundary!
        if (distToWall > REVEAL_RANGE && !anyActiveTouch) {
            return;
        }

        float proxStrength = (float) Mth.clamp(1.0 - (distToWall / REVEAL_RANGE), 0.0, 1.0);
        // Smooth cubic ease so the barrier appears gracefully as you walk near the edge
        proxStrength = proxStrength * proxStrength * (3.0F - 2.0F * proxStrength);

        Vec3 cam = camera.getPosition();
        float timeSec = ((level.getGameTime() % 72000L) + pt) * 0.05F;
        float eclipse = LunarExpanseSkyEffects.queryEclipseProgress();

        // Nearest point on the circular wall to the player
        double centerAng = dist > 0.01 ? Math.atan2(dz, dx) : 0.0;
        double nearestWx = ox + Math.cos(centerAng) * WALL_RADIUS;
        double nearestWz = oz + Math.sin(centerAng) * WALL_RADIUS;
        double nearestWy = Mth.clamp(py + 1.05, LunarMirrorWaterRenderer.WATER_Y + 0.35,
                LunarMirrorWaterRenderer.WATER_Y + WALL_HEIGHT - 1.0);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        try {
            Matrix4f mat = poseStack.last().pose();
            Tesselator tess = Tesselator.getInstance();
            float y0 = (float) (LunarMirrorWaterRenderer.WATER_Y - cam.y);
            float y1 = y0 + WALL_HEIGHT;

            // Render a crisp curved cylindrical arc (±36° around the player's wall contact angle -> 28 segments!)
            int segs = 28;
            double halfSpan = Math.toRadians(36.0);

            if (barrierShader != null) {
                ShaderInstance s = barrierShader;
                set1f(s, "WallTime", timeSec);
                set1f(s, "Eclipse", eclipse);
                set4f(s, "PlayerWallPos",
                        (float) (nearestWx - cam.x),
                        (float) (nearestWy - cam.y),
                        (float) (nearestWz - cam.z),
                        proxStrength);
                for (int i = 0; i < MAX_TOUCHES; i++) {
                    TouchRipple tr = TOUCHES[i];
                    float age = tr.ageSec < 3.0F ? (tr.ageSec + pt * 0.05F) : 99.0F;
                    set4f(s, "Touch" + i,
                            (float) (tr.wx - cam.x),
                            (float) (tr.wy - cam.y),
                            (float) (tr.wz - cam.z),
                            age);
                }

                RenderSystem.setShader(() -> s);
                BufferBuilder bb = tess.getBuilder();
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                for (int i = 0; i < segs; i++) {
                    double a0 = centerAng - halfSpan + (2.0 * halfSpan) * (i / (double) segs);
                    double a1 = centerAng - halfSpan + (2.0 * halfSpan) * ((i + 1) / (double) segs);
                    float x0 = (float) (ox + Math.cos(a0) * WALL_RADIUS - cam.x);
                    float z0 = (float) (oz + Math.sin(a0) * WALL_RADIUS - cam.z);
                    float x1 = (float) (ox + Math.cos(a1) * WALL_RADIUS - cam.x);
                    float z1 = (float) (oz + Math.sin(a1) * WALL_RADIUS - cam.z);
                    float u0 = (float) (a0 * WALL_RADIUS);
                    float u1 = (float) (a1 * WALL_RADIUS);

                    bb.vertex(mat, x0, y0, z0).uv(u0, 0.0F).color(1.0F, 1.0F, 1.0F, 1.0F).endVertex();
                    bb.vertex(mat, x1, y0, z1).uv(u1, 0.0F).color(1.0F, 1.0F, 1.0F, 1.0F).endVertex();
                    bb.vertex(mat, x1, y1, z1).uv(u1, WALL_HEIGHT).color(1.0F, 1.0F, 1.0F, 1.0F).endVertex();
                    bb.vertex(mat, x0, y1, z0).uv(u0, WALL_HEIGHT).color(1.0F, 1.0F, 1.0F, 1.0F).endVertex();
                }
                BufferUploader.drawWithShader(bb.end());
            } else {
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                BufferBuilder bb = tess.getBuilder();
                bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                int col = ((int) (proxStrength * 90.0F) << 24) | (eclipse > 0.35F ? 0x6640C0 : 0x3888A8);
                for (int i = 0; i < segs; i++) {
                    double a0 = centerAng - halfSpan + (2.0 * halfSpan) * (i / (double) segs);
                    double a1 = centerAng - halfSpan + (2.0 * halfSpan) * ((i + 1) / (double) segs);
                    float x0 = (float) (ox + Math.cos(a0) * WALL_RADIUS - cam.x);
                    float z0 = (float) (oz + Math.sin(a0) * WALL_RADIUS - cam.z);
                    float x1 = (float) (ox + Math.cos(a1) * WALL_RADIUS - cam.x);
                    float z1 = (float) (oz + Math.sin(a1) * WALL_RADIUS - cam.z);
                    bb.vertex(mat, x0, y0, z0).color(col).endVertex();
                    bb.vertex(mat, x1, y0, z1).color(col).endVertex();
                    bb.vertex(mat, x1, y1, z1).color(0x00000000).endVertex();
                    bb.vertex(mat, x0, y1, z0).color(0x00000000).endVertex();
                }
                BufferUploader.drawWithShader(bb.end());
            }
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void set1f(ShaderInstance s, String name, float v) {
        Uniform u = s.getUniform(name);
        if (u != null) u.set(v);
    }

    private static void set4f(ShaderInstance s, String name, float x, float y, float z, float w) {
        Uniform u = s.getUniform(name);
        if (u != null) u.set(x, y, z, w);
    }
}

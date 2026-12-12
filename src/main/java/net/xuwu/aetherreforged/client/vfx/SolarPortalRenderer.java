package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.RenderTickEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.mixin.client.LightTextureAccessor;
import net.xuwu.aetherreforged.network.ModNetworking;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumArenaLoader;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Draws the arena through the Gold Dungeon's stencil aperture using the server's portal transform.
 * A completed source frame covers the dimension swap until the arena preview or compiled
 * destination terrain has rendered. Replacement renderers keep ownership of their chunk buffers.
 */
public final class SolarPortalRenderer {
    private static final Set<BlockPos> ACTIVE_PORTALS = ConcurrentHashMap.newKeySet();

    private static final ExecutorService MESH_WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Solar Sanctum Preview");
        thread.setDaemon(true);
        return thread;
    });
    private static int idlePreviewTicks;
    private static final long UPLOAD_BUDGET_NANOS = 1_000_000L;
    private static final ArrayDeque<VertexBuffer> retiredBuffers = new ArrayDeque<>();
    private static final List<GpuBatch> uploads = new ArrayList<>();
    private static List<GpuBatch> arenaVbos = List.of();
    @Nullable
    private static CompletableFuture<SolarArenaMesh.Prepared> meshTask;
    @Nullable
    private static SolarArenaMesh.Prepared readyMesh;
    @Nullable
    private static SolarArenaMesh.Prepared previewData;
    @Nullable
    private static MeshRequest meshRequest;
    @Nullable
    private static SolarArenaLighting arenaLighting;
    private static List<SolarArenaMesh.LitDisplay> previewDisplays = List.of();
    private static BufferBuilder displayBuffer;

    @Nullable
    private static TextureTarget snapshot;
    @Nullable
    private static ClientLevel snapshotLevel;
    @Nullable
    private static ClientLevel renderedLevel;
    @Nullable
    private static ClientLevel lastWorldFrameLevel;
    @Nullable
    private static ClientLevel lightmapLevel;
    private static int lastWorldFramebuffer = -1;

    @Nullable
    private static ModNetworking.SeamlessTransferPayload transfer;
    @Nullable
    private static SolarTerrainHandoff handoff;
    private static boolean destinationPositioned;
    private static boolean motionRestored;
    private static boolean destinationTerrainRendered;
    private static boolean previewFrame;
    private static boolean nativeFrame;
    private static boolean drawListSuppressed;
    private static boolean compileHookRan;
    private static final SolarArrivalGate arrival = new SolarArrivalGate();
    private static Vec3 entryMotion;
    private static long taskWindowEnd;
    private static int waitingForPositionTicks;
    private static List<UUID> displayIds = List.of();
    private static final Set<UUID> liveDisplays = new HashSet<>();

    private SolarPortalRenderer() {}

    public static void registerPortal(BlockPos pos) {
        ACTIVE_PORTALS.add(pos.immutable());
    }

    public static void unregisterPortal(BlockPos pos) {
        ACTIVE_PORTALS.remove(pos);
    }

    public static void clearAll() {
        ACTIVE_PORTALS.clear();
        while (!retiredBuffers.isEmpty()) retiredBuffers.removeFirst().close();
        invalidatePreview();
        if (displayBuffer != null) {
            
            displayBuffer = null;
        }
        endHandoff();
        renderedLevel = null;
        lastWorldFrameLevel = null;
        lastWorldFramebuffer = -1;
        snapshotLevel = null;
        if (snapshot != null) {
            snapshot.destroyBuffers();
            snapshot = null;
        }
    }

    public static void disposeGpu() {
        clearAll();
    }

    public static void invalidatePreview() {
        resetPendingMesh();
        previewDisplays = List.of();
        displayIds = List.of();
        arenaVbos.forEach(GpuBatch::close);
        arenaVbos = List.of();
        previewData = null;
        if (arenaLighting != null) {
            arenaLighting.close();
            arenaLighting = null;
        }
    }

    public static void onSeamlessTransferPacket(ModNetworking.SeamlessTransferPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel source = mc.level;
        if (source == null || mc.player == null || mc.player.level() != source
                || SolarSanctumManager.isInSolarSanctum(source)) return;
        transfer = payload;
        handoff = new SolarTerrainHandoff(payload.slotOriginX(), payload.slotOriginZ());
        arrival.reset();
        // Shader recompilation can block setLevel for seconds. Start the work budget
        // after the destination position arrives, not when the payload is received.
        taskWindowEnd = Long.MAX_VALUE;
        // Remote player motion on the server may contain no vertical speed between move packets.
        Vec3 local = mc.player.getDeltaMovement();
        entryMotion = new Vec3(payload.velX(), payload.velY(), payload.velZ());
        if (local.y < 0 && !mc.player.onGround() && Math.abs(payload.velY()) < 0.001) {
            entryMotion = local;
        }
        displayIds = List.of();
        destinationPositioned = false;
        motionRestored = false;
        waitingForPositionTicks = 0;
        lightmapLevel = null;
        snapshotLevel = null;
        RenderTarget main = mc.getMainRenderTarget();
        if (lastWorldFrameLevel == source && lastWorldFramebuffer == main.frameBufferId) {
            // Covers command-assisted or unusually fast drops before a normal approach frame.
            prepareSnapshotTarget(main);
            captureWorldFrame(source, main);
        }
    }

    static boolean hasPendingTransfer() {
        return transfer != null;
    }

    public static boolean isDestinationHandoffActive(Minecraft mc) {
        return transfer != null && SolarSanctumManager.isInSolarSanctum(mc.level);
    }

    static boolean needsTransferBackdrop() {
        return snapshotLevel == null && !destinationTerrainRendered;
    }

    public static void onTickPre(ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.START) return;
        restoreMotion(Minecraft.getInstance());
    }

    private static void restoreMotion(Minecraft mc) {
        if (transfer != null && !motionRestored && isDestinationPositioned(mc)) {
            // The absolute vanilla position packet already installed yaw and pitch.
            mc.player.setDeltaMovement(entryMotion);
            motionRestored = true;
        }
    }

    public static void clientTick() {
        Minecraft mc = Minecraft.getInstance();
        tickPreview();
        if (transfer != null) {
            if (!isDestinationPositioned(mc)) {
                if (destinationPositioned || ++waitingForPositionTicks > 120) endHandoff();
            } else if (Math.abs(mc.player.getX() - transfer.slotOriginX()) > 112
                    || Math.abs(mc.player.getZ() - transfer.slotOriginZ()) > 112
                    || handoff.stalled()) {
                // An unrelated teleport, modified arena or replacement renderer must never
                // leave the live level hidden permanently. Match vanilla's 30s recovery window.
                endHandoff();
            }
        }
    }

    private static void endHandoff() {
        transfer = null;
        taskWindowEnd = 0;
        entryMotion = null;
        arrival.reset();
        handoff = null;
        displayIds = List.of();
        liveDisplays.clear();
        previewFrame = false;
        nativeFrame = false;
        destinationPositioned = false;
        motionRestored = false;
        waitingForPositionTicks = 0;
        lightmapLevel = null;
    }

    private static boolean isDestinationPositioned(Minecraft mc) {
        if (transfer == null || mc.player == null || mc.player.level() != mc.level || mc.getCameraEntity() != mc.player
                || !SolarSanctumManager.isInSolarSanctum(mc.level)) return false;
        if (!destinationPositioned) {
            // Respawn creates the camera player before the absolute position packet arrives.
            Vec3 pos = mc.player.position();
            destinationPositioned = Math.abs(pos.x - transfer.slotOriginX() - SolarSanctumManager.SHAFT_REL_X - 0.5) < 8.0
                    && Math.abs(pos.z - transfer.slotOriginZ() - SolarSanctumManager.SHAFT_REL_Z - 0.5) < 8.0
                    && Math.abs(pos.y - SolarSanctumManager.SHAFT_PORTAL_Y) < 24.0;
            if (destinationPositioned) taskWindowEnd = System.nanoTime() + 1_000_000_000L;
        }
        return destinationPositioned;
    }

    public static boolean deferSourceBuffers(Collection<VertexBuffer> buffers) {
        if (transfer == null) return false;
        Minecraft mc = Minecraft.getInstance();
        if (!isDestinationHandoffActive(mc) || mc.player == null || mc.player.level() == mc.level) return false;
        for (VertexBuffer buffer : buffers) retiredBuffers.addLast(buffer);
        return true;
    }

    private static void releaseSourceBuffers() {
        if (retiredBuffers.isEmpty()) return;
        long deadline = System.nanoTime() + 750_000L;
        do {
            for (int n = 0; n < 32 && !retiredBuffers.isEmpty(); n++) retiredBuffers.removeFirst().close();
        } while (!retiredBuffers.isEmpty() && System.nanoTime() < deadline);
    }

    public static boolean compileArrival(Camera camera) {
        if (handoff == null) return false;
        Minecraft mc = Minecraft.getInstance();
        if (!isDestinationPositioned(mc)) return false;
        Boolean ready = handoff.compile(mc, camera, previewData == null ? List.of() : previewData.surfaces, previewDisplays);
        if (ready == null) return false;
        compileHookRan = true;
        nativeFrame = ready && (previewData != null || meshTask == null);
        previewFrame = !ready && !arenaVbos.isEmpty() && !previewDisplays.isEmpty()
                && lightmapLevel == mc.level && GameRenderer.getRendertypeSolidShader() != null;
        return true;
    }

    public static boolean usePreviewTerrain() {
        if (!previewFrame) return false;
        drawListSuppressed = true;
        return true;
    }

    // 1.20.1 has no PlayerChunkSender. Yield between queued tasks during arrival,
    // without reordering packets or splitting the respawn from its absolute position.
    public static boolean drainArrivalTasks(Minecraft mc) {
        if (transfer == null && (mc.player == null || ACTIVE_PORTALS.isEmpty()
                || mc.player.getDeltaMovement().y >= 0 || !isNearPit(mc.player.position()))) return false;
        if (transfer != null && System.nanoTime() >= taskWindowEnd) return false;
        long deadline = System.nanoTime() + 3_000_000L;
        int completed = 0;
        while (mc.pollTask()) {
            if (++completed >= 4 && transfer != null && System.nanoTime() >= deadline
                    && isDestinationPositioned(mc)) break;
        }
        return true;
    }

    private static boolean replacementReady(Minecraft mc) {
        BlockPos camera = mc.gameRenderer.getMainCamera().getBlockPosition();
        int x = transfer.slotOriginX() + SolarSanctumManager.SHAFT_REL_X;
        int z = transfer.slotOriginZ() + SolarSanctumManager.SHAFT_REL_Z;
        int floor = SolarSanctumManager.ARENA_FLOOR_Y;
        // Check the landing and shaft rather than accepting an empty camera section.
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                cursor.set(x + dx * 16, floor - 1, z + dz * 16);
                if (mc.level.getChunkSource().getChunkNow(cursor.getX() >> 4, cursor.getZ() >> 4) == null
                        || !mc.level.getLightEngine().lightOnInSection(SectionPos.of(cursor))
                        || !mc.levelRenderer.isChunkCompiled(cursor)) return false;
            }
        }
        for (int y = floor; y < camera.getY(); y += 16) {
            if (!mc.levelRenderer.isChunkCompiled(cursor.set(x, y, z))) return false;
        }
        return true;
    }

    private static boolean visibleArenaReady(Minecraft mc) {
        BlockPos camera = mc.gameRenderer.getMainCamera().getBlockPosition();
        int floor = SolarSanctumManager.ARENA_FLOOR_Y;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        // Also cover the inner ring and walls in view. Do not wait for buried rock.
        if (previewData != null) {
            Frustum frustum = mc.levelRenderer.getFrustum();
            int radius = Math.min(4, mc.options.getEffectiveRenderDistance() - 1);
            for (BlockPos local : previewData.surfaces) {
                if (local.getY() < floor - 17 || local.getY() > camera.getY() + 16) continue;
                cursor.set(local.getX() + transfer.slotOriginX(), local.getY(), local.getZ() + transfer.slotOriginZ());
                if (Math.abs((cursor.getX() >> 4) - (camera.getX() >> 4)) > radius
                        || Math.abs((cursor.getZ() >> 4) - (camera.getZ() >> 4)) > radius) continue;
                if (!mc.levelRenderer.isChunkCompiled(cursor) && frustum != null && frustum.isVisible(
                        new AABB(cursor.getX(), cursor.getY(), cursor.getZ(),
                                cursor.getX() + 16, cursor.getY() + 16, cursor.getZ() + 16))) return false;
            }
        }
        return true;
    }

    private static boolean isNearPit(Vec3 pos) {
        for (BlockPos portal : ACTIVE_PORTALS) {
            double dx = pos.x - portal.getX() - 0.5;
            double dz = pos.z - portal.getZ() - 0.5;
            if (dx * dx + dz * dz <= 400.0 && pos.y <= portal.getY() + 8.0 && pos.y >= portal.getY() - 12.0) {
                return true;
            }
        }
        return false;
    }

    public static void onFramePre(RenderTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.START) return;
        renderedLevel = null;
        destinationTerrainRendered = false;
        previewFrame = false;
        nativeFrame = false;
        drawListSuppressed = false;
        compileHookRan = false;
        Minecraft mc = Minecraft.getInstance();
        restoreMotion(mc);
        releaseSourceBuffers();
        ensureArenaVbo();
        if (isDestinationHandoffActive(mc) && mc.player != null && mc.player.level() == mc.level
                && lightmapLevel != mc.level) {
            // GameRenderer will recompute the current dimension's vanilla lightmap below,
            // even if the respawn was processed after this frame's client ticks.
            ((LightTextureAccessor) mc.gameRenderer.lightTexture()).aetherreforged$markDirty(true);
            lightmapLevel = mc.level;
        }
        if (mc.level != null && !ACTIVE_PORTALS.isEmpty() && !SolarSanctumManager.isInSolarSanctum(mc.level)) {
            RenderTarget target = mc.getMainRenderTarget();
            if (!target.isStencilEnabled()) {
                // Enabling stencil reallocates the target. Do this before any world color or depth is drawn.
                target.enableStencil();
                if (Minecraft.useShaderTransparency() && mc.levelRenderer.getTranslucentTarget() != null) {
                    // MinecraftForge gives a new Fabulous chain the same depth/stencil format as the main target.
                    mc.levelRenderer.graphicsChanged();
                }
                target.bindWrite(true);
            }
        }
    }

    public static void onFramePost(RenderTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        boolean presented = destinationTerrainRendered && renderedLevel == mc.level && mc.level != null;
        // Commit only after AFTER_LEVEL and the GUI pass. Keep the same terrain source for
        // every layer of this frame, including translucent and Fabulous targets.
        if (presented && nativeFrame) endHandoff();
        // Other client mods may dismiss ReceivingLevelScreen before a world frame exists.
        // Keep coverage only until the first live preview and never cover an unrelated menu.
        if (mc.screen == null && isDestinationHandoffActive(mc) && snapshotLevel != null) {
            if (presented) snapshotLevel = null;
            else if (snapshot != null) blitColor(snapshot, main);
        }
        if (mc.screen instanceof SeamlessSolarTransferScreen) {
            lastWorldFrameLevel = null;
            lastWorldFramebuffer = -1;
            if (presented) {
                snapshotLevel = null;
                mc.setScreen(null);
            } else if (snapshotLevel != null && snapshot != null) {
                // Last source image is reused only while the first destination view is unavailable.
                blitColor(snapshot, main);
            }
            return;
        }

        lastWorldFrameLevel = renderedLevel;
        lastWorldFramebuffer = renderedLevel == null ? -1 : main.frameBufferId;
        if (transfer != null && renderedLevel != null && !SolarSanctumManager.isInSolarSanctum(renderedLevel)) {
            // The respawn packet can follow a frame later on a busy connection.
            prepareSnapshotTarget(main);
            captureWorldFrame(renderedLevel, main);
        }
        if (transfer == null && renderedLevel != null) {
            snapshotLevel = null;
            if (mc.player != null && !SolarSanctumManager.isInSolarSanctum(renderedLevel)
                    && isNearPit(mc.player.position())) {
                prepareSnapshotTarget(main);
            }
        }
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            renderedLevel = mc.level;
            if (isDestinationPositioned(mc)) {
                if (!compileHookRan) {
                    boolean cameraReady = mc.levelRenderer.isChunkCompiled(event.getCamera().getBlockPosition());
                    boolean coreReady = cameraReady && replacementReady(mc);
                    nativeFrame = arrival.advance(System.nanoTime(), coreReady && visibleArenaReady(mc), coreReady, cameraReady);
                    if (!nativeFrame) destinationTerrainRendered = renderCompletePreview(mc, event);
                }
                if (nativeFrame) destinationTerrainRendered = true;
            }
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) {
            if (previewFrame && drawListSuppressed && isDestinationPositioned(mc)) {
                destinationTerrainRendered = renderHandoffArena(
                        event.getCamera(), event.getPoseStack().last().pose(), event.getProjectionMatrix());
            }
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS && !ACTIVE_PORTALS.isEmpty()
                && !SolarSanctumManager.isInSolarSanctum(mc.level)) {
            renderSeeThroughPitPortals(mc, event.getCamera(), event.getPoseStack().last().pose(), event.getProjectionMatrix(),
                    event.getFrustum(), event.getPartialTick());
        }
    }

    // With Iris/Oculus, injecting preview vertices into a live shader pack's g-buffer
    // exposes half-built chunks and shadow passes. AFTER_LEVEL is after world compositing
    // but before the hand and HUD. Present a single, camera-tracked scene until ready.
    private static boolean renderCompletePreview(Minecraft mc, RenderLevelStageEvent event) {
        if (arenaVbos.isEmpty() || arenaLighting == null || GameRenderer.getRendertypeSolidShader() == null
                || readyMesh != null || previewDisplays.isEmpty()) return false;
        Camera camera = event.getCamera();
        Vec3 local = camera.getPosition().subtract(transfer.slotOriginX(), 0, transfer.slotOriginZ());
        var fog = arenaLighting.fog(mc, camera, local, event.getPartialTick());
        int lightmap = arenaLighting.lightmapId(mc, event.getPartialTick());
        var modelView = event.getPoseStack().last().pose();
        var translated = new Matrix4f(modelView).translate((float) -local.x, (float) -local.y, (float) -local.z);
        ShaderInstance previous = RenderSystem.getShader();
        float[] oldFog = RenderSystem.getShaderFogColor().clone();
        float oldStart = RenderSystem.getShaderFogStart();
        float oldEnd = RenderSystem.getShaderFogEnd();
        FogShape shape = RenderSystem.getShaderFogShape();
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        mc.getMainRenderTarget().bindWrite(true);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            GL30.glClearBufferfv(GL11.GL_COLOR, 0, stack.floats(fog.red(), fog.green(), fog.blue(), 1.0F));
            GL30.glClearBufferfv(GL11.GL_DEPTH, 0, stack.floats(1.0F));
            fog.apply();
            RenderSystem.setProjectionMatrix(event.getProjectionMatrix(), VertexSorting.DISTANCE_TO_ORIGIN);
            drawArenaTerrain(modelView, event.getProjectionMatrix(), local.scale(-1), lightmap, true);
            renderArenaDisplays(translated, 0, 0, false);
            return true;
        } finally {
            RenderSystem.setProjectionMatrix(projection, sorting);
            RenderSystem.setShaderFogColor(oldFog[0], oldFog[1], oldFog[2], oldFog[3]);
            RenderSystem.setShaderFogStart(oldStart);
            RenderSystem.setShaderFogEnd(oldEnd);
            RenderSystem.setShaderFogShape(shape);
            RenderSystem.setShader(() -> previous);
        }
    }

    private static boolean renderHandoffArena(Camera camera, Matrix4f baseModelView, Matrix4f projection) {
        Vec3 cam = camera.getPosition();
        if (arenaVbos.isEmpty() || GameRenderer.getRendertypeSolidShader() == null) return false;

        Vec3 arenaOffset = new Vec3(transfer.slotOriginX() - cam.x, -cam.y, transfer.slotOriginZ() - cam.z);
        Matrix4f mv = new Matrix4f(baseModelView).translate((float) arenaOffset.x, (float) arenaOffset.y, (float) arenaOffset.z);

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        drawArenaTerrain(baseModelView, projection, arenaOffset, RenderSystem.getShaderTexture(2), true);
        renderArenaDisplays(mv, transfer.slotOriginX(), transfer.slotOriginZ(), true);
        return true;
    }

    private static void renderSeeThroughPitPortals(Minecraft mc, Camera camera, Matrix4f baseModelView, Matrix4f projection,
                                                   Frustum frustum, float partialTick) {
        Vec3 cam = camera.getPosition();
        BlockPos nearest = null;
        double bestDistSq = 48.0 * 48.0;
        int radius = SolarSanctumManager.PIT_RADIUS;
        for (BlockPos p : ACTIVE_PORTALS) {
            if (!mc.level.isLoaded(p)) continue;
            double d2 = cam.distanceToSqr(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
            int bottom = p.getY() - SolarSanctumManager.PIT_DEPTH;
            if (d2 < bestDistSq && cam.y >= bottom
                    && frustum.isVisible(new AABB(p.getX() - radius, bottom, p.getZ() - radius,
                    p.getX() + radius + 1, p.getY() + 1, p.getZ() + radius + 1))) {
                bestDistSq = d2;
                nearest = p;
            }
        }
        if (nearest == null) {
            return;
        }

        if (arenaVbos.isEmpty() || arenaLighting == null) {
            return;
        }

        RenderTarget rt = mc.getMainRenderTarget();
        if (!rt.isStencilEnabled()) {
            return;
        }

        ShaderInstance posShader = GameRenderer.getPositionShader();
        ShaderInstance posColorShader = GameRenderer.getPositionColorShader();
        if (posShader == null || posColorShader == null || GameRenderer.getRendertypeSolidShader() == null) {
            return;
        }
        ShaderInstance previousShader = RenderSystem.getShader();

        double px = nearest.getX() + 0.5;
        double py = nearest.getY();
        double pz = nearest.getZ() + 0.5;
        Vec3 arenaCamera = cam.add(SolarSanctumManager.pitToArenaOffset(nearest));
        SolarArenaLighting.Fog fog = arenaLighting.fog(mc, camera, arenaCamera, partialTick);
        int lightmap = arenaLighting.lightmapId(mc, partialTick);

        // ---------------------------------------------------------------------
        // PASS 1: Write stencil = 1 ONLY on visible pixels of the pit opening!
        // Depth test stays ON so vault walls & pit rim cleanly occlude the portal.
        // ---------------------------------------------------------------------
        GL11.glEnable(GL11.GL_STENCIL_TEST);
        GL11.glStencilMask(0xFF);
        GL11.glClearStencil(0);
        GL11.glClear(GL11.GL_STENCIL_BUFFER_BIT);
        GL11.glStencilFunc(GL11.GL_ALWAYS, 1, 0xFF);
        GL11.glStencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_REPLACE);

        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();

        Matrix4f savedProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting savedSorting = RenderSystem.getVertexSorting();
        var mvStack = RenderSystem.getModelViewStack();
        mvStack.pushPose();
        mvStack.setIdentity();
        mvStack.mulPoseMatrix(baseModelView);
        mvStack.translate((float) (px - cam.x), (float) (py - cam.y), (float) (pz - cam.z));
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.setShader(() -> posShader);

        // Within reach of the camera's near plane, the pit interior covers rays that no
        // longer intersect the opening in front of the camera. Use the actual inner walls.
        BlockPos cameraBlock = camera.getBlockPosition();
        boolean crossing = cam.y - py <= 0.10 && SolarSanctumManager.isPitOpeningBlock(
                cameraBlock.getX() - nearest.getX(), cameraBlock.getZ() - nearest.getZ());
        drawPortalMaskGeometry(crossing);

        // ---------------------------------------------------------------------
        // PASS 2: Clear depth only inside the aperture, using destination fog for the background.
        // (Avoids glClear(GL_DEPTH_BUFFER_BIT), which ignores stencil and would break outside pixels!)
        // ---------------------------------------------------------------------
        GL11.glStencilMask(0x00);
        GL11.glStencilFunc(GL11.GL_EQUAL, 1, 0xFF);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(GL11.GL_ALWAYS);

        mvStack.setIdentity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().identity(), VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.setShader(() -> posColorShader);

        BufferBuilder clearBuf = Tesselator.getInstance().getBuilder();
        clearBuf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        clearBuf.vertex(-1.0F, -1.0F, 0.9999F).color(fog.red(), fog.green(), fog.blue(), 1.0F).endVertex();
        clearBuf.vertex(1.0F, -1.0F, 0.9999F).color(fog.red(), fog.green(), fog.blue(), 1.0F).endVertex();
        clearBuf.vertex(1.0F, 1.0F, 0.9999F).color(fog.red(), fog.green(), fog.blue(), 1.0F).endVertex();
        clearBuf.vertex(-1.0F, 1.0F, 0.9999F).color(fog.red(), fog.green(), fog.blue(), 1.0F).endVertex();
        BufferUploader.drawWithShader(clearBuf.end());

        mvStack.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(savedProj, savedSorting);

        // ---------------------------------------------------------------------
        // PASS 3: Render the REAL 3D Solar Sanctum Volcanic Dome + Chimney VBO
        // clipped strictly to stencil == 1 with EXACT 1:1 camera parallax!
        // Reverse the same translation the server uses for the player's dimension transfer.
        // ---------------------------------------------------------------------
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.enableCull();
        Matrix4f arenaMv = new Matrix4f(baseModelView).translate(
                (float) -arenaCamera.x, (float) -arenaCamera.y, (float) -arenaCamera.z);
        float[] previousFog = RenderSystem.getShaderFogColor().clone();
        float previousFogStart = RenderSystem.getShaderFogStart();
        float previousFogEnd = RenderSystem.getShaderFogEnd();
        FogShape previousFogShape = RenderSystem.getShaderFogShape();
        fog.apply();
        try {
            drawArenaTerrain(baseModelView, projection, arenaCamera.scale(-1.0), lightmap, false);
            renderArenaDisplays(arenaMv, 0, 0, false);
        } finally {
            RenderSystem.setShaderFogColor(previousFog[0], previousFog[1], previousFog[2], previousFog[3]);
            RenderSystem.setShaderFogStart(previousFogStart);
            RenderSystem.setShaderFogEnd(previousFogEnd);
            RenderSystem.setShaderFogShape(previousFogShape);
            RenderSystem.setShader(() -> previousShader);
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            GL11.glStencilMask(0xFF);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.enableCull();
        }
    }

    private static void drawArenaTerrain(Matrix4f modelView, Matrix4f projection, Vec3 offset,
                                         int lightmap, boolean includeShaftHeadroom) {
        Minecraft mc = Minecraft.getInstance();
        int previousAtlas = RenderSystem.getShaderTexture(0);
        int previousLightmap = RenderSystem.getShaderTexture(2);
        TextureAtlas atlas = mc.getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS);
        RenderSystem.setShaderTexture(0, atlas.getId());
        RenderSystem.setShaderTexture(2, lightmap);
        try {
            for (RenderType type : RenderType.chunkBufferLayers()) {
                ShaderInstance shader = terrainShader(type);
                if (shader == null) continue;
                // Keep all passes in the stencil target, including the transparent layer in Fabulous mode.
                if (type == RenderType.translucent() || type == RenderType.tripwire()) {
                    RenderSystem.enableBlend();
                    RenderSystem.defaultBlendFunc();
                } else {
                    RenderSystem.disableBlend();
                }
                atlas.setBlurMipmap(false, type != RenderType.cutout() && mc.options.mipmapLevels().get() > 0);
                try {
                    for (int unit = 0; unit < 12; unit++) shader.setSampler("Sampler" + unit, RenderSystem.getShaderTexture(unit));
                    if (shader.MODEL_VIEW_MATRIX != null) shader.MODEL_VIEW_MATRIX.set(modelView);
                    if (shader.PROJECTION_MATRIX != null) shader.PROJECTION_MATRIX.set(projection);
                    if (shader.COLOR_MODULATOR != null) shader.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
                    if (shader.FOG_START != null) shader.FOG_START.set(RenderSystem.getShaderFogStart());
                    if (shader.FOG_END != null) shader.FOG_END.set(RenderSystem.getShaderFogEnd());
                    if (shader.FOG_COLOR != null) shader.FOG_COLOR.set(RenderSystem.getShaderFogColor());
                    if (shader.FOG_SHAPE != null) shader.FOG_SHAPE.set(RenderSystem.getShaderFogShape().getIndex());
                    RenderSystem.setupShaderLights(shader);
                    // The chunk shader measures fog distance before it applies ModelViewMat.
                    if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set((float) offset.x, (float) offset.y, (float) offset.z);
                    shader.apply();
                    for (GpuBatch batch : arenaVbos) {
                        if (batch.type() != type || (batch.headroom() && !includeShaftHeadroom)) continue;
                        batch.buffer().bind();
                        batch.buffer().draw();
                    }
                } finally {
                    if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(0.0F, 0.0F, 0.0F);
                    shader.clear();
                    atlas.restoreLastBlurMipmap();
                }
            }
        } finally {
            VertexBuffer.unbind();
            RenderSystem.disableBlend();
            RenderSystem.setShaderTexture(0, previousAtlas);
            RenderSystem.setShaderTexture(2, previousLightmap);
        }
    }

    @Nullable
    private static ShaderInstance terrainShader(RenderType type) {
        if (type == RenderType.solid()) return GameRenderer.getRendertypeSolidShader();
        if (type == RenderType.cutoutMipped()) return GameRenderer.getRendertypeCutoutMippedShader();
        if (type == RenderType.cutout()) return GameRenderer.getRendertypeCutoutShader();
        if (type == RenderType.translucent()) return GameRenderer.getRendertypeTranslucentShader();
        if (type == RenderType.tripwire()) return GameRenderer.getRendertypeTripwireShader();
        return null;
    }

    private static void renderArenaDisplays(Matrix4f modelView, int originX, int originZ, boolean handoff) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || previewDisplays.isEmpty() || displayBuffer == null) return;
        if (handoff) {
            if (displayIds.size() != previewDisplays.size()) {
                displayIds = new ArrayList<>(previewDisplays.size());
                for (int i = 0; i < previewDisplays.size(); i++) {
                    displayIds.add(SolarSanctumArenaLoader.displayId(originX, originZ, i));
                }
            }
            liveDisplays.clear();
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (entity instanceof Display display && display.renderState() != null
                        && mc.levelRenderer.isChunkCompiled(display.blockPosition())) liveDisplays.add(entity.getUUID());
            }
        }
        var matrices = RenderSystem.getModelViewStack();
        matrices.pushPose();
        try {
            matrices.setIdentity();
            matrices.mulPoseMatrix(modelView);
            RenderSystem.applyModelViewMatrix();
            var poses = new PoseStack();
            var buffers = MultiBufferSource.immediate(displayBuffer);
            for (int index = 0; index < previewDisplays.size(); index++) {
                SolarArenaMesh.LitDisplay lit = previewDisplays.get(index);
                Display display = lit.entity();
                if (handoff && liveDisplays.contains(displayIds.get(index))) continue;
                poses.pushPose();
                poses.translate(display.getX(), display.getY(), display.getZ());
                mc.getEntityRenderDispatcher().getRenderer(display).render(display, display.getYRot(), 1.0F,
                        poses, buffers, lit.packedLight());
                poses.popPose();
            }
            buffers.endBatch();
        } finally {
            matrices.popPose();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void drawPortalMaskGeometry(boolean crossing) {
        int radius = SolarSanctumManager.PIT_RADIUS;
        // Draw the crossing mask just inside the solid walls and safety floor so its depth
        // test remains stable at the same block boundaries used by the source terrain.
        float inset = 0.002F;
        float floor = -SolarSanctumManager.PIT_DEPTH + inset;
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                if (!SolarSanctumManager.isPitOpeningBlock(dx, dz)) continue;
                drawPortalMaskSquare(bb, dx, 0.0F, dz);
                if (!crossing) continue;

                drawPortalMaskSquare(bb, dx, floor, dz);
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    int sx = side.getStepX();
                    int sz = side.getStepZ();
                    if (SolarSanctumManager.isPitOpeningBlock(dx + sx, dz + sz)) continue;

                    float x = dx + sx * (0.5F - inset);
                    float z = dz + sz * (0.5F - inset);
                    float edgeX = sz * 0.5F;
                    float edgeZ = sx * 0.5F;
                    bb.vertex(x - edgeX, 0.0F, z - edgeZ).endVertex();
                    bb.vertex(x - edgeX, floor, z - edgeZ).endVertex();
                    bb.vertex(x + edgeX, floor, z + edgeZ).endVertex();
                    bb.vertex(x + edgeX, 0.0F, z + edgeZ).endVertex();
                }
            }
        }
        BufferUploader.drawWithShader(bb.end());
    }

    private static void drawPortalMaskSquare(BufferBuilder bb, int x, float y, int z) {
        bb.vertex(x - 0.5F, y, z - 0.5F).endVertex();
        bb.vertex(x + 0.5F, y, z - 0.5F).endVertex();
        bb.vertex(x + 0.5F, y, z + 0.5F).endVertex();
        bb.vertex(x - 0.5F, y, z + 0.5F).endVertex();
    }

    private static void captureWorldFrame(ClientLevel source, RenderTarget main) {
        if (main.viewWidth <= 0 || main.viewHeight <= 0 || main.frameBufferId < 0) return;
        // The target is allocated on approach, with the frame kept on the GPU.
        if (snapshot == null || snapshot.viewWidth != main.viewWidth || snapshot.viewHeight != main.viewHeight) return;
        blitColor(main, snapshot);
        snapshotLevel = source;
    }

    private static void prepareSnapshotTarget(RenderTarget main) {
        if (main.viewWidth <= 0 || main.viewHeight <= 0 || main.frameBufferId < 0) return;
        if (snapshot == null || snapshot.viewWidth != main.viewWidth || snapshot.viewHeight != main.viewHeight) {
            int readFramebuffer = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            int drawFramebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            try {
                if (snapshot != null) snapshot.destroyBuffers();
                snapshot = new TextureTarget(main.viewWidth, main.viewHeight, false, Minecraft.ON_OSX);
            } finally {
                GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFramebuffer);
            }
        }
    }

    private static void blitColor(RenderTarget from, RenderTarget to) {
        int readFramebuffer = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int drawFramebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissorEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        try {
            if (scissorEnabled) GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.frameBufferId);
            GL30.glBlitFramebuffer(0, 0, from.viewWidth, from.viewHeight, 0, 0, to.viewWidth, to.viewHeight,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFramebuffer);
            if (scissorEnabled) GL11.glEnable(GL11.GL_SCISSOR_TEST);
        }
    }

    private static void tickPreview() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (transfer == null && !previewDisplays.isEmpty() && previewDisplays.get(0).entity().level() != mc.level) {
            previewDisplays = List.of();
        }
        // The actual preview is visible at 48 blocks. Start early, but don't build a second
        // world just because the far edge of the client's view distance loaded a portal.
        boolean wanted = transfer != null;
        if (!wanted && !SolarSanctumManager.isInSolarSanctum(mc.level)) {
            for (BlockPos pos : ACTIVE_PORTALS) {
                if (pos.distToCenterSqr(mc.player.position()) < 96 * 96) {
                    wanted = true;
                    break;
                }
            }
        }
        if (!wanted) {
            if (++idlePreviewTicks == 200) {
                invalidatePreview();
                if (snapshot != null && snapshotLevel == null) {
                    snapshot.destroyBuffers();
                    snapshot = null;
                }
                if (displayBuffer != null) {
                    
                    displayBuffer = null;
                }
            }
            return;
        }
        idlePreviewTicks = 0;

        DimensionType dimension = SolarArenaLighting.dimension(mc);
        Biome biome = SolarArenaLighting.biome(mc);
        var request = new MeshRequest(dimension, biome, mc.options.ambientOcclusion().get());
        if (!request.equals(meshRequest)) {
            resetPendingMesh();
            meshRequest = request;
            var renderer = mc.getBlockRenderer();
            meshTask = CompletableFuture.supplyAsync(() -> SolarArenaMesh.build(renderer, dimension, biome), MESH_WORKER);
        }
        if (previewDisplays.isEmpty() && previewData != null
                && (transfer != null || !SolarSanctumManager.isInSolarSanctum(mc.level))) {
            previewDisplays = previewData.createPreviewDisplays(mc.level);
            if (displayBuffer == null) displayBuffer = new BufferBuilder(16384);
        }
    }

    // Only the frame hook consumes prepared batches. The render pass never waits for a worker
    // or uploads data, and a partially uploaded mesh never replaces the last complete preview.
    private static void ensureArenaVbo() {
        if (meshTask != null && meshTask.isDone()) {
            try {
                readyMesh = meshTask.join();
                previewData = readyMesh;
            } catch (CompletionException ex) {
                AetherReforged.LOGGER.error("Failed to prepare Solar Sanctum portal mesh", ex.getCause());
            } finally {
                meshTask = null;
            }
        }
        if (readyMesh == null) return;

        long deadline = System.nanoTime() + UPLOAD_BUDGET_NANOS;
        try {
            do {
                SolarArenaMesh.Batch batch = readyMesh.batches.pollFirst();
                if (batch == null) break;
                uploadArenaBatch(batch);
            } while (System.nanoTime() < deadline);
            if (readyMesh.batches.isEmpty()) {
                arenaVbos.forEach(GpuBatch::close);
                arenaVbos = List.copyOf(uploads);
                uploads.clear();
                readyMesh.close();
                readyMesh = null;
                if (arenaLighting != null) arenaLighting.close();
                arenaLighting = new SolarArenaLighting(meshRequest.dimension(), meshRequest.biome());
            }
        } catch (RuntimeException ex) {
            AetherReforged.LOGGER.error("Failed to upload Solar Sanctum portal mesh", ex);
            MeshRequest failed = meshRequest;
            resetPendingMesh();
            meshRequest = failed;
        }
    }

    private static void uploadArenaBatch(SolarArenaMesh.Batch batch) {
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        try {
            buffer.bind();
            buffer.upload(batch.mesh());
            uploads.add(new GpuBatch(batch.type(), batch.headroom(), buffer));
        } catch (RuntimeException | Error ex) {
            buffer.close();
            throw ex;
        } finally {

            VertexBuffer.unbind();
        }
    }

    private static void resetPendingMesh() {
        if (meshTask != null) {
            meshTask.thenAccept(SolarArenaMesh.Prepared::close);
            meshTask = null;
        }
        if (readyMesh != null) {
            readyMesh.close();
            readyMesh = null;
        }
        uploads.forEach(GpuBatch::close);
        uploads.clear();
        meshRequest = null;
    }

    private record MeshRequest(DimensionType dimension, Biome biome, boolean smoothLighting) {}

    private record GpuBatch(RenderType type, boolean headroom, VertexBuffer buffer) implements AutoCloseable {
        @Override
        public void close() {
            buffer.close();
        }
    }
}

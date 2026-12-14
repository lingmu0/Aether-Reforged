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
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.mixin.client.LightTextureAccessor;
import net.xuwu.aetherreforged.network.ModNetworking;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumArenaLoader;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumPortalBlock;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import javax.annotation.Nullable;
import java.io.IOException;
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
    private static TextureTarget previewTarget;
    private static int terrainQuery;
    private static int apertureQuery;
    private static int pitProbes;
    private static PitFrame pitFrame;
    private static boolean queryPending;
    private static boolean verifiedPreview;
    private static int emptyFrames;
    private static ShaderInstance previewShader;
    private static ShaderInstance apertureShader;
    private static boolean shaderPack;
    private static boolean packWorldDrawn;
    private static boolean loggedPackPit;
    private static long transferStart;
    private static int liveFrames;

    // Use an independent block shader for the off-screen world. Oculus can replace
    // vanilla terrain programs with ones that require the active world's G-buffer.
    public static void registerShader(RegisterShadersEvent event) {
        previewShader = null;
        apertureShader = null;
        try {
            var file = ModList.get().getModFileById(AetherReforged.MOD_ID).getFile();
            var resources = new SolarPreviewResources(event.getResourceProvider(), file.findResource(""));
            event.registerShader(new ShaderInstance(resources, SolarPreviewResources.SHADER,
                    DefaultVertexFormat.BLOCK), shader -> {
                previewShader = shader;
                AetherReforged.LOGGER.info("Solar Sanctum: preview shader ready ({} resources from mod jar)", resources.recovered());
            });
            event.registerShader(new ShaderInstance(resources, SolarPreviewResources.APERTURE,
                    DefaultVertexFormat.POSITION), shader -> apertureShader = shader);
        } catch (IOException ex) {
            AetherReforged.LOGGER.warn("Solar Sanctum: preview shader registration incomplete", ex);
        }
    }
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
    private static Vec3 previousFeet;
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
        releasePreviewTarget();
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
        // Keep the warm frame and its in-flight query across the respawn.
        transferStart = System.nanoTime();
        liveFrames = 0;
        previousFeet = null;
        // Preserve the source tick's interpolation endpoint in destination space.
        // Reconstructing it from velocity can send the camera backwards on packet lag.
        for (BlockPos pit : ACTIVE_PORTALS) {
            if (pit.distToCenterSqr(mc.player.position()) > 144 || !isOpenPit(source, pit)) continue;
            previousFeet = new Vec3(mc.player.xo, mc.player.yo, mc.player.zo)
                    .add(SolarSanctumManager.pitToArenaOffset(pit)).add(payload.slotOriginX(), 0, payload.slotOriginZ());
            break;
        }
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
        RenderTarget main = mc.getMainRenderTarget();
        // Packet handling can run after a renderer has cleared the main framebuffer.
        // Prefer the completed pre-transfer image captured at the end of the last frame.
        if (snapshotLevel == source && snapshot != null && snapshot.viewWidth == main.viewWidth
                && snapshot.viewHeight == main.viewHeight) return;
        snapshotLevel = null;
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
            if (previousFeet != null && entryMotion.y < 0 && previousFeet.y >= mc.player.getY()
                    && previousFeet.distanceToSqr(mc.player.position()) <= 16.0) {
                mc.player.xo = previousFeet.x;
                mc.player.yo = previousFeet.y;
                mc.player.zo = previousFeet.z;
            }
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

    private static void releasePreviewTarget() {
        if (terrainQuery != 0) GL15.glDeleteQueries(terrainQuery);
        if (apertureQuery != 0) GL15.glDeleteQueries(apertureQuery);
        apertureQuery = 0;
        pitProbes = 0;
        pitFrame = null;
        if (previewTarget != null) {
            int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            int released = previewTarget.frameBufferId;
            previewTarget.destroyBuffers();
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read == released ? 0 : read);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw == released ? 0 : draw);
        }
        terrainQuery = 0;
        previewTarget = null;
        queryPending = false;
        verifiedPreview = false;
        emptyFrames = 0;
    }

    private static void endHandoff() {
        releasePreviewTarget();
        transfer = null;
        taskWindowEnd = 0;
        entryMotion = null;
        previousFeet = null;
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
        if (handoff == null || shaderPack) return false;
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
        // Require actual data and light even for off-screen columns. Only require
        // meshes for the visible shaft: Embeddium never builds some culled sections.
        Frustum frustum = mc.levelRenderer.getFrustum();
        int distance = mc.options.getEffectiveRenderDistance();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                cursor.set(x + dx * 16, floor - 1, z + dz * 16);
                if (mc.level.getChunkSource().getChunkNow(cursor.getX() >> 4, cursor.getZ() >> 4) == null
                        || !mc.level.getLightEngine().lightOnInSection(SectionPos.of(cursor))) return false;
            }
        }
        for (int sy = floor >> 4; sy <= camera.getY() >> 4; sy++) {
            if ((camera.getY() >> 4) - sy > distance) continue;
            int bottom = sy << 4;
            if (frustum != null && !frustum.isVisible(new AABB(x - 1, bottom, z - 1, x + 2, bottom + 16, z + 2))) continue;
            if (!mc.levelRenderer.isChunkCompiled(cursor.set(x, bottom, z))) return false;
        }
        return true;
    }

    private static SolarArrivalGate.Coverage arenaCoverage(Minecraft mc) {
        boolean compiled = true;
        BlockPos camera = mc.gameRenderer.getMainCamera().getBlockPosition();
        int floor = SolarSanctumManager.ARENA_FLOOR_Y;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        // Also cover the inner ring and walls in view. Do not wait for buried rock.
        if (previewData != null) {
            Frustum frustum = mc.levelRenderer.getFrustum();
            int radius = Math.max(1, mc.options.getEffectiveRenderDistance() - 1);
            // The replacement renderer owns its draw lists. Check all in-range arena
            // surfaces (including the landing ring) instead of only four columns out.
            if (verifiedPreview && (camera.getY() >> 4) - (floor >> 4) > radius + 1
                    && mc.player.getDeltaMovement().y < -0.01) return SolarArrivalGate.Coverage.MISSING;
            int shaftX = (transfer.slotOriginX() + SolarSanctumManager.SHAFT_REL_X) >> 4;
            int shaftZ = (transfer.slotOriginZ() + SolarSanctumManager.SHAFT_REL_Z) >> 4;
            for (BlockPos local : previewData.surfaces) {
                if (local.getY() < floor - 17 || local.getY() > camera.getY() + 16) continue;
                cursor.set(local.getX() + transfer.slotOriginX(), local.getY(), local.getZ() + transfer.slotOriginZ());
                if (!net.minecraft.server.level.ChunkMap.isChunkInRange(cursor.getX() >> 4, cursor.getZ() >> 4,
                        camera.getX() >> 4, camera.getZ() >> 4, radius)) continue;
                boolean landing = Math.abs((cursor.getY() >> 4) - (floor >> 4)) <= 1
                        && Math.abs((cursor.getX() >> 4) - shaftX) <= 3
                        && Math.abs((cursor.getZ() >> 4) - shaftZ) <= 3;
                boolean inView = frustum == null || frustum.isVisible(new AABB(cursor.getX(), cursor.getY(), cursor.getZ(),
                        cursor.getX() + 16, cursor.getY() + 16, cursor.getZ() + 16));
                if (!landing && !inView) continue;
                if (mc.level.getChunkSource().getChunkNow(cursor.getX() >> 4, cursor.getZ() >> 4) == null
                        || !mc.level.getLightEngine().lightOnInSection(SectionPos.of(cursor)))
                    return SolarArrivalGate.Coverage.MISSING;
                if (inView) compiled &= mc.levelRenderer.isChunkCompiled(cursor);
            }
        } else if (meshTask != null) {
            return SolarArrivalGate.Coverage.MISSING;
        }
        return compiled ? SolarArrivalGate.Coverage.COMPLETE : SolarArrivalGate.Coverage.OCCLUDED;
    }

    private static boolean isOpenPit(ClientLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        var state = level.getBlockState(pos);
        return state.getBlock() instanceof SolarSanctumPortalBlock && !state.getValue(SolarSanctumPortalBlock.SEALED);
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
        // A shader pack may be toggled without rejoining. Do not reuse a query
        // or framebuffer verified against the previous pipeline.
        boolean enabled = (transfer != null || !ACTIVE_PORTALS.isEmpty()) && SolarShaderBridge.enabled();
        if (shaderPack != enabled) {
            shaderPack = enabled;
            loggedPackPit = false;
            releasePreviewTarget();
        }
        renderedLevel = null;
        destinationTerrainRendered = false;
        previewFrame = false;
        nativeFrame = false;
        drawListSuppressed = false;
        compileHookRan = false;
        packWorldDrawn = false;
        pitFrame = null;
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
        if (!shaderPack && mc.level != null && !ACTIVE_PORTALS.isEmpty() && !SolarSanctumManager.isInSolarSanctum(mc.level)) {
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
        if (presented && nativeFrame) {
            AetherReforged.LOGGER.info("Solar Sanctum: terrain ready in {} ms, {} live preview frames",
                    (System.nanoTime() - transferStart) / 1_000_000L, liveFrames);
            endHandoff();
        }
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
                if (mc.screen == null && mc.player.getDeltaMovement().y < 0) captureWorldFrame(renderedLevel, main);
            }
        }
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        if (shaderPack) {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                // Some Sodium/Embeddium versions omit individual terrain layer events.
                if (!packWorldDrawn && (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS
                        || event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES
                        || event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES)) {
                    if (!SolarShaderBridge.shadowPass()) renderPackWorld(mc, event);
                }
                return;
            }
            if (SolarShaderBridge.shadowPass()) return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            renderedLevel = mc.level;
            if (shaderPack && pitFrame != null) finishPitSurface(mc);
            if (isDestinationPositioned(mc)) {
                if (!compileHookRan) {
                    boolean cameraReady = mc.levelRenderer.isChunkCompiled(event.getCamera().getBlockPosition());
                    boolean coreReady = cameraReady && replacementReady(mc);
                    // Embeddium bypasses compileArrival. Its camera section can be ready
                    // long before the floor. A failed probe must not bypass the draw gate.
                    long now = System.nanoTime();
                    var coverage = coreReady ? arenaCoverage(mc) : SolarArrivalGate.Coverage.MISSING;
                    nativeFrame = arrival.advance(now, coreReady, coverage,
                            mc.levelRenderer.hasRenderedAllChunks(), mc.levelRenderer.countRenderedChunks());
                    if (!nativeFrame && !shaderPack) {
                        Vec3 local = event.getCamera().getPosition().subtract(transfer.slotOriginX(), 0, transfer.slotOriginZ());
                        destinationTerrainRendered = renderCompletePreview(mc, event, local, PreviewPass.ARRIVAL);
                        if (destinationTerrainRendered && liveFrames++ == 0) {
                            AetherReforged.LOGGER.info("Solar Sanctum: live preview in {} ms at Y={}",
                                    (now - transferStart) / 1_000_000L, local.y);
                        }
                    }
                }
                if (nativeFrame) destinationTerrainRendered = true;
            } else if (!shaderPack && transfer == null && previewTarget == null && !ACTIVE_PORTALS.isEmpty()
                    && mc.player.getDeltaMovement().y < 0 && !SolarSanctumManager.isInSolarSanctum(mc.level)) {
                // Validate the actual arena buffers while the player crosses the opening.
                // Never substitute this probe for the source world's normal portal pass.
                Vec3 eye = event.getCamera().getPosition();
                for (BlockPos pit : ACTIVE_PORTALS) {
                    if (eye.y <= pit.getY() + 1 && eye.y >= pit.getY() - SolarSanctumManager.PIT_DEPTH
                            && SolarSanctumManager.isPitOpeningBlock((int) Math.floor(eye.x) - pit.getX(),
                                    (int) Math.floor(eye.z) - pit.getZ()) && isOpenPit(mc.level, pit)) {
                        renderCompletePreview(mc, event, eye.add(SolarSanctumManager.pitToArenaOffset(pit)), PreviewPass.PROBE);
                        break;
                    }
                }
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

    private enum PreviewPass { PROBE, ARRIVAL }

    // Like Immersive Portals' Iris path, render before deferred lighting and
    // composite. The arena is a mesh, so it needs no nested ClientLevel or
    // second pipeline. Iris selects the pack's terrain program and MRTs here.
    private static void renderPackWorld(Minecraft mc, RenderLevelStageEvent event) {
        if (arenaVbos.isEmpty() || arenaLighting == null) return;
        Camera camera = event.getCamera();
        Vec3 eye = camera.getPosition();
        boolean arriving = isDestinationPositioned(mc);
        BlockPos pit = null;
        if (!arriving) {
            if (ACTIVE_PORTALS.isEmpty() || SolarSanctumManager.isInSolarSanctum(mc.level)) return;
            pit = nearestPit(mc, eye, event.getFrustum());
            if (pit == null || apertureShader == null) return;
        }
        RenderTarget main = mc.getMainRenderTarget();
        if (main.viewWidth <= 0 || main.viewHeight <= 0 || main.getDepthTextureId() <= 0) return;
        Matrix4f view = new Matrix4f(event.getPoseStack().last().pose());
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        // Some replacement renderers dispatch a stage with an empty pose.
        var look = camera.getLookVector();
        float alignment = -(view.m02() * look.x() + view.m12() * look.y() + view.m22() * look.z());
        if (!view.isFinite() || alignment < 0.995F
                || view.m30() * view.m30() + view.m31() * view.m31() + view.m32() * view.m32() > 4) {
            view.rotationX((float) Math.toRadians(camera.getXRot()))
                    .rotateY((float) Math.toRadians(camera.getYRot() + 180.0F));
        }
        if (!projection.isFinite() || projection.m23() == 0) projection.set(event.getProjectionMatrix());
        if (!projection.isFinite() || projection.m23() == 0) return;
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean depthWrite = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        int tex0 = RenderSystem.getShaderTexture(0);
        int tex1 = RenderSystem.getShaderTexture(1);
        int tex2 = RenderSystem.getShaderTexture(2);
        ShaderInstance previous = RenderSystem.getShader();
        try {
            // Iris gates the terrain overrides on both isRenderingWorld and
            // isMainBound. A chunk renderer may have left its own target bound.
            main.bindWrite(false);
            ShaderInstance solid = GameRenderer.getRendertypeSolidShader();
            if (solid == null || solid.getClass() == ShaderInstance.class) return;
            if (tex2 <= 0) mc.gameRenderer.lightTexture().turnOnLightLayer();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            if (arriving) {
                // Native opaque fragments win depth ties as chunks become ready.
                destinationTerrainRendered = renderHandoffArena(camera, view, projection);
                if (destinationTerrainRendered && liveFrames++ == 0) {
                    AetherReforged.LOGGER.info("Solar Sanctum: shaded arrival in {} ms, {} at {}",
                            (System.nanoTime() - transferStart) / 1_000_000L, solid.getClass().getName(), event.getStage());
                }
            } else {
                renderShaderPit(mc, camera, pit, view, projection, event.getPartialTick());
                if (!loggedPackPit) {
                    loggedPackPit = true;
                    AetherReforged.LOGGER.info("Solar Sanctum: shaded pit via {} at {}", solid.getClass().getName(), event.getStage());
                }
            }
            packWorldDrawn = true;
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
            RenderSystem.setShaderTexture(0, tex0);
            RenderSystem.setShaderTexture(1, tex1);
            RenderSystem.setShaderTexture(2, tex2);
            RenderSystem.setShader(() -> previous);
            RenderSystem.depthFunc(depthFunc);
            RenderSystem.depthMask(depthWrite);
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
        }
    }

    // Keep the portal scene separate from the source depth. Iris and Oculus can
    // bind a different depth attachment for each terrain program. Sampling the
    // main depth as a mask and modifying it before those draws is unreliable.
    private static void renderShaderPit(Minecraft mc, Camera camera, BlockPos pit, Matrix4f view,
                                        Matrix4f projection, float partialTick) {
        RenderTarget main = mc.getMainRenderTarget();
        if (previewTarget == null || previewTarget.viewWidth != main.viewWidth || previewTarget.viewHeight != main.viewHeight) {
            releasePreviewTarget();
            previewTarget = new TextureTarget(main.viewWidth, main.viewHeight, true, Minecraft.ON_OSX);
            terrainQuery = GL15.glGenQueries();
            apertureQuery = GL15.glGenQueries();
            main.bindWrite(true);
        }
        Vec3 eye = camera.getPosition();
        Vec3 local = eye.add(SolarSanctumManager.pitToArenaOffset(pit));
        var fog = arenaLighting.fog(mc, camera, local, partialTick);
        boolean lookingDown = camera.getXRot() > 45 && eye.distanceToSqr(Vec3.atCenterOf(pit)) < 144;
        if (queryPending && GL15.glGetQueryObjecti(terrainQuery, GL15.GL_QUERY_RESULT_AVAILABLE) != 0
                && GL15.glGetQueryObjecti(apertureQuery, GL15.GL_QUERY_RESULT_AVAILABLE) != 0) {
            int samples = GL15.glGetQueryObjecti(terrainQuery, GL15.GL_QUERY_RESULT);
            int visible = GL15.glGetQueryObjecti(apertureQuery, GL15.GL_QUERY_RESULT);
            queryPending = false;
            if (++pitProbes == 1 || (visible > 0 && samples > 0)) {
                AetherReforged.LOGGER.info("Solar Sanctum: pit terrain={} visible={} at Y={}, fallback={}",
                        samples, visible, local.y, emptyFrames >= 2);
                verifiedPreview = samples > 0 && visible > 0;
            }
            if (visible == 0 && pitProbes == 15) {
                AetherReforged.LOGGER.warn("Solar Sanctum: no pit pixels in terrain pass, checking final depth");
            }
            if (samples == 0 && ++emptyFrames == 2) {
                AetherReforged.LOGGER.warn("Solar Sanctum: pack terrain empty, using dedicated arena shader");
            }
        }

        // Render the pack's terrain program into our own color and depth. Keep
        // Iris in world mode when resolving each shader, redirecting only the
        // draw framebuffer after apply() has set all its uniforms and textures.
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previewTarget.frameBufferId);
        try (var mem = org.lwjgl.system.MemoryStack.stackPush()) {
            GL30.glClearBufferfv(GL11.GL_COLOR, 0, mem.floats(fog.red(), fog.green(), fog.blue(), 1));
            GL30.glClearBufferfv(GL11.GL_DEPTH, 0, mem.floats(1));
        }
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        boolean probe = lookingDown && !queryPending && !verifiedPreview && pitProbes < 60
                && GL15.glGetQueryi(GL15.GL_SAMPLES_PASSED, GL15.GL_CURRENT_QUERY) == 0;
        if (probe) GL15.glBeginQuery(GL15.GL_SAMPLES_PASSED, terrainQuery);
        int worldTarget;
        try {
            worldTarget = drawArenaTerrain(view, projection, local.scale(-1), RenderSystem.getShaderTexture(2), false, previewTarget);
            if (emptyFrames >= 2 && previewShader != null) {
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previewTarget.frameBufferId);
                var mv = new Matrix4f(view).translate((float) -local.x, (float) -local.y, (float) -local.z);
                drawIsolatedTerrain(mv, projection, arenaLighting.lightmapId(mc, partialTick), fog, false);
            }
        } finally {
            if (probe) GL15.glEndQuery(GL15.GL_SAMPLES_PASSED);
        }

        // Depth-test the actual portal polygon against the live opaque world.
        // The safety floor lies six blocks behind it. No depth readback, stencil
        // attachment or screen-wide rewrite of the player's world is needed.
        Matrix4f portal = new Matrix4f(view).translate((float) (pit.getX() + 0.5 - eye.x),
                (float) (pit.getY() - eye.y), (float) (pit.getZ() + 0.5 - eye.z));
        BlockPos block = camera.getBlockPosition();
        boolean crossing = eye.y <= pit.getY() + 0.1 && SolarSanctumManager.isPitOpeningBlock(
                block.getX() - pit.getX(), block.getZ() - pit.getZ());
        pitFrame = new PitFrame(pit, portal, projection, crossing);
        if (probe) GL15.glBeginQuery(GL15.GL_SAMPLES_PASSED, apertureQuery);
        try {
            if (worldTarget > 0) drawPitSurface(pitFrame, worldTarget, false);
        } finally {
            if (probe) {
                GL15.glEndQuery(GL15.GL_SAMPLES_PASSED);
                queryPending = true;
            }
        }
    }

    private record PitFrame(BlockPos pit, Matrix4f view, Matrix4f projection, boolean crossing) {}

    // Some packs composite against a separate depth buffer. A second, slightly
    // recessed surface fails the depth test wherever the first one survived.
    private static void finishPitSurface(Minecraft mc) {
        if (pitFrame == null || previewTarget == null || !isOpenPit(mc.level, pitFrame.pit())) return;
        RenderTarget main = mc.getMainRenderTarget();
        if (main.viewWidth != previewTarget.viewWidth || main.viewHeight != previewTarget.viewHeight) return;
        drawPitSurface(pitFrame, main.frameBufferId, true);
    }

    private static void drawPitSurface(PitFrame frame, int target, boolean recessed) {
        boolean offset = recessed && GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);
        float factor = offset ? GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_FACTOR) : 0;
        float units = offset ? GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_UNITS) : 0;
        int previousDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int texture = RenderSystem.getShaderTexture(0);
        ShaderInstance previous = RenderSystem.getShader();
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean write = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int func = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        var stack = RenderSystem.getModelViewStack();
        stack.pushPose();
        try (var mem = org.lwjgl.system.MemoryStack.stackPush()) {
            stack.setIdentity();
            stack.mulPoseMatrix(frame.view());
            // Bias only depth. Translating the quad moves its silhouette at
            // oblique angles and lets the fallback bleed past the rim.
            if (recessed) {
                RenderSystem.enablePolygonOffset();
                RenderSystem.polygonOffset(0.0F, 4.0F);
            }
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(frame.projection(), VertexSorting.DISTANCE_TO_ORIGIN);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(!recessed);
            RenderSystem.depthFunc(recessed ? GL11.GL_LESS : GL11.GL_LEQUAL);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            RenderSystem.setShader(() -> apertureShader);
            RenderSystem.setShaderTexture(0, previewTarget.getColorTextureId());
            // The preview only supplies color. Do not overwrite the pack's
            // normal, material or velocity attachments with undefined outputs.
            int count = recessed ? 1 : GL11.glGetInteger(GL20.GL_MAX_DRAW_BUFFERS);
            var buffers = mem.mallocInt(count);
            for (int i = 0; i < count; i++) buffers.put(i, GL11.glGetInteger(GL20.GL_DRAW_BUFFER0 + i));
            if (!recessed) GL11.glDrawBuffer(buffers.get(0));
            try {
                drawPortalMaskGeometry(frame.crossing());
            } finally {
                if (!recessed) {
                    GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target);
                    GL20.glDrawBuffers(buffers);
                }
            }
        } finally {
            if (recessed) {
                RenderSystem.polygonOffset(factor, units);
                if (!offset) RenderSystem.disablePolygonOffset();
            }
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previousDraw);
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setShader(() -> previous);
            stack.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, sorting);
            RenderSystem.depthMask(write);
            RenderSystem.depthFunc(func);
            if (!depth) RenderSystem.disableDepthTest();
            if (cull) RenderSystem.enableCull();
            if (blend) RenderSystem.enableBlend();
        }
    }

    // Non-pack fallback for chunk renderers that bypass the vanilla compile hook.
    private static boolean renderCompletePreview(Minecraft mc, RenderLevelStageEvent event, Vec3 local, PreviewPass pass) {
        if (arenaVbos.isEmpty() || arenaLighting == null
                || (previewShader == null && GameRenderer.getRendertypeSolidShader() == null)) return false;
        RenderTarget main = mc.getMainRenderTarget();
        if (main.viewWidth <= 0 || main.viewHeight <= 0 || main.frameBufferId < 0) return false;
        if (previewTarget == null || previewTarget.viewWidth != main.viewWidth || previewTarget.viewHeight != main.viewHeight) {
            releasePreviewTarget();
            previewTarget = new TextureTarget(main.viewWidth, main.viewHeight, true, Minecraft.ON_OSX);
            terrainQuery = GL15.glGenQueries();
            main.bindWrite(true);
        }

        // Qualify this mesh once, asynchronously. A slow query must not throttle
        // every subsequent camera update or replay the last frame indefinitely.
        if (queryPending) {
            if (GL15.glGetQueryObjecti(terrainQuery, GL15.GL_QUERY_RESULT_AVAILABLE) == 0) return false;
            queryPending = false;
            int samples = GL15.glGetQueryObjecti(terrainQuery, GL15.GL_QUERY_RESULT);
            verifiedPreview = SolarArrivalGate.hasTerrain(samples, main.viewWidth, main.viewHeight);
            if (!verifiedPreview && ++emptyFrames == 1) {
                AetherReforged.LOGGER.info("Solar Sanctum: incomplete probe ({} samples, {} batches, Y={}, standalone={})",
                        samples, arenaVbos.size(), local.y, previewShader != null);
            }
        }
        if (!verifiedPreview && GL15.glGetQueryi(GL15.GL_SAMPLES_PASSED, GL15.GL_CURRENT_QUERY) != 0) return false;

        Camera camera = event.getCamera();
        var fog = arenaLighting.fog(mc, camera, local, event.getPartialTick());
        int lightmap = arenaLighting.lightmapId(mc, event.getPartialTick());
        // Replacement pipelines can leave a screen-space matrix or a translated
        // pose at AFTER_LEVEL. Reconstruct just the view rotation for arena-local vertices.
        var modelView = new Matrix4f().rotationX((float) Math.toRadians(camera.getXRot()))
                .rotateY((float) Math.toRadians(camera.getYRot() + 180.0F));
        var arenaProjection = new Matrix4f().perspective(
                (float) Math.toRadians(mc.options.fov().get()), (float) main.viewWidth / main.viewHeight,
                0.05F, Math.max(384.0F, mc.gameRenderer.getRenderDistance() * 4.0F));
        var translated = new Matrix4f(modelView).translate((float) -local.x, (float) -local.y, (float) -local.z);
        ShaderInstance previous = RenderSystem.getShader();
        float[] oldFog = RenderSystem.getShaderFogColor().clone();
        float oldStart = RenderSystem.getShaderFogStart();
        float oldEnd = RenderSystem.getShaderFogEnd();
        FogShape shape = RenderSystem.getShaderFogShape();
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        boolean stencil = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        if (stencil) GL11.glDisable(GL11.GL_STENCIL_TEST);
        if (scissor) GL11.glDisable(GL11.GL_SCISSOR_TEST);
        previewTarget.bindWrite(true);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, previewTarget.frameBufferId);
        GL11.glViewport(0, 0, previewTarget.viewWidth, previewTarget.viewHeight);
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
            RenderSystem.setProjectionMatrix(arenaProjection, VertexSorting.DISTANCE_TO_ORIGIN);
            if (!verifiedPreview) GL15.glBeginQuery(GL15.GL_SAMPLES_PASSED, terrainQuery);
            try {
                if (previewShader != null) drawIsolatedTerrain(translated, arenaProjection, lightmap, fog, true);
                else drawArenaTerrain(modelView, arenaProjection, local.scale(-1), lightmap, true);
            } finally {
                if (!verifiedPreview) {
                    GL15.glEndQuery(GL15.GL_SAMPLES_PASSED);
                    queryPending = true;
                }
            }
            if (pass == PreviewPass.PROBE || !verifiedPreview) return false;
            renderArenaDisplays(translated, 0, 0, false);
            blitColor(previewTarget, main);
            return true;
        } finally {
            main.bindWrite(true);
            if (stencil) GL11.glEnable(GL11.GL_STENCIL_TEST);
            if (scissor) GL11.glEnable(GL11.GL_SCISSOR_TEST);
            RenderSystem.setProjectionMatrix(projection, sorting);
            RenderSystem.setShaderFogColor(oldFog[0], oldFog[1], oldFog[2], oldFog[3]);
            RenderSystem.setShaderFogStart(oldStart);
            RenderSystem.setShaderFogEnd(oldEnd);
            RenderSystem.setShaderFogShape(shape);
            RenderSystem.setShader(() -> previous);
        }
    }

    private static void drawIsolatedTerrain(Matrix4f view, Matrix4f projection, int lightmap,
                                            SolarArenaLighting.Fog fog, boolean includeHeadroom) {
        TextureAtlas atlas = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS);
        // Use the registered program directly for this pass. Do not depend on
        // another renderer's cached active program, texture units or chunk uniforms.
        int program = previewShader.getId();
        int previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        int oldAtlas = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, atlas.getId());
        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        int oldLight = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, lightmap);
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            GL20.glUseProgram(program);
            GL20.glUniform1i(GL20.glGetUniformLocation(program, "Sampler0"), 0);
            GL20.glUniform1i(GL20.glGetUniformLocation(program, "Sampler2"), 2);
            var matrix = stack.mallocFloat(16);
            GL20.glUniformMatrix4fv(GL20.glGetUniformLocation(program, "ModelViewMat"), false, view.get(matrix));
            GL20.glUniformMatrix4fv(GL20.glGetUniformLocation(program, "ProjMat"), false, projection.get(matrix));
            GL20.glUniform1f(GL20.glGetUniformLocation(program, "FogStart"), fog.start());
            GL20.glUniform1f(GL20.glGetUniformLocation(program, "FogEnd"), fog.end());
            GL20.glUniform4f(GL20.glGetUniformLocation(program, "FogColor"), fog.red(), fog.green(), fog.blue(), 1);
            for (int pass = 0; pass < 2; pass++) {
                if (pass == 1) {
                    RenderSystem.enableBlend();
                    RenderSystem.defaultBlendFunc();
                }
                for (GpuBatch batch : arenaVbos) {
                    boolean translucent = batch.type() == RenderType.translucent() || batch.type() == RenderType.tripwire();
                    if (translucent != (pass == 1) || (!includeHeadroom && batch.headroom())) continue;
                    batch.buffer().bind();
                    batch.buffer().draw();
                }
            }
        } finally {
            VertexBuffer.unbind();
            RenderSystem.disableBlend();
            GL20.glUseProgram(previous);
            GL13.glActiveTexture(GL13.GL_TEXTURE2);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, oldLight);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, oldAtlas);
            GL13.glActiveTexture(active);
        }
    }

    private static boolean renderHandoffArena(Camera camera, Matrix4f baseModelView, Matrix4f projection) {
        Vec3 cam = camera.getPosition();
        if (arenaVbos.isEmpty() || GameRenderer.getRendertypeSolidShader() == null) return false;

        Vec3 arenaOffset = new Vec3(transfer.slotOriginX() - cam.x, -cam.y, transfer.slotOriginZ() - cam.z);
        Matrix4f mv = new Matrix4f(baseModelView).translate((float) arenaOffset.x, (float) arenaOffset.y, (float) arenaOffset.z);

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(shaderPack ? GL11.GL_LESS : GL11.GL_LEQUAL);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        drawArenaTerrain(baseModelView, projection, arenaOffset, RenderSystem.getShaderTexture(2), true);
        renderArenaDisplays(mv, transfer.slotOriginX(), transfer.slotOriginZ(), true);
        return true;
    }

    @Nullable
    private static BlockPos nearestPit(Minecraft mc, Vec3 cam, @Nullable Frustum frustum) {
        BlockPos nearest = null;
        double bestDistSq = 48.0 * 48.0;
        int radius = SolarSanctumManager.PIT_RADIUS;
        for (BlockPos p : ACTIVE_PORTALS) {
            if (!isOpenPit(mc.level, p)) continue;
            double d2 = cam.distanceToSqr(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
            int bottom = p.getY() - SolarSanctumManager.PIT_DEPTH;
            if (d2 < bestDistSq && cam.y >= bottom
                    && (frustum == null || frustum.isVisible(new AABB(p.getX() - radius, bottom, p.getZ() - radius,
                    p.getX() + radius + 1, p.getY() + 1, p.getZ() + radius + 1)))) {
                bestDistSq = d2;
                nearest = p;
            }
        }
        return nearest;
    }

    private static void renderSeeThroughPitPortals(Minecraft mc, Camera camera, Matrix4f baseModelView, Matrix4f projection,
                                                   Frustum frustum, float partialTick) {
        Vec3 cam = camera.getPosition();
        BlockPos nearest = nearestPit(mc, cam, frustum);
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
        drawArenaTerrain(modelView, projection, offset, lightmap, includeShaftHeadroom, null);
    }

    private static int drawArenaTerrain(Matrix4f modelView, Matrix4f projection, Vec3 offset,
                                        int lightmap, boolean includeShaftHeadroom, @Nullable RenderTarget offscreen) {
        int worldTarget = -1;
        Minecraft mc = Minecraft.getInstance();
        int previousAtlas = RenderSystem.getShaderTexture(0);
        int previousLightmap = RenderSystem.getShaderTexture(2);
        TextureAtlas atlas = mc.getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS);
        RenderSystem.setShaderTexture(0, atlas.getId());
        RenderSystem.setShaderTexture(2, lightmap);
        try {
            for (RenderType type : RenderType.chunkBufferLayers()) {
                // Only opaque and cutout surfaces belong in the pre-translucent pack pass.
                if (shaderPack && (type == RenderType.translucent() || type == RenderType.tripwire())) continue;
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
                    if (shader.MODEL_VIEW_MATRIX != null) shader.MODEL_VIEW_MATRIX.set(
                            shader.CHUNK_OFFSET != null ? modelView : new Matrix4f(modelView)
                                    .translate((float) offset.x, (float) offset.y, (float) offset.z));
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
                    if (offscreen != null) {
                        int bound = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
                        if (type == RenderType.solid() && bound != offscreen.frameBufferId) worldTarget = bound;
                        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, offscreen.frameBufferId);
                    }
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
        return worldTarget;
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
                snapshotLevel = null;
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
                if (!isOpenPit(mc.level, pos)) continue;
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
        var request = new MeshRequest(dimension, biome, mc.options.ambientOcclusion().get(), SolarShaderBridge.enabled());
        if (!request.equals(meshRequest)) {
            resetPendingMesh();
            meshRequest = request;
            var renderer = mc.getBlockRenderer();
            var materials = request.extendedTerrain() ? SolarShaderBridge.materials() : null;
            meshTask = CompletableFuture.supplyAsync(
                    () -> SolarArenaMesh.build(renderer, dimension, biome, materials), MESH_WORKER);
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
                releasePreviewTarget();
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

    private record MeshRequest(DimensionType dimension, Biome biome, boolean smoothLighting, boolean extendedTerrain) {}

    private record GpuBatch(RenderType type, boolean headroom, VertexBuffer buffer) implements AutoCloseable {
        @Override
        public void close() {
            buffer.close();
        }
    }
}

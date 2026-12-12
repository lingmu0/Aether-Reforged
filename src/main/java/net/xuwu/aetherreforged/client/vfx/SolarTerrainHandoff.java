package net.xuwu.aetherreforged.client.vfx;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.CompiledSection;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.xuwu.aetherreforged.mixin.client.LevelRendererAccessor;
import net.xuwu.aetherreforged.mixin.client.SectionRenderDispatcherAccessor;
import net.xuwu.aetherreforged.mixin.client.ViewAreaAccessor;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager;

import javax.annotation.Nullable;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** A single pit arrival. Runs between vanilla's light/visibility update and the first terrain draw. */
final class SolarTerrainHandoff {
    private static final int FLOOR = SolarSanctumManager.ARENA_FLOOR_Y >> 4;
    private static final int SHAFT_TOP = (SolarSanctumManager.SHAFT_PORTAL_Y + 3) >> 4;
    private static final int MAX_NEW_SECTIONS = 12;
    private static final int MAX_BACKLOG = 40;
    private static final long UPLOAD_NANOS = 1_000_000L;
    private static final long SCHEDULE_NANOS = 1_500_000L;

    private final int originX;
    private final int originZ;
    private final int shaftX;
    private final int shaftZ;
    private final AABB landing;
    private final Map<RenderSection, CompiledSection> rebuilding = new IdentityHashMap<>();
    private final LongSet surfaces = new LongOpenHashSet();
    private List<BlockPos> template = List.of();
    private List<SectionPos> expected = List.of();
    private ViewArea previousArea;
    private LongSet previousVisible = new LongOpenHashSet();
    private LongSet currentVisible = new LongOpenHashSet();
    private final LongSet published = new LongOpenHashSet();
    private int ticksWithoutProgress;
    private int stableFrames;

    SolarTerrainHandoff(int originX, int originZ) {
        this.originX = originX;
        this.originZ = originZ;
        shaftX = (originX + SolarSanctumManager.SHAFT_REL_X) >> 4;
        shaftZ = (originZ + SolarSanctumManager.SHAFT_REL_Z) >> 4;
        landing = new AABB(new BlockPos(originX + SolarSanctumManager.SHAFT_REL_X,
                SolarSanctumManager.ARENA_FLOOR_Y - 1, originZ + SolarSanctumManager.SHAFT_REL_Z));
    }

    boolean stalled() {
        // A stalled replacement renderer or a structurally changed arena needs a way out.
        // A slow client that is still publishing new sections has no fixed cut-off.
        return ++ticksWithoutProgress > 600;
    }

    /** Null means a replacement renderer owns this view. Leave its compile path intact. */
    @Nullable
    Boolean compile(Minecraft mc, Camera camera, List<BlockPos> surfaceOrigins, List<SolarArenaMesh.LitDisplay> displays) {
        LevelRendererAccessor renderer = (LevelRendererAccessor) mc.levelRenderer;
        ViewArea area = renderer.aetherreforged$getViewArea();
        SectionRenderDispatcher dispatcher = mc.levelRenderer.getSectionRenderDispatcher();
        if (area == null || dispatcher == null || area.sections == null || area.sections.length == 0) return null;
        if (area != previousArea) {
            previousArea = area;
            rebuilding.clear();
            previousVisible.clear();
            published.clear();
            stableFrames = 0;
        }
        if (surfaceOrigins != template) {
            template = surfaceOrigins;
            surfaces.clear();
            expected = template.stream().map(pos -> SectionPos.of(pos.offset(originX, 0, originZ))).toList();
            for (SectionPos section : expected) surfaces.add(section.asLong());
            stableFrames = 0;
        }

        // The dispatcher publishes a CompiledSection only after all its upload futures finish.
        // Preserve queue order and let unconsumed tasks keep their original buffers and futures.
        var uploads = ((SectionRenderDispatcherAccessor) dispatcher).aetherreforged$getUploads();
        long deadline = System.nanoTime() + UPLOAD_NANOS;
        for (int n = 0; n < 24; n++) {
            Runnable task = uploads.poll();
            if (task == null) break;
            task.run();
            if (System.nanoTime() >= deadline) break;
        }

        var visible = renderer.aetherreforged$getVisibleSections();
        var frame = new Frame(mc.level, area, dispatcher, mc.player.chunkPosition());
        SectionPos eye = SectionPos.of(camera.getBlockPosition());
        boolean ready = frame.check(eye);
        // Cover the whole shaft and floor, including empty intervening sections needed for
        // occlusion propagation. Sampling the camera's height band misses the floor by ~8 sections.
        for (int x = shaftX - 1; x <= shaftX + 1; x++) {
            for (int z = shaftZ - 1; z <= shaftZ + 1; z++) {
                if (!frame.inRange(x, z)) continue;
                for (int y = SHAFT_TOP; y >= FLOOR - 1; y--) {
                    ready &= frame.check(SectionPos.of(x, y, z));
                    if (frame.full()) return waiting();
                }
            }
        }

        // The graph grows as sections compile. Service its frontier even if it contains only air.
        boolean drawn = false;
        currentVisible.clear();
        for (RenderSection section : visible) {
            SectionPos pos = SectionPos.of(section.getOrigin());
            if (!frame.inRange(pos.x(), pos.z())) continue;
            currentVisible.add(pos.asLong());
            ready &= frame.check(section, pos);
            drawn |= !section.getCompiled().hasNoRenderableLayers();
            if (frame.full()) return waiting();
        }

        // Independently request the actual snapshot surfaces in view. The graph may not yet
        // know about an entire wall or the chamber below the currently compiled shaft.
        int distance = area.getViewDistance();
        var frustum = mc.levelRenderer.getFrustum();
        // A compiled floor in the grid is insufficient when the active occlusion graph
        // has not propagated through the shaft to put that floor in the draw list yet.
        if (eye.y() > FLOOR && Math.abs(eye.x() - shaftX) <= 1 && Math.abs(eye.z() - shaftZ) <= 1
                && frustum.isVisible(landing)) {
            ready &= currentVisible.contains(SectionPos.asLong(shaftX, FLOOR, shaftZ));
        }
        // LevelRenderer also gates the original braziers and pupil on their anchor sections.
        for (var display : displays) {
            SectionPos pos = SectionPos.of(display.entity().blockPosition().offset(originX, 0, originZ));
            if (frame.inRange(pos.x(), pos.z())) ready &= frame.check(pos);
            if (frame.full()) return waiting();
        }
        for (SectionPos pos : expected) {
            if (!frame.inRange(pos.x(), pos.z())) continue;
            boolean nearFloor = Math.abs(pos.y() - FLOOR) <= 1
                    && Math.abs(pos.x() - shaftX) <= 3 && Math.abs(pos.z() - shaftZ) <= 3;
            if (!nearFloor && Math.abs(pos.y() - eye.y()) > distance) continue;
            RenderSection section = frame.lookup(pos);
            if (section == null) {
                ready = false;
                continue;
            }
            if (!nearFloor && !frustum.isVisible(section.getBoundingBox())) continue;
            ready &= frame.check(section, pos);
            if (frame.full()) return waiting();
        }

        // At low render distances vanilla clips vertically as well. Keep the lit preview
        // while the floor is still outside the graph's vertical range during the fall.
        ready &= drawn && eye.y() - FLOOR <= distance && previousVisible.equals(currentVisible);
        LongSet scratch = previousVisible;
        previousVisible = currentVisible;
        currentVisible = scratch;
        stableFrames = ready ? stableFrames + 1 : 0;
        return stableFrames >= 3;
    }

    private boolean waiting() {
        stableFrames = 0;
        return false;
    }

    private final class Frame {
        final ClientLevel level;
        final ViewArea area;
        final SectionRenderDispatcher dispatcher;
        final ChunkPos center;
        final RenderRegionCache cache = new RenderRegionCache();
        final long deadline = System.nanoTime() + SCHEDULE_NANOS;
        int remaining;
        int submitted;

        Frame(ClientLevel level, ViewArea area, SectionRenderDispatcher dispatcher, ChunkPos center) {
            this.level = level;
            this.area = area;
            this.dispatcher = dispatcher;
            this.center = center;
            remaining = Math.min(MAX_NEW_SECTIONS, MAX_BACKLOG - dispatcher.getToBatchCount());
        }

        boolean full() {
            return remaining <= 0 || (submitted > 0 && System.nanoTime() >= deadline);
        }

        boolean inRange(int x, int z) {
            return ChunkTrackingView.isInViewDistance(center.x, center.z, area.getViewDistance(), x, z);
        }

        @Nullable
        RenderSection lookup(SectionPos pos) {
            BlockPos origin = pos.origin();
            RenderSection section = ((ViewAreaAccessor) area).aetherreforged$getRenderSectionAt(origin);
            // The view grid wraps in X/Z. Never count or compile a recycled cell for another column.
            return section != null && section.getOrigin().equals(origin) ? section : null;
        }

        boolean check(SectionPos pos) {
            RenderSection section = lookup(pos);
            return section != null && check(section, pos);
        }

        boolean check(RenderSection section, SectionPos pos) {
            var chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
            if (chunk == null || chunk.isEmpty() || !level.getLightEngine().lightOnInSection(pos)) return false;
            CompiledSection compiled = section.getCompiled();
            boolean empty = chunk.getSection(level.getSectionIndexFromSectionY(pos.y())).hasOnlyAir();
            if (section.isDirty()) {
                if (!full() && section.hasAllNeighbors() && (empty || neighborsLit(pos))) {
                    // A previously compiled mesh stays installed while a replacement is in flight.
                    // setNotDirty alone cannot distinguish that mesh from the new, lit result.
                    if (!empty) rebuilding.put(section, compiled);
                    else rebuilding.remove(section);
                    section.rebuildSectionAsync(dispatcher, cache);
                    section.setNotDirty();
                    remaining--;
                    submitted++;
                }
                return false;
            }
            if (compiled == CompiledSection.UNCOMPILED || rebuilding.get(section) == compiled) return false;
            rebuilding.remove(section);
            boolean expectedSurface = surfaces.contains(pos.asLong());
            if (empty) return !expectedSurface;
            if (compiled == CompiledSection.EMPTY) return false;
            if (compiled.hasNoRenderableLayers()) return !expectedSurface;
            for (RenderType type : RenderType.chunkBufferLayers()) {
                if (compiled.isEmpty(type)) continue;
                var buffer = section.getBuffer(type);
                if (buffer == null || buffer.isInvalid() || buffer.getFormat() == null) return false;
            }
            if (published.add(pos.asLong())) ticksWithoutProgress = 0;
            return true;
        }

        private boolean neighborsLit(SectionPos pos) {
            // RenderRegionCache snapshots a 3x3 neighborhood. Missing corners at the rounded
            // server tracking boundary must not hold up an otherwise complete view.
            for (int x = pos.x() - 1; x <= pos.x() + 1; x++) {
                for (int z = pos.z() - 1; z <= pos.z() + 1; z++) {
                    if (!ChunkTrackingView.isWithinDistance(center.x, center.z, area.getViewDistance(), x, z, true)) continue;
                    if (level.getChunkSource().getChunkNow(x, z) == null
                            || !level.getLightEngine().lightOnInSection(SectionPos.of(x, pos.y(), z))) return false;
                }
            }
            return true;
        }
    }
}

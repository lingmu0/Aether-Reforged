package net.xuwu.aetherreforged.worldgen.sanctum;

import net.minecraft.Util;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.xuwu.aetherreforged.item.RematchTokenItem;
import net.minecraft.world.level.chunk.LevelChunk;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumArenaLoader.ChunkTemplate;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumArenaLoader.PlacementPlan;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager.SanctumSavedData;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager.SlotRecord;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** Server-thread ownership of temporary chunk tickets and incremental arena placement. */
final class SolarSanctumPrewarm {
    private static final TicketType<Integer> TICKET = TicketType.create("aether_reforged_solar_prewarm", Integer::compareTo);
    private static final int CORE_DISTANCE = 4;
    private static final int KEEP_WARM_TICKS = 200;
    private static final int EXPANSION_INTERVAL = 2;
    private static final int MAX_PENDING_CHUNKS = 16;
    private static final int CHUNKS_PER_TICK = 8;
    private static final int LIGHT_CHUNKS_PER_TICK = 16;
    private static final long PASTE_BUDGET_NS = 3_000_000L;

    private final ServerLevel level;
    private final ServerChunkCache chunkSource;
    private final SanctumSavedData data;
    private final Map<Integer, WarmSlot> slots = new LinkedHashMap<>();
    private CompletableFuture<PlacementPlan> plan;
    private Placement placement;

    SolarSanctumPrewarm(ServerLevel level, SanctumSavedData data) {
        this.level = level;
        this.chunkSource = level.getChunkSource();
        this.data = data;
    }

    boolean request(SlotRecord slot, long now) {
        WarmSlot warm = slots.computeIfAbsent(slot.slotIndex, index -> {
            WarmSlot created = new WarmSlot(slot, now);
            chunkSource.addRegionTicket(TICKET, created.center, created.ticketDistance, index);
            return created;
        });
        if (!slot.isTerrainCurrent()) warm.ready = false;
        warm.keepUntil = now + KEEP_WARM_TICKS;
        return warm.ready;
    }

    void tick(long now) {
        if (placement != null && placement.tick()) {
            placement = null;
        }
        Iterator<WarmSlot> iterator = slots.values().iterator();
        while (iterator.hasNext()) {
            WarmSlot warm = iterator.next();
            if (warm.keepUntil < now && (placement == null || placement.warm != warm)) {
                chunkSource.removeRegionTicket(TICKET, warm.center, warm.ticketDistance, warm.slot.slotIndex);
                iterator.remove();
                continue;
            }
            if (warm.ticketDistance < CORE_DISTANCE && now >= warm.nextExpansion) {
                chunkSource.addRegionTicket(TICKET, warm.center, warm.ticketDistance + 1, warm.slot.slotIndex);
                chunkSource.removeRegionTicket(TICKET, warm.center, warm.ticketDistance, warm.slot.slotIndex);
                warm.ticketDistance++;
                warm.nextExpansion = now + EXPANSION_INTERVAL;
            }
            if (warm.slot.isTerrainCurrent()) {
                if (!warm.ready && warm.ticketDistance == CORE_DISTANCE && coreReady(warm)) {
                    SolarSanctumManager.ensureBossReady(level, warm.slot);
                    warm.ready = true;
                }
            } else if (placement == null) {
                if (plan == null) {
                    int minSection = level.getMinSection();
                    int sectionCount = level.getSectionsCount();
                    plan = CompletableFuture.supplyAsync(
                            () -> SolarSanctumArenaLoader.preparePlacement(minSection, sectionCount), Util.backgroundExecutor());
                    plan.whenComplete((result, error) -> {
                        if (error != null) AetherReforged.LOGGER.error("Could not prepare the Solar Sanctum snapshot", error);
                    });
                }
                if (!plan.isCompletedExceptionally()) placement = new Placement(warm);
            }
        }
        // Dense section arrays are needed only when constructing or repairing a slot.
        if (placement == null && plan != null && plan.isDone() && !plan.isCompletedExceptionally()) {
            plan = null;
        }
    }

    private boolean coreReady(WarmSlot warm) {
        // The boss can be saved off-center during an attack. Wait for its whole movement area
        // to load before deciding if it needs to be spawned.
        for (int dz = -CORE_DISTANCE; dz <= CORE_DISTANCE; dz++) {
            for (int dx = -CORE_DISTANCE; dx <= CORE_DISTANCE; dx++) {
                int x = warm.center.x + dx;
                int z = warm.center.z + dz;
                LevelChunk chunk = chunkSource.getChunkNow(x, z);
                if (chunk == null || !chunk.isLightCorrect() || !level.areEntitiesLoaded(ChunkPos.asLong(x, z))) {
                    return false;
                }
            }
        }
        // The inner chunks are block-ticking under the region ticket, so vanilla can send
        // the shaft and adjacent chunks immediately when it starts tracking this player.
        ChunkPos shaft = new ChunkPos((warm.slot.originX() + SolarSanctumManager.SHAFT_REL_X) >> 4,
                (warm.slot.originZ() + SolarSanctumManager.SHAFT_REL_Z) >> 4);
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                var holder = chunkSource.chunkMap.getVisibleChunkIfPresent(ChunkPos.asLong(shaft.x + dx, shaft.z + dz));
                if (holder == null || holder.getChunkToSend() == null) return false;
            }
        }
        return true;
    }

    private static final class WarmSlot {
        final SlotRecord slot;
        final ChunkPos center;
        int ticketDistance;
        long nextExpansion;
        long keepUntil;
        boolean ready;

        WarmSlot(SlotRecord slot, long now) {
            this.slot = slot;
            this.center = new ChunkPos(slot.originX() >> 4, slot.originZ() >> 4);
            this.nextExpansion = now + EXPANSION_INTERVAL;
        }
    }

    private final class Placement {
        private final WarmSlot warm;
        private final boolean rematch;
        private final ArrayDeque<ChunkTemplate> pending = new ArrayDeque<>();
        private final Set<ChunkPos> outerTickets = new HashSet<>();
        private final List<LevelChunk> placed = new ArrayList<>();
        private final List<LevelChunk> changed = new ArrayList<>();
        private final List<CompletableFuture<?>> lighting = new ArrayList<>();
        private final CompletableFuture<Void> readyToSend = new CompletableFuture<>();
        private List<Display> displays;
        private int nextTemplate;
        private int nextLightSource;
        private int nextLightWait;

        Placement(WarmSlot warm) {
            this.warm = warm;
            this.rematch = warm.slot.isRematch();
        }

        boolean tick() {
            if (!plan.isDone()) return false;
            if (plan.isCompletedExceptionally()) return true;
            PlacementPlan template = plan.getNow(null);

            SlotRecord slot = warm.slot;
            if (displays == null) {
                displays = template.arena().createDisplays(level, slot.originX(), slot.originZ());
                for (Display display : displays) holdOuterChunk(display.chunkPosition());
            }

            if (!placeChunks(template) || !finishLighting() || !displaysReady()) return false;

            for (Display display : displays) {
                if (level.getEntity(display.getUUID()) == null) level.addFreshEntity(display);
            }
            // If a reset arrived halfway through a normal build, queue a fresh pass over earlier chunks.
            if (rematch == slot.isRematch()) slot.markTerrainCurrent(data);
            warm.keepUntil = Math.max(warm.keepUntil, level.getServer().getTickCount() + KEEP_WARM_TICKS);
            for (LevelChunk chunk : changed) {
                chunk.setLightCorrect(true);
                chunk.setUnsaved(true);
            }
            readyToSend.complete(null);
            for (LevelChunk chunk : changed) {
                for (var player : chunkSource.chunkMap.getPlayers(chunk.getPos(), false)) {
                    player.connection.chunkSender.markChunkPendingToSend(chunk);
                }
            }
            for (ChunkPos pos : outerTickets) {
                chunkSource.removeRegionTicket(TICKET, pos, 0, slot.slotIndex);
            }
            AetherReforged.LOGGER.info("Prepared Solar Sanctum at ({}, {}) across {} chunks.",
                    slot.originX(), slot.originZ(), placed.size());
            return true;
        }

        private boolean placeChunks(PlacementPlan template) {
            for (int count = 0; count < CHUNKS_PER_TICK && pending.size() < MAX_PENDING_CHUNKS
                    && nextTemplate < template.chunks().size(); count++) {
                ChunkTemplate chunkTemplate = template.chunks().get(nextTemplate++);
                holdOuterChunk(worldChunk(chunkTemplate.pos()));
                pending.addLast(chunkTemplate);
            }

            SlotRecord slot = warm.slot;
            long stopAt = System.nanoTime() + PASTE_BUDGET_NS;
            Iterator<ChunkTemplate> iterator = pending.iterator();
            for (int count = 0; iterator.hasNext() && count < CHUNKS_PER_TICK && System.nanoTime() < stopAt;) {
                ChunkTemplate chunkTemplate = iterator.next();
                ChunkPos pos = worldChunk(chunkTemplate.pos());
                LevelChunk chunk = chunkSource.getChunkNow(pos.x, pos.z);
                if (chunk == null) continue;
                if (rematch) {
                    // Sweep saved entities too, even when the slot was unloaded at token use.
                    if (!level.areEntitiesLoaded(pos.toLong())) continue;
                    AABB area = new AABB(pos.getMinBlockX(), -13, pos.getMinBlockZ(),
                            pos.getMinBlockX() + 16, 193, pos.getMinBlockZ() + 16);
                    RematchTokenItem.clearEncounter(level, area, slot::insideRematch);
                    RematchTokenItem.clearStorage(level, chunk, slot::insideRematch);
                }
                if (SolarSanctumArenaLoader.pasteChunk(level, chunk, chunkTemplate.sections(), template.arena().palette,
                        slot.originX(), slot.originZ(), rematch || slot.hasExistingTerrain(), slot.defeated, rematch)) {
                    chunk.setLightCorrect(false);
                    var holder = chunkSource.chunkMap.getVisibleChunkIfPresent(pos.toLong());
                    if (holder != null) holder.addSendDependency(readyToSend);
                    changed.add(chunk);
                }
                placed.add(chunk);
                iterator.remove();
                count++;
            }
            return nextTemplate == template.chunks().size() && pending.isEmpty();
        }

        private boolean finishLighting() {
            // Start propagation after the neighboring sections exist. Seed unchanged chunks too,
            // since a previous server shutdown may have saved blocks partway through placement.
            var lightEngine = chunkSource.getLightEngine();
            for (int count = 0; count < LIGHT_CHUNKS_PER_TICK && nextLightSource < placed.size(); count++) {
                lightEngine.propagateLightSources(placed.get(nextLightSource++).getPos());
            }
            if (nextLightSource < placed.size()) return false;
            for (int count = 0; count < LIGHT_CHUNKS_PER_TICK && nextLightWait < placed.size(); count++) {
                ChunkPos pos = placed.get(nextLightWait++).getPos();
                lighting.add(lightEngine.waitForPendingTasks(pos.x, pos.z));
            }
            return nextLightWait == placed.size() && lighting.stream().allMatch(CompletableFuture::isDone);
        }

        private boolean displaysReady() {
            for (Display display : displays) {
                ChunkPos pos = display.chunkPosition();
                if (chunkSource.getChunkNow(pos.x, pos.z) == null || !level.areEntitiesLoaded(pos.toLong())) return false;
            }
            return true;
        }

        private ChunkPos worldChunk(ChunkPos local) {
            return new ChunkPos(warm.center.x + local.x, warm.center.z + local.z);
        }

        private void holdOuterChunk(ChunkPos pos) {
            if (Math.max(Math.abs(pos.x - warm.center.x), Math.abs(pos.z - warm.center.z)) > CORE_DISTANCE
                    && outerTickets.add(pos)) {
                chunkSource.addRegionTicket(TICKET, pos, 0, warm.slot.slotIndex);
            }
        }
    }
}

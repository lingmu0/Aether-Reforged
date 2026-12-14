package net.xuwu.aetherreforged.worldgen.sanctum;

import com.aetherteam.aether.block.AetherBlocks;
import com.aetherteam.aether.blockentity.TreasureChestBlockEntity;
import com.aetherteam.aether.loot.AetherLoot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.item.RematchTokenItem;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.entity.sunspirit.LegendarySunSpiritEntity;
import net.xuwu.aetherreforged.network.ModNetworking;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Orchestrates the dedicated aether_reforged:solar_sanctum dimension:
 * - Maps each Gold Dungeon's downward pit to its own isolated 512-block-spaced Solar Sanctum arena slot
 * - Pre-generates or lazily generates the 1:1 BossRush volcanic caldera + drop shaft
 * - Performs seamless mid-fall dimension transfer preserving velocity, look angle, and shaft offset
 * - Grants Slow Falling during the drop shaft exit, rescues players from the lava chasm, and spawns
 *   Gold Dungeon victory loot + return pedestal upon defeating the Legendary Sun Spirit.
 */
public final class SolarSanctumManager {
    public static final ResourceKey<Level> SOLAR_SANCTUM_KEY = ResourceKey.create(
            Registries.DIMENSION,
            new ResourceLocation(AetherReforged.MOD_ID, "solar_sanctum"));

    public static final int SLOT_SPACING = 512;
    public static final int ARENA_FLOOR_Y = 57;
    public static final int BOSS_SPAWN_Y = 58;
    public static final int PIT_RADIUS = 3;
    public static final int PIT_DEPTH = 6; // From the portal plane to the top of the source pit's safety floor.
    public static final int SHAFT_PORTAL_Y = 189;
    public static final int SHAFT_REL_X = -1;
    public static final int SHAFT_REL_Z = 19;
    public static final int PLAYER_RIM_REL_Z = 16; // BossRush (118, 57, 39) relative to center (118, 0, 23)

    private static final String SAVED_DATA_NAME = "aether_reforged_solar_sanctum";
    private static final int ARENA_VERSION = 2; // Version 1 slots only stored Gen.
    private record Transfer(long tick, @Nullable SlotRecord arrival, @Nullable SolarChunkQueue chunks) {
        Transfer(long tick, @Nullable SlotRecord arrival) {
            this(tick, arrival, null);
        }
    }
    private static final Map<ServerPlayer, Transfer> TRANSFERS = new IdentityHashMap<>();
    private static final Map<MinecraftServer, SolarSanctumPrewarm> PREWARM = new ConcurrentHashMap<>();

    private SolarSanctumManager() {}

    public static ServerLevel getSanctumLevel(MinecraftServer server) {
        return server.getLevel(SOLAR_SANCTUM_KEY);
    }

    public static boolean isInSolarSanctum(Level level) {
        return level != null && level.dimension().equals(SOLAR_SANCTUM_KEY);
    }

    /** A zero limit means vanilla controls the batch, including on ordinary dimension changes. */
    public static int pitArrivalChunkLimit(ServerPlayer player) {
        if (!isInSolarSanctum(player.level())) return 0;
        Transfer transfer = TRANSFERS.get(player);
        if (transfer == null || transfer.arrival == null
                || Math.abs(player.getX() - transfer.arrival.originX()) > 96.0
                || Math.abs(player.getZ() - transfer.arrival.originZ()) > 96.0) return 0;
        long age = player.serverLevel().getServer().getTickCount() - transfer.tick;
        if (age < 0 || age >= 100) return 0;
        // Prioritize the shaft's 3x3 light neighborhood, then spread the ready caldera across ticks.
        return age < 2 ? 9 : age < 32 ? 6 : age < 64 ? 12 : 24;
    }

    public static boolean deferArrivalChunk(ServerPlayer player, ChunkPos pos, Runnable send) {
        Transfer transfer = TRANSFERS.get(player);
        return transfer != null && transfer.chunks != null && pitArrivalChunkLimit(player) > 0
                && transfer.chunks.defer(pos, send);
    }

    public static void forgetArrivalChunk(ServerPlayer player, ChunkPos pos) {
        Transfer transfer = TRANSFERS.get(player);
        if (transfer != null && transfer.chunks != null) transfer.chunks.forget(pos);
    }

    public static boolean isPitOpeningBlock(int dx, int dz) {
        return dx * dx + dz * dz <= PIT_RADIUS * PIT_RADIUS;
    }

    /** Translation from the Gold Dungeon blocks to the arena snapshot's slot-local coordinates. */
    public static Vec3 pitToArenaOffset(BlockPos pitCenter) {
        return new Vec3(SHAFT_REL_X - (double) pitCenter.getX(), SHAFT_PORTAL_Y - (double) pitCenter.getY(),
                SHAFT_REL_Z - (double) pitCenter.getZ());
    }

    /** Cancel the linked encounter first. Rebuild its saved terrain through the normal ticketed loader. */
    public static boolean resetForRematch(ServerLevel source, BlockPos pit) {
        ServerLevel level = getSanctumLevel(source.getServer());
        if (level == null) return false;
        SanctumSavedData data = SanctumSavedData.get(level);
        SlotRecord slot = data.findSlotForPit(source.dimension(), pit);
        if (slot == null) return true;
        // Interrupt even a running finale before it can pay out or continue freezing the restored blocks.
        AABB area = slot.rematchBounds();
        RematchTokenItem.clearEncounter(level, area, slot::insideRematch);
        for (ServerPlayer player : List.copyOf(level.players())) {
            if (Math.abs(player.getX() - slot.originX()) >= SLOT_SPACING / 2
                    || Math.abs(player.getZ() - slot.originZ()) >= SLOT_SPACING / 2) continue;
            TRANSFERS.put(player, new Transfer(source.getServer().getTickCount(), null));
            player.fallDistance = 0;
            player.removeEffect(MobEffects.SLOW_FALLING);
            SolarChunkSending.changeLevel(player, () ->
                    player.teleportTo(source, pit.getX() + .5, pit.getY() + 2.05, pit.getZ() - 14.5, 180, 0));
            player.setDeltaMovement(Vec3.ZERO);
        }
        slot.beginRematch();
        syncEntrance(source, pit, false);
        data.setDirty();
        requestWarmup(level, data, slot);
        return true;
    }

    public static void prewarmSlotForDungeon(ServerLevel sourceLevel, BlockPos pitCenter) {
        MinecraftServer server = sourceLevel.getServer();
        ServerLevel sanctum = getSanctumLevel(server);
        if (sanctum == null) return;
        SanctumSavedData data = SanctumSavedData.get(sanctum);
        SlotRecord slot = getSlotForPit(data, sourceLevel, pitCenter);
        syncEntrance(sourceLevel, pitCenter, slot.sealed());
        if (!slot.sealed()) requestWarmup(sanctum, data, slot);
    }

    // Mirror the saved slot flag on the loaded anchor only. This also updates
    // old worlds on approach, without force-loading a dungeon in another dimension.
    private static void syncEntrance(ServerLevel source, BlockPos pit, boolean sealed) {
        if (source == null || !source.hasChunkAt(pit)) return;
        BlockState state = source.getBlockState(pit);
        if (state.getBlock() instanceof SolarSanctumPortalBlock
                && state.getValue(SolarSanctumPortalBlock.SEALED) != sealed) {
            source.setBlock(pit, state.setValue(SolarSanctumPortalBlock.SEALED, sealed), Block.UPDATE_CLIENTS);
        }
    }

    private static SlotRecord getSlotForPit(SanctumSavedData data, ServerLevel sourceLevel, BlockPos pitCenter) {
        SlotRecord existing = data.findSlotForPit(sourceLevel.dimension(), pitCenter);
        return existing != null ? existing : data.getOrCreateSlot(sourceLevel.dimension(), pitCenter,
                findSafeVaultReturnPos(sourceLevel, pitCenter));
    }

    private static boolean requestWarmup(ServerLevel sanctum, SanctumSavedData data, SlotRecord slot) {
        MinecraftServer server = sanctum.getServer();
        return PREWARM.computeIfAbsent(server, ignored -> new SolarSanctumPrewarm(sanctum, data))
                .request(slot, server.getTickCount());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        if (!TRANSFERS.isEmpty()) {
            long now = event.getServer().getTickCount();
            for (ServerPlayer player : List.copyOf(TRANSFERS.keySet())) {
                Transfer transfer = TRANSFERS.get(player);
                if (transfer == null) continue;
                if (transfer.chunks != null) {
                    if (player.isRemoved() || !isInSolarSanctum(player.level())) {
                        TRANSFERS.remove(player);
                        continue;
                    }
                    int limit = pitArrivalChunkLimit(player);
                    // Resume normal delivery if moved away. Never strand queued terrain.
                    transfer.chunks.flush(limit == 0 ? Integer.MAX_VALUE : limit);
                }
                if (now - transfer.tick >= 100L) TRANSFERS.remove(player, transfer);
            }
        }
        SolarSanctumPrewarm prewarm = PREWARM.get(event.getServer());
        if (prewarm != null) prewarm.tick(event.getServer().getTickCount());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PREWARM.remove(event.getServer());
        TRANSFERS.clear();
    }

    /**
     * Triggered when a player falls into the invisible pit portal plane inside a Gold Dungeon vault.
     */
    public static void handlePitPortalEntry(ServerPlayer player, BlockPos pitCenter) {
        if (isInSolarSanctum(player.level())) {
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) return;

        long now = server.getTickCount();
        Transfer last = TRANSFERS.get(player);
        if (last != null && now >= last.tick && now - last.tick < 30L) {
            return;
        }
        ServerLevel sanctum = getSanctumLevel(server);
        if (sanctum == null) {
            TRANSFERS.put(player, new Transfer(now, null));
            player.displayClientMessage(Component.literal("Solar Sanctum dimension unavailable."), true);
            return;
        }

        ServerLevel sourceLevel = player.serverLevel();
        SanctumSavedData data = SanctumSavedData.get(sanctum);
        SlotRecord slot = getSlotForPit(data, sourceLevel, pitCenter);
        // Check before recording a return point or sending a dimension transition.
        if (slot.sealed()) {
            syncEntrance(sourceLevel, pitCenter, true);
            BlockPos rim = findSafeVaultReturnPos(sourceLevel, pitCenter);
            player.fallDistance = 0;
            player.setDeltaMovement(Vec3.ZERO);
            player.connection.teleport(rim.getX() + 0.5, rim.getY() + 0.05, rim.getZ() + 0.5,
                    player.getYRot(), player.getXRot());
            player.displayClientMessage(Component.translatable("message.aether_reforged.solar_pit_sealed"), true);
            return;
        }
        if (!requestWarmup(sanctum, data, slot)) {
            // A cold slot can still be reached by commands or an immediate drop. The source
            // safety floor holds the player while normal chunk generation catches up.
            player.fallDistance = 0.0F;
            return;
        }
        data.recordPlayerReturn(player.getUUID(), sourceLevel.dimension(), findSafeVaultReturnPos(sourceLevel, pitCenter), slot.slotIndex);

        Vec3 targetPos = player.position().add(pitToArenaOffset(pitCenter)).add(slot.originX(), 0.0, slot.originZ());
        // The server player is driven by client move packets, which track movement separately from delta movement.
        Vec3 preservedVel = player.getDeltaMovement();

        // Queue the source-frame handoff ahead of the respawn and absolute position packets.
        ModNetworking.sendSeamlessTransfer(player, slot.originX(), slot.originZ(), preservedVel, player.getYRot(), player.getXRot());

        player.fallDistance = 0.0F;
        // Forge 1.20.1 tracks the destination chunks *inside* teleportTo, before
        // sending the absolute position. Install the queue before that first sweep.
        ChunkPos center = new ChunkPos(BlockPos.containing(targetPos));
        Transfer arrival = new Transfer(now, slot, new SolarChunkQueue(center.x, center.z));
        TRANSFERS.put(player, arrival);
        try {
            SolarChunkSending.changeLevel(player, () ->
                    player.teleportTo(sanctum, targetPos.x, targetPos.y, targetPos.z, player.getYRot(), player.getXRot()));
        } finally {
            if (player.serverLevel() != sanctum) TRANSFERS.remove(player, arrival);
        }
        if (player.serverLevel() == sanctum) {
            player.fallDistance = 0.0F;
            player.setDeltaMovement(preservedVel);
        }
    }

    private static BlockPos findSafeVaultReturnPos(ServerLevel level, BlockPos pitCenter) {
        // Portal center anchor sits at oy - 1, so vault floor air is at pitCenter.y + 2, 4 blocks South (Z - 4)
        BlockPos preferred = pitCenter.offset(0, 2, -4);
        if (level.hasChunkAt(preferred) && level.getBlockState(preferred).isAir()
                && level.getBlockState(preferred.above()).isAir() && !level.getBlockState(preferred.below()).isAir()) {
            return preferred;
        }
        // Fallback scan around vault rim
        for (int dz = -6; dz <= 6; dz++) {
            for (int dx = -5; dx <= 5; dx++) {
                if (dx * dx + dz * dz < 14) continue;
                BlockPos cand = pitCenter.offset(dx, 2, dz);
                if (level.hasChunkAt(cand) && level.getBlockState(cand).isAir() && level.getBlockState(cand.above()).isAir()
                        && !level.getBlockState(cand.below()).isAir()) {
                    return cand;
                }
            }
        }
        return preferred;
    }

    static void ensureBossReady(ServerLevel sanctum, SlotRecord slot) {
        if (!slot.shattered) SolarSanctumArenaLoader.restorePupil(sanctum, slot.originX(), slot.originZ());
        slot.sceneryChecked = true;
        if (!slot.defeated) {
            AABB search = new AABB(
                    slot.originX() - 90, 40, slot.originZ() - 90,
                    slot.originX() + 90, 140, slot.originZ() + 90);
            List<LegendarySunSpiritEntity> existing = sanctum.getEntitiesOfClass(LegendarySunSpiritEntity.class, search);
            if (existing.isEmpty()) {
                spawnBossInSlot(sanctum, slot.originX(), slot.originZ());
            }
        }
    }

    public static void spawnBossInSlot(ServerLevel sanctum, int originX, int originZ) {
        LegendarySunSpiritEntity boss = ModRegistries.LEGENDARY_SUN_SPIRIT.get().create(sanctum);
        if (boss != null) {
            boss.moveTo(originX + 0.5, BOSS_SPAWN_Y, originZ + 0.5, 0.0F, 0.0F);
            boss.setArenaOrigin(originX, originZ);
            boss.finalizeSpawn(sanctum, sanctum.getCurrentDifficultyAt(new BlockPos(originX, BOSS_SPAWN_Y, originZ)),
                    MobSpawnType.STRUCTURE, null, null);
            sanctum.addFreshEntity(boss);
        }
    }

    // Block late arrivals immediately, but persist victory only when rewards are ready.
    public static void onFinaleStarted(ServerLevel sanctum, int originX, int originZ) {
        sealArena(sanctum, originX, originZ, false);
    }

    private static void sealArena(ServerLevel sanctum, int originX, int originZ, boolean completed) {
        SanctumSavedData data = SanctumSavedData.get(sanctum);
        int slotIdx = Math.round((float) originX / SLOT_SPACING);
        SlotRecord slot = data.findSlotByIndex(slotIdx);
        if (slot != null && slot.originX() == originX && slot.originZ() == originZ) {
            slot.finale = !completed;
            if (completed) {
                slot.defeated = slot.shattered = true;
                data.setDirty();
            }
            syncEntrance(sanctum.getServer().getLevel(slot.sourceDim), slot.pitCenter, true);
        }
    }

    /**
     * Called when the Legendary Sun Spirit is defeated inside a Solar Sanctum slot.
     * Places the Gold Dungeon Reward Chest and glowing Solar Return Pedestal at center!
     */
    public static void onLegendaryBossDefeated(ServerLevel sanctum, int originX, int originZ) {
        sealArena(sanctum, originX, originZ, true);

        BlockPos centerFloor = new BlockPos(originX, ARENA_FLOOR_Y, originZ);
        BlockState lightHellfire = AetherBlocks.LIGHT_HELLFIRE_STONE.get().defaultBlockState();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                sanctum.setBlock(centerFloor.offset(dx, -1, dz), lightHellfire, 3);
            }
        }

        // Gold Dungeon Treasure Chest at center (originX, 57, originZ)
        BlockPos chestPos = centerFloor;
        sanctum.setBlock(chestPos, AetherBlocks.TREASURE_CHEST.get().defaultBlockState(), 3);
        BlockEntity be = sanctum.getBlockEntity(chestPos);
        if (be instanceof TreasureChestBlockEntity treasure) {
            treasure.setKind(new ResourceLocation("aether", "gold"));
            treasure.setLootTable(AetherLoot.GOLD_DUNGEON_REWARD, sanctum.random.nextLong());
        }

        // Return Pedestal on the South side of the platform (originX, 57, originZ + 3)
        BlockPos returnPortalPos = centerFloor.offset(0, 0, 3);
        sanctum.setBlock(returnPortalPos, ModRegistries.SOLAR_SANCTUM_RETURN_PORTAL.get().defaultBlockState(), 3);

        sanctum.sendParticles(ParticleTypes.END_ROD, originX + 0.5, ARENA_FLOOR_Y + 1.5, originZ + 0.5, 80, 3.0, 2.0, 3.0, 0.12);
        sanctum.playSound(null, originX + 0.5, ARENA_FLOOR_Y + 1.0, originZ + 0.5,
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1.5F, 1.0F);
    }

    /**
     * Cleanly returns a player from Solar Sanctum back to their recorded Gold Dungeon vault rim in The Aether.
     */
    public static void returnToAether(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        ServerLevel sanctum = getSanctumLevel(server);
        if (sanctum == null) return;

        SanctumSavedData data = SanctumSavedData.get(sanctum);
        ReturnRecord rec = data.getPlayerReturn(player.getUUID());

        ResourceKey<Level> destKey = rec != null ? rec.dim : Level.OVERWORLD;
        ServerLevel destLevel = server.getLevel(destKey);
        if (destLevel == null) {
            destLevel = server.overworld();
        }
        Vec3 destPos;
        if (rec != null) {
            destPos = new Vec3(rec.pos.getX() + 0.5, rec.pos.getY() + 0.1, rec.pos.getZ() + 0.5);
        } else {
            BlockPos sp = destLevel.getSharedSpawnPos();
            destPos = new Vec3(sp.getX() + 0.5, sp.getY() + 1.0, sp.getZ() + 0.5);
        }

        TRANSFERS.put(player, new Transfer(server.getTickCount(), null));
        player.fallDistance = 0.0F;
        player.removeEffect(MobEffects.SLOW_FALLING);
        ServerLevel destination = destLevel;
        SolarChunkSending.changeLevel(player, () ->
                player.teleportTo(destination, destPos.x, destPos.y, destPos.z, 180, 0));
        player.setDeltaMovement(Vec3.ZERO);
    }

    /**
     * Per-tick handler for players inside aether_reforged:solar_sanctum:
     * 1. Grants Slow Falling as player passes through the volcanic drop chimney (Y 152..179), matching BossRush!
     * 2. Clears Slow Falling once player lands on the arena platform.
     * 3. Rescues players who fall off the circular arena into the lava chasm (Y <= 50) back to the rim!
     */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) {
            return;
        }
        if (!isInSolarSanctum(player.level())) {
            return;
        }
        double y = player.getY();
        int slotIdx = Math.round((float) player.getX() / SLOT_SPACING);
        int originX = slotIdx * SLOT_SPACING;
        int originZ = 0;
        // Also upgrade players who log back in inside a previously generated slot.
        SanctumSavedData data = SanctumSavedData.get(player.serverLevel());
        SlotRecord slot = data.findSlotByIndex(slotIdx);
        if (slot != null && (!slot.isTerrainCurrent() || !slot.sceneryChecked)) {
            requestWarmup(player.serverLevel(), data, slot);
        }

        // Drop-in chimney Slow Falling trigger (mirrors BossRush Y=177 slow_falling 10 0!)
        if (y >= 150.0 && y <= 180.0 && !player.onGround()) {
            double dx = player.getX() - (originX + SHAFT_REL_X + 0.5);
            double dz = player.getZ() - (originZ + SHAFT_REL_Z + 0.5);
            if (dx * dx + dz * dz < 144.0) {
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 240, 0, true, false, false));
                player.fallDistance = 0.0F;
            }
        } else if (player.onGround() && y < 65.0 && player.hasEffect(MobEffects.SLOW_FALLING)) {
            MobEffectInstance sf = player.getEffect(MobEffects.SLOW_FALLING);
            if (sf != null && sf.isAmbient() && !sf.isVisible()) {
                player.removeEffect(MobEffects.SLOW_FALLING);
            }
        }

        // Lava chasm / void fall rescue (mirrors BossRush y <= 50 rescue to (118, 57, 39)!)
        if (y <= 50.0 && !player.isSpectator() && !player.isCreative()) {
            player.fallDistance = 0.0F;
            player.setDeltaMovement(Vec3.ZERO);
            player.teleportTo(
                    player.serverLevel(),
                    originX + 0.5,
                    ARENA_FLOOR_Y + 0.5,
                    originZ + PLAYER_RIM_REL_Z + 0.5,
                    180.0F,
                    0.0F
            );
            player.hurt(player.damageSources().lava(), 4.0F);
            player.displayClientMessage(Component.translatable("message.aether_reforged.solar_pit_return"), true);
        }
    }

    // -------------------------------------------------------------------------
    // Persistent SavedData
    // -------------------------------------------------------------------------
    public static final class SlotRecord {
        public final int slotIndex;
        public final ResourceKey<Level> sourceDim;
        public final BlockPos pitCenter;
        public final BlockPos safeReturnPos;
        private int arenaVersion;
        private boolean rematch;

        AABB rematchBounds() {
            return new AABB(originX() - 99, -13, originZ() - 101, originX() + 100, 193, originZ() + 100);
        }

        boolean insideRematch(BlockPos pos) {
            int x = pos.getX() - originX(), z = pos.getZ() - originZ();
            return x >= -99 && x <= 99 && z >= -101 && z <= 99 && pos.getY() >= -13 && pos.getY() <= 192;
        }

        boolean isRematch() { return rematch; }
        private boolean sceneryChecked; // Per server session, including logins inside an existing slot.
        public boolean defeated;
        private boolean finale;

        boolean sealed() {
            return defeated || finale;
        }

        void beginRematch() {
            defeated = finale = shattered = sceneryChecked = false;
            rematch = true;
        }

        private boolean shattered; // Defeats in older saves keep their original scenery.

        public SlotRecord(int slotIndex, ResourceKey<Level> sourceDim, BlockPos pitCenter, BlockPos safeReturnPos, int arenaVersion, boolean defeated) {
            this.slotIndex = slotIndex;
            this.sourceDim = sourceDim;
            this.pitCenter = pitCenter;
            this.safeReturnPos = safeReturnPos;
            this.arenaVersion = arenaVersion;
            this.defeated = defeated;
        }

        public int originX() { return slotIndex * SLOT_SPACING; }
        public int originZ() { return 0; }

        boolean isTerrainCurrent() { return !rematch && arenaVersion >= ARENA_VERSION; }
        boolean hasExistingTerrain() { return arenaVersion > 0; }

        void markTerrainCurrent(SanctumSavedData data) {
            rematch = false;
            arenaVersion = ARENA_VERSION;
            data.setDirty();
        }
    }

    public record ReturnRecord(ResourceKey<Level> dim, BlockPos pos, int slotIndex) {}

    public static final class SanctumSavedData extends SavedData {
        private final Map<String, SlotRecord> slotsByKey = new HashMap<>();
        private final Map<Integer, SlotRecord> slotsByIndex = new HashMap<>();
        private final Map<UUID, ReturnRecord> playerReturns = new HashMap<>();
        private int nextSlotIndex = 0;

        public static SanctumSavedData get(ServerLevel sanctum) {
            return sanctum.getDataStorage().computeIfAbsent(
                    SanctumSavedData::load, SanctumSavedData::new,
                    SAVED_DATA_NAME
            );
        }

        private static String keyOf(ResourceKey<Level> dim, BlockPos pitCenter) {
            // Quantize to 16-block bucket so minor variations in pit entry always map to the same slot
            int bx = Math.floorDiv(pitCenter.getX(), 16);
            int by = Math.floorDiv(pitCenter.getY(), 16);
            int bz = Math.floorDiv(pitCenter.getZ(), 16);
            return dim.location() + ":" + bx + "," + by + "," + bz;
        }

        public SlotRecord getOrCreateSlot(ResourceKey<Level> sourceDim, BlockPos pitCenter, BlockPos safeReturnPos) {
            String key = keyOf(sourceDim, pitCenter);
            SlotRecord existing = slotsByKey.get(key);
            if (existing != null) {
                return existing;
            }
            SlotRecord created = new SlotRecord(nextSlotIndex++, sourceDim, pitCenter, safeReturnPos, 0, false);
            slotsByKey.put(key, created);
            slotsByIndex.put(created.slotIndex, created);
            setDirty();
            return created;
        }

        @Nullable
        SlotRecord findSlotForPit(ResourceKey<Level> sourceDim, BlockPos pitCenter) {
            return slotsByKey.get(keyOf(sourceDim, pitCenter));
        }

        @Nullable
        public SlotRecord findSlotByIndex(int idx) {
            return slotsByIndex.get(idx);
        }

        public void recordPlayerReturn(UUID uuid, ResourceKey<Level> dim, BlockPos pos, int slotIndex) {
            playerReturns.put(uuid, new ReturnRecord(dim, pos, slotIndex));
            setDirty();
        }

        @Nullable
        public ReturnRecord getPlayerReturn(UUID uuid) {
            return playerReturns.get(uuid);
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            tag.putInt("NextSlot", nextSlotIndex);
            ListTag slotList = new ListTag();
            for (SlotRecord s : slotsByIndex.values()) {
                CompoundTag st = new CompoundTag();
                st.putInt("Idx", s.slotIndex);
                st.putString("Dim", s.sourceDim.location().toString());
                st.putInt("PX", s.pitCenter.getX());
                st.putInt("PY", s.pitCenter.getY());
                st.putInt("PZ", s.pitCenter.getZ());
                st.putInt("RX", s.safeReturnPos.getX());
                st.putInt("RY", s.safeReturnPos.getY());
                st.putInt("RZ", s.safeReturnPos.getZ());
                st.putInt("ArenaVersion", s.arenaVersion);
                st.putBoolean("Rematch", s.rematch);
                st.putBoolean("Def", s.defeated);
                st.putBoolean("ShatteredEye", s.shattered);
                slotList.add(st);
            }
            tag.put("Slots", slotList);

            ListTag retList = new ListTag();
            for (var entry : playerReturns.entrySet()) {
                CompoundTag rt = new CompoundTag();
                rt.putUUID("UUID", entry.getKey());
                rt.putString("Dim", entry.getValue().dim().location().toString());
                rt.putInt("X", entry.getValue().pos().getX());
                rt.putInt("Y", entry.getValue().pos().getY());
                rt.putInt("Z", entry.getValue().pos().getZ());
                rt.putInt("Slot", entry.getValue().slotIndex());
                retList.add(rt);
            }
            tag.put("Returns", retList);
            return tag;
        }

        public static SanctumSavedData load(CompoundTag tag) {
            SanctumSavedData data = new SanctumSavedData();
            data.nextSlotIndex = tag.getInt("NextSlot");
            ListTag slotList = tag.getList("Slots", Tag.TAG_COMPOUND);
            for (int i = 0; i < slotList.size(); i++) {
                CompoundTag st = slotList.getCompound(i);
                int idx = st.getInt("Idx");
                ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(st.getString("Dim")));
                BlockPos pit = new BlockPos(st.getInt("PX"), st.getInt("PY"), st.getInt("PZ"));
                BlockPos ret = new BlockPos(st.getInt("RX"), st.getInt("RY"), st.getInt("RZ"));
                int version = st.contains("ArenaVersion") ? st.getInt("ArenaVersion") : (st.getBoolean("Gen") ? 1 : 0);
                SlotRecord rec = new SlotRecord(idx, dim, pit, ret, version, st.getBoolean("Def"));
                rec.rematch = st.getBoolean("Rematch");
                rec.shattered = rec.defeated && st.getBoolean("ShatteredEye");
                data.slotsByKey.put(keyOf(dim, pit), rec);
                data.slotsByIndex.put(idx, rec);
                if (idx >= data.nextSlotIndex) data.nextSlotIndex = idx + 1;
            }
            ListTag retList = tag.getList("Returns", Tag.TAG_COMPOUND);
            for (int i = 0; i < retList.size(); i++) {
                CompoundTag rt = retList.getCompound(i);
                UUID uuid = rt.getUUID("UUID");
                ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(rt.getString("Dim")));
                BlockPos pos = new BlockPos(rt.getInt("X"), rt.getInt("Y"), rt.getInt("Z"));
                int slot = rt.getInt("Slot");
                data.playerReturns.put(uuid, new ReturnRecord(dim, pos, slot));
            }
            return data;
        }
    }
}

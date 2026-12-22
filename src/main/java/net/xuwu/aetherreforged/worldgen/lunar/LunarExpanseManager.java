package net.xuwu.aetherreforged.worldgen.lunar;

import com.aetherteam.aether.block.AetherBlocks;
import com.aetherteam.aether.block.dungeon.TreasureChestBlock;
import com.aetherteam.aether.blockentity.TreasureChestBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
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
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.entity.lunar.AstralLunarisEntity;
import net.xuwu.aetherreforged.entity.lunar.AstralPrismEntity;
import net.xuwu.aetherreforged.item.RematchTokenItem;
import net.xuwu.aetherreforged.network.ModNetworking;
import net.xuwu.aetherreforged.worldgen.structure.DiamondAcropolisStructure;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Orchestrates the dedicated aether_reforged:lunar_expanse dimension (苍月镜海):
 * - Maps each Diamond Acropolis Astral Rift to an isolated 512-block-spaced flat Mirror Water arena slot
 * - Executes a seamless full-screen Rift Expansion animation (28 ticks) that completely hides dimension loading
 * - Builds the Rennala-Phase-2-inspired endless shallow mirror-water expanse with 4 Astral Prism Pillars
 * - Spawns Astral Lunaris beneath the colossal northern Full Moon, grants victory Diamond Treasure Chest &
 *   Return Rift on defeat, unlocks the source Diamond Acropolis, and integrates cleanly with Rematch Tokens.
 */
public final class LunarExpanseManager {
    public static final ResourceKey<Level> LUNAR_EXPANSE_KEY = ResourceKey.create(
            Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "lunar_expanse"));

    public static final int IMPACT_TICK = 28;
    public static final int SHATTER_TICK = IMPACT_TICK + 64;
    public static final int VOID_TICK = SHATTER_TICK + 26;
    public static final int SLOT_SPACING = 512;
    public static final int ARENA_FLOOR_Y = 63;
    public static final int PLAYER_SPAWN_Y = 64;
    public static final int ARENA_PLAY_RADIUS = 44;
    public static final int ARENA_VISUAL_RADIUS = 72;
    public static final int PRISM_OFFSET = 16;
    public static final int RIFT_OPEN_TICKS = 30; // 1.5s seamless 3D-to-fullscreen rift expansion before changeDimension
    private static final int ARENA_LAYOUT_VERSION = 3; // v3: pure unbroken Mirror Sea, no pre-placed entry return rift

    private static final String SAVED_DATA_NAME = "aether_reforged_lunar_expanse";

    private static final class PendingTransition {
        final UUID playerId;
        final boolean toLunar;
        final ResourceKey<Level> targetDim;
        final Vec3 anchorPos;
        final Vec3 targetPos;
        final float targetYaw;
        final float targetPitch;
        final int slotIndex;
        int ticksRemaining;

        PendingTransition(UUID playerId, boolean toLunar, ResourceKey<Level> targetDim,
                          Vec3 anchorPos, Vec3 targetPos, float targetYaw, float targetPitch,
                          int slotIndex, int ticksRemaining) {
            this.playerId = playerId;
            this.toLunar = toLunar;
            this.targetDim = targetDim;
            this.anchorPos = anchorPos;
            this.targetPos = targetPos;
            this.targetYaw = targetYaw;
            this.targetPitch = targetPitch;
            this.slotIndex = slotIndex;
            this.ticksRemaining = ticksRemaining;
        }
    }

    private static final Map<UUID, PendingTransition> PENDING = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWN_UNTIL = new HashMap<>();

    private LunarExpanseManager() {}

    public static ServerLevel getLunarLevel(MinecraftServer server) {
        return server.getLevel(LUNAR_EXPANSE_KEY);
    }

    public static boolean isInLunarExpanse(@Nullable Level level) {
        return level != null && level.dimension().equals(LUNAR_EXPANSE_KEY);
    }

    public static int slotOriginX(int slotIndex) {
        return slotIndex * SLOT_SPACING;
    }

    public static int nearestSlotIndex(double x) {
        return (int) Math.round(x / (double) SLOT_SPACING);
    }

    /**
     * Initiates the Rift Expansion animation and queues seamless dimension transfer into Lunar Expanse.
     */
    public static void beginRiftEntry(ServerPlayer player, BlockPos riftPos) {
        if (isInLunarExpanse(player.level()) || !StarTrials.canEnter(player, riftPos)) return;
        if (!AetherTimeHelper.isNight(player.level())) {
            player.displayClientMessage(Component.translatable("message.aether_reforged.diamond_rift_daylight"), true);
            player.level().playSound(null, riftPos, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 0.9F, 1.4F);
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null) return;

        long now = server.getTickCount();
        Long cd = COOLDOWN_UNTIL.get(player.getUUID());
        if (cd != null && now < cd) return;
        if (PENDING.containsKey(player.getUUID())) return;

        ServerLevel lunar = getLunarLevel(server);
        if (lunar == null) {
            player.displayClientMessage(Component.translatable("message.aether_reforged.lunar_unavailable"), true);
            return;
        }

        ServerLevel sourceLevel = player.serverLevel();
        LunarSavedData data = LunarSavedData.get(lunar);
        SlotRecord slot = data.getOrCreateSlot(sourceLevel.dimension(), riftPos);
        if (slot.closed) {
            player.displayClientMessage(Component.translatable("message.aether_reforged.diamond_rift_closed"), true);
            return;
        }
        ensureArenaBuilt(lunar, data, slot);

        // Save exact return point (3 blocks south of the Acropolis Rift, standing safely on the sanctuary floor)
        BlockPos safeReturn = riftPos.offset(0, -1, -4);
        data.recordPlayerReturn(player.getUUID(), sourceLevel.dimension(), safeReturn, slot.slotIndex);

        int ox = slot.originX();
        // Spawn 12.5 blocks south of Astral Lunaris (z = -13.5) so she frames dramatically inside the 50/50 Full Moon!
        Vec3 dest = new Vec3(ox + 0.5, PLAYER_SPAWN_Y + 0.05, -1.0);
        // Spawn facing exact North (yaw=180°) & dead-level horizon (pitch=0°) so the 50/50 Full Moon overlaps 1:1!
        PENDING.put(player.getUUID(), new PendingTransition(
                player.getUUID(), true, LUNAR_EXPANSE_KEY, player.position(), dest, 180.0F, 0.0F, slot.slotIndex, RIFT_OPEN_TICKS));
        COOLDOWN_UNTIL.put(player.getUUID(), now + RIFT_OPEN_TICKS + 40L);

        // Start seamless 3D-to-fullscreen Rift Expansion directly from the clicked entrance portal!
        ModNetworking.sendAstralRiftTransition(player, true, riftPos, RIFT_OPEN_TICKS);
        sourceLevel.playSound(null, riftPos, SoundEvents.END_PORTAL_SPAWN, SoundSource.AMBIENT, 0.7F, 1.35F);
        sourceLevel.playSound(null, riftPos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0F, 1.25F);
    }

    /**
     * Initiates the Rift Expansion animation back to the source Diamond Acropolis (or spawn fallback).
     */
    public static void beginRiftReturn(ServerPlayer player, BlockPos riftPos) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        long now = server.getTickCount();
        Long cd = COOLDOWN_UNTIL.get(player.getUUID());
        if (cd != null && now < cd) return;
        if (PENDING.containsKey(player.getUUID())) return;

        ServerLevel lunar = getLunarLevel(server);
        if (lunar == null || player.serverLevel() != lunar) return;
        int idx = nearestSlotIndex(riftPos.getX());
        ResourceKey<Level> returnDim = Level.OVERWORLD;
        Vec3 returnPos = null;
        LunarSavedData data = LunarSavedData.get(lunar);
        ReturnRecord rec = data.playerReturns.get(player.getUUID());
        if (rec != null && rec.slotIndex == idx) {
            returnDim = rec.dimension;
            returnPos = new Vec3(rec.pos.getX() + 0.5, rec.pos.getY() + 0.1, rec.pos.getZ() + 0.5);
        } else {
            SlotRecord slot = data.slotsByIndex.get(idx);
            if (slot != null) {
                returnDim = slot.sourceDim;
                returnPos = new Vec3(slot.sourceRiftPos.getX() + 0.5, slot.sourceRiftPos.getY() - 0.9, slot.sourceRiftPos.getZ() - 3.5);
            }
        }
        ServerLevel destLevel = server.getLevel(returnDim);
        if (destLevel == null) destLevel = server.overworld();
        if (returnPos == null) {
            BlockPos sp = destLevel.getSharedSpawnPos();
            returnPos = new Vec3(sp.getX() + 0.5, sp.getY() + 0.5, sp.getZ() + 0.5);
        }

        PENDING.put(player.getUUID(), new PendingTransition(
                player.getUUID(), false, destLevel.dimension(), player.position(), returnPos, 0.0F, 0.0F, idx, RIFT_OPEN_TICKS));
        COOLDOWN_UNTIL.put(player.getUUID(), now + RIFT_OPEN_TICKS + 40L);

        ModNetworking.sendAstralRiftTransition(player, false, riftPos, RIFT_OPEN_TICKS);
        player.serverLevel().playSound(null, riftPos, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 1.0F, 1.35F);
        player.serverLevel().playSound(null, riftPos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 1.15F);
    }

    /**
     * Builds the unbroken endless shallow Mirror Water arena (Rennala Phase 2 aesthetic, zero built-in crystals or stone pedestals)
     * and spawns Astral Lunaris beneath the colossal northern Full Moon.
     */
    private static void ensureArenaBuilt(ServerLevel lunar, LunarSavedData data, SlotRecord slot) {
        if (slot.built) {
            if (slot.layoutVersion < ARENA_LAYOUT_VERSION) {
                upgradeArenaToPureMirrorSea(lunar, data, slot);
            }
            reconcileEncounterEntities(lunar, data, slot);
            return;
        }
        int ox = slot.originX();
        BlockState mirror = ModRegistries.LUNAR_MIRROR_SURFACE.get().defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int rOuter = ARENA_VISUAL_RADIUS;
        int rOuterSq = rOuter * rOuter;
        for (int dx = -rOuter; dx <= rOuter; dx++) {
            for (int dz = -rOuter; dz <= rOuter; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 > rOuterSq) continue;
                int wx = ox + dx;
                int wz = dz;
                // Keep space beneath water completely open so planar reflections render cleanly with zero stone blocks showing through!
                if (!lunar.getBlockState(cursor.set(wx, ARENA_FLOOR_Y - 1, wz)).isAir()) {
                    lunar.setBlock(cursor, air, Block.UPDATE_CLIENTS);
                }
                // Pure unbroken walkable Mirror Water surface at y=63 (top surface y=64.0)
                lunar.setBlock(cursor.set(wx, ARENA_FLOOR_Y, wz), mirror, Block.UPDATE_CLIENTS);
                // Clear any stray blocks above the mirror water inside the combat circle
                if (d2 <= ARENA_PLAY_RADIUS * ARENA_PLAY_RADIUS) {
                    for (int y = ARENA_FLOOR_Y + 1; y <= ARENA_FLOOR_Y + 6; y++) {
                        if (!lunar.getBlockState(cursor.set(wx, y, wz)).isAir()) {
                            lunar.setBlock(cursor, air, Block.UPDATE_CLIENTS);
                        }
                    }
                }
            }
        }

        slot.built = true;
        slot.defeated = false;
        slot.collapseStart = -1L;
        slot.rewardsPlaced = false;
        slot.layoutVersion = ARENA_LAYOUT_VERSION;
        data.setDirty();

        // Only reconcile/spawn boss when entity sections are actually loaded; otherwise wait until player arrives!
        reconcileEncounterEntities(lunar, data, slot);
    }

    /**
     * Automatically cleans up legacy v1 arenas in existing test saves: removes the 4 old ice crystals,
     * their 4 stone pedestals, center stone compass inlays, and underwater lightStone rings.
     */
    private static void upgradeArenaToPureMirrorSea(ServerLevel lunar, LunarSavedData data, SlotRecord slot) {
        int ox = slot.originX();
        BlockState mirror = ModRegistries.LUNAR_MIRROR_SURFACE.get().defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        // Remove all legacy permanent Astral Prism crystals from the arena
        AABB area = new AABB(ox - 52, ARENA_FLOOR_Y - 4, -52, ox + 52, ARENA_FLOOR_Y + 48, 52);
        for (AstralPrismEntity prism : lunar.getEntitiesOfClass(AstralPrismEntity.class, area)) {
            if (!prism.isTemporary()) {
                prism.discard();
            }
        }

        // Clear legacy underwater lightStone rings & restore flat mirror water surface everywhere (preserving victory dais if defeated)
        int rOuter = ARENA_VISUAL_RADIUS;
        int rOuterSq = rOuter * rOuter;
        for (int dx = -rOuter; dx <= rOuter; dx++) {
            for (int dz = -rOuter; dz <= rOuter; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 > rOuterSq) continue;
                int wx = ox + dx;
                int wz = dz;
                if (!lunar.getBlockState(cursor.set(wx, ARENA_FLOOR_Y - 1, wz)).isAir()) {
                    lunar.setBlock(cursor, air, Block.UPDATE_CLIENTS);
                }
                BlockState floorState = lunar.getBlockState(cursor.set(wx, ARENA_FLOOR_Y, wz));
                if (!floorState.is(ModRegistries.LUNAR_MIRROR_SURFACE.get())) {
                    lunar.setBlock(cursor, mirror, Block.UPDATE_CLIENTS);
                }
            }
        }

        // Remove the 4 old prism pedestal slabs at (±16, 64, ±16)
        int[][] oldPrisms = {
                {-PRISM_OFFSET, -PRISM_OFFSET},
                {PRISM_OFFSET, -PRISM_OFFSET},
                {-PRISM_OFFSET, PRISM_OFFSET},
                {PRISM_OFFSET, PRISM_OFFSET}
        };
        for (int[] pc : oldPrisms) {
            int px = ox + pc[0];
            int pz = pc[1];
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    lunar.setBlock(cursor.set(px + dx, ARENA_FLOOR_Y + 1, pz + dz), air, Block.UPDATE_CLIENTS);
                }
            }
        }

        // Remove any legacy pre-placed entry Return Rifts (at z = +20 or z = +36); return rift only appears after defeating Boss!
        for (int legacyZ : new int[]{20, 36}) {
            for (int dy = 1; dy <= 3; dy++) {
                BlockPos rp = new BlockPos(ox, ARENA_FLOOR_Y + dy, legacyZ);
                if (lunar.getBlockState(rp).is(ModRegistries.LUNAR_RETURN_RIFT.get())) {
                    lunar.setBlock(rp, air, Block.UPDATE_ALL);
                }
            }
        }

        slot.layoutVersion = ARENA_LAYOUT_VERSION;
        data.setDirty();
    }

    private static boolean areArenaEntityChunksLoaded(ServerLevel lunar, int ox) {
        int minCx = (ox - 48) >> 4;
        int maxCx = (ox + 48) >> 4;
        int minCz = (-48) >> 4;
        int maxCz = (48) >> 4;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                if (!lunar.areEntitiesLoaded(ChunkPos.asLong(cx, cz))) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Authoritative single-boss reconciliation executed strictly when arena entity chunks are loaded:
     * - Purges any stale disk-loaded bosses/projectiles after a Rematch Token reset
     * - Automatically deduplicates if more than one Astral Lunaris ever exists in the same arena slot
     * - Spawns exactly one fresh Astral Lunaris if the slot is undefeated and currently empty.
     */
    private static void reconcileEncounterEntities(ServerLevel lunar, LunarSavedData data, SlotRecord slot) {
        if (slot.defeated && !slot.needsEntityPurge) return;
        // Players sharing this arena can tick or arrive together. Never cache a failed load check.
        long now = lunar.getGameTime();
        if (!slot.needsEntityPurge && slot.lastReconcileTick == now) return;
        int ox = slot.originX();
        if (!areArenaEntityChunksLoaded(lunar, ox)) return;
        slot.lastReconcileTick = now;
        AABB wideArea = new AABB(ox - 88, ARENA_FLOOR_Y - 8, -88, ox + 88, ARENA_FLOOR_Y + 64, 88);

        if (slot.needsEntityPurge) {
            RematchTokenItem.clearEncounter(lunar, wideArea, pos -> Math.abs(pos.getX() - ox) <= 88 && Math.abs(pos.getZ()) <= 88);
            slot.needsEntityPurge = false;
            slot.bossUuid = null;
            data.setDirty();
        }

        if (slot.defeated) return;
        List<AstralLunarisEntity> bosses = lunar.getEntitiesOfClass(AstralLunarisEntity.class, wideArea, Entity::isAlive);

        AstralLunarisEntity keeper = null;
        if (bosses.size() > 1) {
            // Pick the tracked bossUuid if present, else index 0, and discard every duplicate immediately!
            for (AstralLunarisEntity candidate : bosses) {
                if (slot.bossUuid != null && slot.bossUuid.equals(candidate.getUUID())) {
                    keeper = candidate;
                    break;
                }
            }
            if (keeper == null) {
                keeper = bosses.get(0);
            }
            for (AstralLunarisEntity candidate : bosses) {
                if (candidate != keeper) {
                    candidate.setBossFight(false);
                    candidate.discard();
                }
            }
        } else if (bosses.size() == 1) {
            keeper = bosses.get(0);
        }

        if (keeper == null) {
            keeper = ModRegistries.ASTRAL_LUNARIS.get().create(lunar);
            if (keeper != null) {
                keeper.moveTo(ox + 0.5, PLAYER_SPAWN_Y + 1.5, -13.5, 0.0F, 0.0F);
                keeper.setArenaCenter(new BlockPos(ox, PLAYER_SPAWN_Y, 0), slot.slotIndex);
                keeper.finalizeSpawn(lunar, lunar.getCurrentDifficultyAt(keeper.blockPosition()), MobSpawnType.STRUCTURE, null);
                lunar.addFreshEntity(keeper);
            }
        } else {
            keeper.setArenaCenter(new BlockPos(ox, PLAYER_SPAWN_Y, 0), slot.slotIndex);
        }

        if (keeper != null && (slot.bossUuid == null || !slot.bossUuid.equals(keeper.getUUID()))) {
            slot.bossUuid = keeper.getUUID();
            data.setDirty();
        }
    }

    /** Mark victory immediately so the periodic encounter check cannot spawn another boss. */
    public static void onBossDefeated(ServerLevel lunar, int slotIndex, UUID boss, double x, double z) {
        if (!isInLunarExpanse(lunar)) return;
        LunarSavedData data = LunarSavedData.get(lunar);
        SlotRecord slot = data.slotsByIndex.get(slotIndex);
        long start = lunar.getGameTime();
        boolean trackedVictory = slot != null && slot.built && boss.equals(slot.bossUuid);
        if (slot != null) {
            if (slot.defeated) return;
            slot.defeated = true;
            slot.bossUuid = null;
            slot.collapseStart = start;
            slot.impactX = x;
            slot.impactZ = z;
            data.setDirty();
        }
        for (ServerPlayer player : lunar.players()) {
            if (nearestSlotIndex(player.getX()) == slotIndex) {
                if (trackedVictory) DiamondAdvancements.VICTORY.award(player);
                ModNetworking.sendLunarCollapse(player, slotIndex, start, x, z);
            }
        }

        // Unlock all locked blocks in the linked Aether Diamond Acropolis!
        if (slot != null) {
            ServerLevel source = lunar.getServer().getLevel(slot.sourceDim);
            if (source != null) {
                StarTrials.unlockAcropolis(source, slot.sourceRiftPos);
            }
        }
    }

    private static void syncCollapse(ServerPlayer player, SlotRecord slot) {
        if (slot.defeated && slot.collapseStart >= 0) {
            ModNetworking.sendLunarCollapse(player, slot.slotIndex, slot.collapseStart, slot.impactX, slot.impactZ);
        }
    }

    /** Also called on a later visit if the arena unloaded during the collapse. */
    public static void finishCollapse(ServerLevel lunar, int slotIndex) {
        LunarSavedData data = LunarSavedData.get(lunar);
        SlotRecord slot = data.slotsByIndex.get(slotIndex);
        if (slot != null && (!slot.defeated || slot.collapseStart < 0 || slot.rewardsPlaced)) return;
        int ox = slotOriginX(slotIndex);
        BlockPos portal = new BlockPos(ox, PLAYER_SPAWN_Y, 0);
        if (slot == null && lunar.getBlockState(portal).is(ModRegistries.LUNAR_RETURN_RIFT.get())) return;
        lunar.setBlock(portal, ModRegistries.LUNAR_RETURN_RIFT.get().defaultBlockState(), Block.UPDATE_ALL);
        BlockPos chestPos = portal.east(2);
        lunar.setBlock(chestPos, AetherBlocks.TREASURE_CHEST.get().defaultBlockState()
                .setValue(TreasureChestBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        if (lunar.getBlockEntity(chestPos) instanceof TreasureChestBlockEntity chest) {
            chest.setKind(ModRegistries.DIAMOND_DUNGEON_KIND);
            chest.setLocked(true);
            chest.setLootTable(DiamondAcropolisStructure.DIAMOND_DUNGEON_REWARD_LOOT, lunar.random.nextLong());
        }

        // Keep the key and shards within the rift's pool of light, even on a distant kill.
        for (ItemStack drop : List.of(new ItemStack(ModRegistries.DIAMOND_DUNGEON_KEY.get()),
                new ItemStack(ModRegistries.ASTRAL_DIAMOND_SHARD.get(), 1 + lunar.random.nextInt(2)))) {
            ItemEntity item = new ItemEntity(lunar, ox + 1.5, PLAYER_SPAWN_Y + .3, .5, drop);
            item.setDeltaMovement(Vec3.ZERO);
            lunar.addFreshEntity(item);
        }
        if (slot != null) {
            slot.rewardsPlaced = true;
            data.setDirty();
        }
    }

    private static boolean occupied(ServerLevel lunar, int index) {
        return lunar.players().stream().anyMatch(p -> nearestSlotIndex(p.getX()) == index)
                || PENDING.values().stream().anyMatch(pt -> pt.slotIndex == index);
    }

    // Commit only after a successful transfer. The first return seals the entrance,
    // while the last player takes the exit with them. Removing the base removes all three parts.
    private static void finishReturn(ServerPlayer player, int index) {
        ServerLevel lunar = getLunarLevel(player.serverLevel().getServer());
        if (lunar == null) return;
        LunarSavedData data = LunarSavedData.get(lunar);
        SlotRecord slot = data.slotsByIndex.get(index);
        if (slot == null || !player.level().dimension().equals(slot.sourceDim) || !slot.closeOnReturn()) return;
        ServerLevel source = player.serverLevel();
        data.playerReturns.remove(player.getUUID());
        data.setDirty();
        if (source.getBlockState(slot.sourceRiftPos).is(ModRegistries.ASTRAL_RIFT.get())) {
            source.removeBlock(slot.sourceRiftPos, false);
            source.playSound(null, slot.sourceRiftPos, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, .7F, .85F);
        }
        if (!occupied(lunar, index)) {
            BlockPos exit = new BlockPos(slot.originX(), PLAYER_SPAWN_Y, 0);
            if (lunar.getBlockState(exit).is(ModRegistries.LUNAR_RETURN_RIFT.get())) lunar.removeBlock(exit, false);
        }
        player.displayClientMessage(Component.translatable("message.aether_reforged.diamond_rift_closed"), false);
    }

    /**
     * Resets the linked Lunar Expanse arena for a Rematch Token used inside the Diamond Acropolis.
     */
    public static boolean resetForRematch(ServerLevel source, BlockPos riftPos) {
        ServerLevel lunar = getLunarLevel(source.getServer());
        if (lunar == null) return false;
        LunarSavedData data = LunarSavedData.get(lunar);
        SlotRecord slot = data.findSlotForRift(source.dimension(), riftPos);
        if (slot == null || occupied(lunar, slot.slotIndex)) return false;
        // A closed rift leaves air. Never replace a player's build or spend a token
        // when any of the three portal positions is occupied.
        AstralRiftBlock entrance = ModRegistries.ASTRAL_RIFT.get();
        for (int part = 0; part < 3; part++) {
            BlockState state = source.getBlockState(riftPos.above(part));
            if (!state.isAir() && !(state.is(entrance) && state.getValue(AstralRiftBlock.PART) == part)) return false;
        }
        if (!source.getBlockState(riftPos).is(entrance)
                && !source.setBlock(riftPos, entrance.defaultBlockState(), Block.UPDATE_ALL)) return false;
        entrance.ensureUpperParts(source, riftPos);

        int ox = slot.originX();
        AABB area = new AABB(ox - 88, ARENA_FLOOR_Y - 8, -88, ox + 88, ARENA_FLOOR_Y + 64, 88);
        // Clear any currently-loaded encounter entities immediately AND flag needsEntityPurge so
        // any unloaded boss/projectiles still saved on disk are wiped cleanly upon chunk load!
        RematchTokenItem.clearEncounter(lunar, area, pos -> Math.abs(pos.getX() - ox) <= 88 && Math.abs(pos.getZ()) <= 88);
        // Remove previous victory dais, chest & 3-tall return rift cleanly
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -6; dz <= 4; dz++) {
                for (int dy = 1; dy <= 4; dy++) {
                    lunar.setBlock(new BlockPos(ox + dx, ARENA_FLOOR_Y + dy, dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
        slot.resetEncounter();
        data.playerReturns.values().removeIf(rec -> rec.slotIndex == slot.slotIndex);
        data.setDirty();
        ensureArenaBuilt(lunar, data, slot);
        return true;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        long now = server.getTickCount();
        COOLDOWN_UNTIL.values().removeIf(until -> now >= until);

        if (PENDING.isEmpty()) return;
        Iterator<Map.Entry<UUID, PendingTransition>> it = PENDING.entrySet().iterator();
        while (it.hasNext()) {
            PendingTransition pt = it.next().getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(pt.playerId);
            if (player == null || !player.isAlive()) {
                it.remove();
                continue;
            }
            // Keep player anchored, calm, and protected while the seamless Rift Expansion cutscene plays
            player.setDeltaMovement(Vec3.ZERO);
            player.hurtMarked = true;
            player.fallDistance = 0.0F;
            player.invulnerableTime = Math.max(player.invulnerableTime, 10);
            if (player.position().distanceToSqr(pt.anchorPos) > 0.09) {
                player.connection.teleport(pt.anchorPos.x, pt.anchorPos.y, pt.anchorPos.z,
                        0.0F, 0.0F, EnumSet.of(RelativeMovement.Y_ROT, RelativeMovement.X_ROT));
            }
            pt.ticksRemaining--;
            if (pt.ticksRemaining <= 0) {
                it.remove();
                ServerLevel dest = server.getLevel(pt.targetDim);
                if (dest == null) continue;
                DimensionTransition dt = new DimensionTransition(
                        dest, pt.targetPos, Vec3.ZERO, pt.targetYaw, pt.targetPitch, DimensionTransition.DO_NOTHING);
                ServerPlayer moved = (ServerPlayer) player.changeDimension(dt);
                if (moved != null) {
                    moved.fallDistance = 0.0F;
                    moved.invulnerableTime = Math.max(moved.invulnerableTime, 30);
                }
                if (moved != null && !pt.toLunar && moved.serverLevel() == dest) finishReturn(moved, pt.slotIndex);
                if (moved != null && pt.toLunar) {
                    if (isInLunarExpanse(moved.serverLevel())) {
                        LunarSavedData data = LunarSavedData.get(moved.serverLevel());
                        SlotRecord slot = data.slotsByIndex.get(pt.slotIndex);
                        if (slot != null) {
                            DiamondAdvancements.EXPANSE.award(moved);
                            reconcileEncounterEntities(moved.serverLevel(), data, slot);
                            syncCollapse(moved, slot);
                        }
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!isInLunarExpanse(player.level())) return;

        int slotIdx = nearestSlotIndex(player.getX());
        if (player.tickCount == 1 || player.tickCount % 10 == 0) {
            ServerLevel lunar = player.serverLevel();
            LunarSavedData data = LunarSavedData.get(lunar);
            SlotRecord slot = data.slotsByIndex.get(slotIdx);
            if (slot != null && slot.built) {
                // Someone may have logged out in the arena before the last return.
                // Restore only their way out, never the entrance, loot or boss.
                if (slot.closed) {
                    BlockPos exit = new BlockPos(slot.originX(), PLAYER_SPAWN_Y, 0);
                    if (lunar.isEmptyBlock(exit)) {
                        lunar.setBlock(exit, ModRegistries.LUNAR_RETURN_RIFT.get().defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
                if (slot.defeated && slot.collapseStart >= 0) {
                    if (!slot.rewardsPlaced && lunar.getGameTime() - slot.collapseStart >= VOID_TICK) {
                        finishCollapse(lunar, slotIdx);
                    }
                    if (player.tickCount == 1 || player.tickCount % 40 == 0) syncCollapse(player, slot);
                }
                if (slot.layoutVersion < ARENA_LAYOUT_VERSION) {
                    upgradeArenaToPureMirrorSea(lunar, data, slot);
                }
                reconcileEncounterEntities(lunar, data, slot);
            }
        }
        double ox = slotOriginX(slotIdx) + 0.5;
        double oz = 0.5;

        // Rescue if player ever slips below mirror floor
        if (player.getY() < ARENA_FLOOR_Y - 8) {
            player.fallDistance = 0.0F;
            player.teleportTo(ox, PLAYER_SPAWN_Y + 0.25, -1.0);
            return;
        }

        // Authoritative backup moon-tide horizon barrier matching the smooth client-side Mirror-Sea air wall (R = 44.0)
        if (!player.isCreative() && !player.isSpectator()) {
            double dx = player.getX() - ox;
            double dz = player.getZ() - oz;
            double dist = Math.hypot(dx, dz);
            if (dist > ARENA_PLAY_RADIUS + 0.35) {
                double nx = dx / dist;
                double nz = dz / dist;
                double clamped = ARENA_PLAY_RADIUS - 0.35;
                player.teleportTo(ox + nx * clamped, Math.max(PLAYER_SPAWN_Y + 0.05, player.getY()), oz + nz * clamped);
                if (player.tickCount % 40 == 0) {
                    player.displayClientMessage(Component.translatable("message.aether_reforged.lunar_horizon_edge"), true);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PENDING.clear();
        COOLDOWN_UNTIL.clear();
    }

    // --- SavedData persistence ---
    // Keep encounter progress separate from the permanent rift-to-dimension mapping.
    static class EncounterState {
        boolean built;
        boolean defeated;
        boolean closed;
        long collapseStart = -1L;
        double impactX, impactZ;
        boolean rewardsPlaced;
        int layoutVersion;
        boolean needsEntityPurge;
        @Nullable
        UUID bossUuid;

        boolean closeOnReturn() {
            if (!defeated) return false;
            closed = true;
            return true;
        }

        void resetEncounter() {
            built = defeated = closed = rewardsPlaced = false;
            collapseStart = -1L;
            impactX = impactZ = 0.0;
            needsEntityPurge = true;
            bossUuid = null;
        }

        void loadEncounter(CompoundTag st) {
            built = st.getBoolean("Built");
            defeated = st.getBoolean("Defeated");
            closed = defeated && st.getBoolean("RiftClosed");
            if (defeated && st.contains("CollapseStart")) {
                collapseStart = st.getLong("CollapseStart");
                impactX = st.getDouble("ImpactX");
                impactZ = st.getDouble("ImpactZ");
                rewardsPlaced = st.getBoolean("RewardsPlaced");
            }
            layoutVersion = st.getInt("LayoutVer");
            needsEntityPurge = st.getBoolean("Purge");
            bossUuid = st.hasUUID("BossUuid") ? st.getUUID("BossUuid") : null;
        }

        void saveEncounter(CompoundTag st) {
            st.putBoolean("Built", built);
            st.putBoolean("Defeated", defeated);
            st.putBoolean("RiftClosed", closed);
            if (defeated && collapseStart >= 0) {
                st.putLong("CollapseStart", collapseStart);
                st.putDouble("ImpactX", impactX);
                st.putDouble("ImpactZ", impactZ);
                st.putBoolean("RewardsPlaced", rewardsPlaced);
            }
            st.putInt("LayoutVer", layoutVersion);
            st.putBoolean("Purge", needsEntityPurge);
            if (bossUuid != null) {
                st.putUUID("BossUuid", bossUuid);
            }
        }
    }

    private static final class SlotRecord extends EncounterState {
        long lastReconcileTick = Long.MIN_VALUE;
        final int slotIndex;
        final ResourceKey<Level> sourceDim;
        final BlockPos sourceRiftPos;

        SlotRecord(int slotIndex, ResourceKey<Level> sourceDim, BlockPos sourceRiftPos) {
            this.slotIndex = slotIndex;
            this.sourceDim = sourceDim;
            this.sourceRiftPos = sourceRiftPos;
        }

        int originX() {
            return slotOriginX(slotIndex);
        }

        String riftKey() {
            return sourceDim.location() + "@" + sourceRiftPos.asLong();
        }
    }

    private record ReturnRecord(ResourceKey<Level> dimension, BlockPos pos, int slotIndex) {}

    static boolean alreadyVisited(ServerLevel source, BlockPos pos) {
        ServerLevel lunar = getLunarLevel(source.getServer());
        return lunar != null && LunarSavedData.get(lunar).findSlotForRift(source.dimension(), pos) != null;
    }

    private static final class LunarSavedData extends SavedData {
        final Map<Integer, SlotRecord> slotsByIndex = new HashMap<>();
        final Map<String, SlotRecord> slotsByRift = new HashMap<>();
        final Map<UUID, ReturnRecord> playerReturns = new HashMap<>();
        int nextSlotIndex = 0;

        static LunarSavedData get(ServerLevel lunar) {
            return lunar.getDataStorage().computeIfAbsent(
                    new Factory<>(LunarSavedData::new, LunarSavedData::load, null),
                    SAVED_DATA_NAME);
        }

        @Nullable
        SlotRecord findSlotForRift(ResourceKey<Level> dim, BlockPos pos) {
            return slotsByRift.get(dim.location() + "@" + pos.asLong());
        }

        SlotRecord getOrCreateSlot(ResourceKey<Level> dim, BlockPos pos) {
            String key = dim.location() + "@" + pos.asLong();
            SlotRecord existing = slotsByRift.get(key);
            if (existing != null) return existing;
            SlotRecord created = new SlotRecord(nextSlotIndex++, dim, pos.immutable());
            slotsByIndex.put(created.slotIndex, created);
            slotsByRift.put(key, created);
            setDirty();
            return created;
        }

        void recordPlayerReturn(UUID playerId, ResourceKey<Level> dim, BlockPos pos, int slotIndex) {
            playerReturns.put(playerId, new ReturnRecord(dim, pos.immutable(), slotIndex));
            setDirty();
        }

        static LunarSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
            LunarSavedData data = new LunarSavedData();
            data.nextSlotIndex = tag.getInt("NextSlot");
            ListTag slots = tag.getList("Slots", Tag.TAG_COMPOUND);
            for (int i = 0; i < slots.size(); i++) {
                CompoundTag st = slots.getCompound(i);
                int idx = st.getInt("Idx");
                ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(st.getString("Dim")));
                BlockPos pos = BlockPos.of(st.getLong("Pos"));
                SlotRecord rec = new SlotRecord(idx, dim, pos);
                rec.loadEncounter(st);
                data.slotsByIndex.put(idx, rec);
                data.slotsByRift.put(rec.riftKey(), rec);
            }
            ListTag returns = tag.getList("Returns", Tag.TAG_COMPOUND);
            for (int i = 0; i < returns.size(); i++) {
                CompoundTag rt = returns.getCompound(i);
                UUID id = rt.getUUID("Player");
                ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(rt.getString("Dim")));
                BlockPos pos = BlockPos.of(rt.getLong("Pos"));
                int slotIdx = rt.getInt("Slot");
                data.playerReturns.put(id, new ReturnRecord(dim, pos, slotIdx));
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putInt("NextSlot", nextSlotIndex);
            ListTag slots = new ListTag();
            for (SlotRecord rec : slotsByIndex.values()) {
                CompoundTag st = new CompoundTag();
                st.putInt("Idx", rec.slotIndex);
                st.putString("Dim", rec.sourceDim.location().toString());
                st.putLong("Pos", rec.sourceRiftPos.asLong());
                rec.saveEncounter(st);
                slots.add(st);
            }
            tag.put("Slots", slots);

            ListTag returns = new ListTag();
            for (Map.Entry<UUID, ReturnRecord> e : playerReturns.entrySet()) {
                CompoundTag rt = new CompoundTag();
                rt.putUUID("Player", e.getKey());
                rt.putString("Dim", e.getValue().dimension.location().toString());
                rt.putLong("Pos", e.getValue().pos.asLong());
                rt.putInt("Slot", e.getValue().slotIndex);
                returns.add(rt);
            }
            tag.put("Returns", returns);
            return tag;
        }
    }
}

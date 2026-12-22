package net.xuwu.aetherreforged.worldgen.lunar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.entity.lunar.StarGuardian;
import net.xuwu.aetherreforged.network.ModNetworking;
import net.xuwu.aetherreforged.worldgen.structure.DiamondAcropolisStructure;
import net.xuwu.aetherreforged.worldgen.structure.DiamondCityPlan;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static net.xuwu.aetherreforged.worldgen.lunar.StarCircuit.*;

public final class StarTrials extends SavedData {
    // Slots 0-1 patrol different stories, 2 holds the foundry, 3-5 defend the pool,
    // 6-9 enter from the ceremonial gate and the rear arches.
    public static final java.util.List<BlockPos> SPAWNS = java.util.List.of(
            new BlockPos(-56,-5,-14), new BlockPos(-56,13,-5), new BlockPos(56,13,-5),
            new BlockPos(-4,13,61), new BlockPos(4,13,61), new BlockPos(0,13,71),
            new BlockPos(-3,13,53), new BlockPos(3,13,53), new BlockPos(-5,13,74), new BlockPos(5,13,74));

    private static final class City {
        StarCircuit state;
        final UUID[] owners = new UUID[SPAWNS.size()];
        final long[] missingSince = new long[SPAWNS.size()];
        final Set<ChunkPos> pendingUnlock = new LinkedHashSet<>();
        long nextWave;
        City(StarCircuit state) { this.state = state; }
    }
    private final Map<BlockPos, City> cities = new HashMap<>();

    private static StarTrials get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(StarTrials::new, StarTrials::load, null),
                "aether_reforged_star_trials");
    }

    private City city(ServerLevel level, BlockPos origin) {
        return cities.computeIfAbsent(origin, p -> {
            setDirty();
            return new City(LunarExpanseManager.alreadyVisited(level, p.offset(RIFT)) ? LEGACY_OPEN : SEALED);
        });
    }

    static CompoundTag writeView(StarCircuit state) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Mirrors", state.mirrors());
        tag.putInt("Defeated", state.defeated());
        tag.putBoolean("Started", state.poolStarted());
        tag.putBoolean("ForgePowered", state.forgePowered());
        tag.putLong("Guide", state.guideUntil());
        tag.putLong("Opened", state.openedAt());
        return tag;
    }

    static StarCircuit readView(CompoundTag tag) {
        int defeated = tag.getInt("Defeated");
        // Previously the sentinel alone permanently activated the east node.
        boolean powered = tag.contains("ForgePowered") ? tag.getBoolean("ForgePowered") : (defeated & SENTINEL) != 0;
        return new StarCircuit(tag.getInt("Mirrors"), defeated, tag.getBoolean("Started"),
                tag.getLong("Guide"), tag.getLong("Opened"), powered);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        cities.forEach((pos, city) -> {
            CompoundTag node = writeView(city.state);
            node.putLong("Origin", pos.asLong());
            node.putLong("WaveAt", city.nextWave);
            for (int i=0; i<city.owners.length; i++)
                if (city.owners[i] != null) node.putUUID("Guard"+i, city.owners[i]);
            if (!city.pendingUnlock.isEmpty()) {
                node.putLongArray("PendingUnlock", city.pendingUnlock.stream().mapToLong(ChunkPos::toLong).toArray());
            }
            list.add(node);
        });
        tag.put("Cities", list);
        return tag;
    }

    static StarTrials load(CompoundTag tag, HolderLookup.Provider registries) {
        StarTrials data = new StarTrials();
        for (Tag element : tag.getList("Cities", Tag.TAG_COMPOUND)) {
            CompoundTag node = (CompoundTag) element;
            City city = new City(readView(node));
            city.nextWave = node.getLong("WaveAt");
            for (int i=0; i<city.owners.length; i++)
                if (node.hasUUID("Guard"+i)) city.owners[i] = node.getUUID("Guard"+i);
            for (long pos : node.getLongArray("PendingUnlock")) city.pendingUnlock.add(new ChunkPos(pos));
            data.cities.put(BlockPos.of(node.getLong("Origin")), city);
        }
        return data;
    }

    static void unlockAcropolis(ServerLevel level, BlockPos rift) {
        BlockPos origin = rift.subtract(RIFT);
        StarTrials data = get(level);
        City city = data.city(level, origin);
        // The source dimension can be entirely unloaded while everyone is in the Lunar Expanse.
        ChunkPos first = new ChunkPos(origin.offset(DiamondCityPlan.MIN_X, 0, DiamondCityPlan.MIN_Z));
        ChunkPos last = new ChunkPos(origin.offset(DiamondCityPlan.MAX_X, 0, DiamondCityPlan.MAX_Z));
        ChunkPos.rangeClosed(first, last).forEach(city.pendingUnlock::add);
        data.setDirty();
    }

    private void unlockLoadedChunks(ServerLevel level, BlockPos origin, City city) {
        // Spread the block updates over several ticks. Never generate a distant wing just to unlock it.
        int budget = 4;
        var pending = city.pendingUnlock.iterator();
        while (pending.hasNext() && budget > 0) {
            ChunkPos pos = pending.next();
            var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) continue;
            DiamondAcropolisStructure.unlockChunk(level, origin, chunk);
            pending.remove();
            setDirty();
            budget--;
        }
    }

    // Reuse the existing five chunk-tracked anchors. Neither lookup loads a remote wing.
    public static StarCircuit view(Level level, BlockPos origin) {
        if (level instanceof ServerLevel server) return get(server).city(server, origin).state;
        for (BlockPos p : ANCHORS) {
            BlockPos at = origin.offset(p);
            if (level.hasChunkAt(at) && level.getBlockEntity(at) instanceof DaylightBarrierBlockEntity be
                    && be.isDomeAnchor()) return be.view();
        }
        return SEALED;
    }

    private static void sync(ServerLevel level, BlockPos origin, StarCircuit state) {
        for (BlockPos p : ANCHORS) {
            BlockPos at = origin.offset(p);
            if (level.hasChunkAt(at) && level.getBlockEntity(at) instanceof DaylightBarrierBlockEntity be
                    && be.isDomeAnchor()) be.sync(state);
        }
    }

    private static Component message(String key, Object... args) {
        return Component.translatable("message.aether_reforged.stars." + key, args);
    }

    private static void announce(ServerLevel level, BlockPos origin, String key) {
        for (ServerPlayer player : level.players()) {
            if (player.blockPosition().closerThan(origin.offset(DOME), 115))
                player.displayClientMessage(message(key), false);
        }
    }

    private void change(ServerLevel level, BlockPos origin, City city, StarCircuit state) {
        int gained = state.active() & ~city.state.active();
        if (gained != 0) {
            DiamondAdvancements.trial(level, origin, gained, state.open());
            int n = Integer.numberOfTrailingZeros(gained);
            announce(level, origin, switch(n) { case 0 -> "west"; case 1 -> "east"; default -> "north"; });
            BlockPos nodePos = origin.offset(NODES.get(n));
            Vec3 nodeCenter = Vec3.atCenterOf(nodePos).add(0, 1.8, 0);
            int nodeColor = n == 1 ? 0xFFFFD878 : (n == 0 ? 0xFF7CEEFF : 0xFFD88CFF);
            ModNetworking.broadcastTelegraph(level, ModNetworking.TelegraphKind.LUNAR_BITS,
                    nodeCenter, nodeCenter, 4.2F, 22, nodeColor);
            ModNetworking.broadcastTelegraph(level, ModNetworking.TelegraphKind.LUNAR_WAVE,
                    Vec3.atCenterOf(nodePos), Vec3.atCenterOf(nodePos), 8.0F, 18, nodeColor);
            level.playSound(null, nodePos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.8F, 1.25F);
            if (state.open()) {
                state = state.unlock(level.getGameTime());
                announce(level, origin, "open");
                Vec3 riftCenter = Vec3.atCenterOf(origin.offset(RIFT)).add(0, 1.2, 0);
                ModNetworking.broadcastTelegraph(level, ModNetworking.TelegraphKind.LUNAR_WAVE,
                        riftCenter, riftCenter, 12.0F, 26, 0xFFFFD878);
                ModNetworking.broadcastTelegraph(level, ModNetworking.TelegraphKind.LUNAR_BITS,
                        riftCenter, riftCenter, 5.5F, 26, 0xFF88F4FF);
                ModNetworking.broadcastCameraShake(level, riftCenter, 0.72F, 22);
                level.playSound(null, nodePos, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 0.65F, 1.65F);
            }
        }
        city.state = state;
        setDirty();
        sync(level, origin, state);
    }

    static boolean canEnter(ServerPlayer player, BlockPos rift) {
        ServerLevel level = player.serverLevel();
        BlockPos origin = rift.subtract(RIFT);
        StarTrials data = get(level);
        City city = data.city(level, origin);
        if (city.state.open()) return true;
        int mask = city.state.active();
        var names = Component.empty();
        for (int i=0; i<3; i++) if ((mask & (1<<i)) == 0)
            names.append("  ").append(message(i == 1 && city.state.needsPower() ? "furnaces" : "node"+i));
        player.displayClientMessage(message("locked", 3-Integer.bitCount(mask), names), true);
        level.playSound(null, rift, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1, 0.72F);
        data.change(level, origin, city, city.state.guide(level.getGameTime()+360));
        return false;
    }

    static void use(ServerPlayer player, BlockPos at) {
        ServerLevel level = player.serverLevel();
        if (!AetherTimeHelper.isNight(level)) {
            player.displayClientMessage(Component.translatable("message.aether_reforged.diamond_rift_daylight"), true);
            return;
        }
        for (BlockPos center : DaylightDomeManager.getActiveDomes(level)) {
            BlockPos origin = center.subtract(DOME);
            BlockPos rel = at.subtract(origin);
            int i = MIRRORS.indexOf(rel);
            if (i < 0 && !rel.equals(POOL)) continue;
            StarTrials data = get(level);
            City city = data.city(level, origin);
            StarCircuit state = city.state;
            if ((state.active() & (i<0 ? 4 : 1)) != 0) {
                player.displayClientMessage(message("lit"), true);
                return;
            }
            if (level.getDifficulty() == Difficulty.PEACEFUL && (i < 0 || !state.cleared(PATROL))) {
                player.displayClientMessage(message("peaceful"), true);
                return;
            }
            if (i < 0) {
                if (!state.poolStarted()) {
                    data.change(level, origin, city, state.startPool());
                    Vec3 poolCenter = Vec3.atCenterOf(at).add(0, 0.6, 0);
                    ModNetworking.broadcastTelegraph(level, ModNetworking.TelegraphKind.LUNAR_WAVE,
                            poolCenter, poolCenter, 7.0F, 18, 0xFFD88CFF);
                    ModNetworking.broadcastTelegraph(level, ModNetworking.TelegraphKind.LUNAR_BITS,
                            poolCenter.add(0, 0.6, 0), poolCenter.add(0, 0.6, 0), 2.8F, 16, 0xFFD88CFF);
                    level.playSound(null, at, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.6F, 0.7F);
                }
                player.displayClientMessage(message("wave", city.state.poolWave()), true);
            } else if (!state.cleared(PATROL)) {
                player.displayClientMessage(message(state.cleared(1) ? "upper" : "lower"), true);
            } else {
                StarCircuit next = state.turn(i);
                data.change(level, origin, city, next);
                Vec3 mirrorPos = Vec3.atCenterOf(at).add(0, 1.15, 0);
                ModNetworking.broadcastTelegraph(level, ModNetworking.TelegraphKind.LUNAR_BITS,
                        mirrorPos, mirrorPos, 1.4F, 10, next.linked() > i ? 0xFFFFD878 : 0xFF7CEEFF);
                level.playSound(null, at, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1, 0.8F+0.25F*next.linked());
                player.displayClientMessage(message("rotate", i+1, message("dir_"+next.exit(i).getName()), next.linked()), true);
            }
            return;
        }
    }

    private static boolean burning(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return false;
        var state = level.getBlockState(pos);
        return state.is(Blocks.BLAST_FURNACE) && state.getValue(AbstractFurnaceBlock.LIT);
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        boolean maintenance = level.getGameTime() % 10 == 0;
        for (BlockPos center : DaylightDomeManager.getActiveDomes(level)) {
            BlockPos origin = center.subtract(DOME);
            StarTrials data = get(level);
            City city = data.city(level, origin);
            // Even one tick of overlap counts. No block reads before the kill or after activation.
            if (city.state.needsPower()) {
                StarCircuit next = city.state.checkFurnaces(origin, pos -> burning(level, pos));
                if (next != city.state) data.change(level, origin, city, next);
            }
            if (!maintenance) continue;
            sync(level, origin, city.state);
            if (!city.pendingUnlock.isEmpty()) data.unlockLoadedChunks(level, origin, city);
            if (city.state.open() || !AetherTimeHelper.isNight(level)) continue;
            boolean west = false, east = false, pool = false;
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator() || !p.isAlive()) continue;
                BlockPos rel = p.blockPosition().subtract(origin);
                if (rel.getY() >= -7 && rel.getY() <= 24 && Math.abs(rel.getZ()+10) <= 16) {
                    west |= Math.abs(rel.getX()+56) <= 16;
                    east |= Math.abs(rel.getX()-56) <= 15 && rel.getY() >= 12;
                }
                pool |= Math.abs(rel.getX()) <= 21 && rel.getY() >= 12 && rel.getY() < 27 && Math.abs(rel.getZ()-64) <= 22;
            }
            if (west && (city.state.active() & 1)==0) retrofit(level, origin, true);
            if (pool && !city.state.poolStarted()) retrofit(level, origin, false);
            if (level.getDifficulty() == Difficulty.PEACEFUL) continue;
            if (west) data.spawn(level, origin, city, PATROL);
            if (east) data.spawn(level, origin, city, SENTINEL);
            if (pool && city.state.poolWave() != 0 && level.getGameTime() >= city.nextWave)
                data.spawn(level, origin, city, city.state.poolWave() == 1 ? FIRST : SECOND);
        }
    }

    // Pre-trial cities have empty lectern sites and a single locked glass pool keystone.
    private static void retrofit(ServerLevel level, BlockPos origin, boolean west) {
        if (!west) {
            BlockPos at = origin.offset(POOL);
            if (level.hasChunkAt(at) && level.getBlockState(at).is(ModRegistries.LOCKED_CELESTIAL_CRYSTAL_GLASS.get()))
                level.setBlock(at, ModRegistries.POOL_ALTAR.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            return;
        }
        for (BlockPos p : MIRRORS) {
            BlockPos at = origin.offset(p);
            if (!level.hasChunkAt(at) || !level.isEmptyBlock(at) || level.isEmptyBlock(at.below())) continue;
            level.setBlock(at, ModRegistries.STAR_MIRROR.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            if (p.getY() < 0) for (int y=11; y<=12; y++) {
                BlockPos lens = at.atY(origin.getY()+y);
                var block = level.getBlockState(lens);
                if (block.is(ModRegistries.LOCKED_ASTRAL_DIAMOND_STONE.get())
                        || block.is(ModRegistries.LOCKED_DIAMOND_PILLAR_TOP.get())
                        || block.is(ModRegistries.LOCKED_LIGHT_ASTRAL_DIAMOND_STONE.get()))
                    level.setBlock(lens, ModRegistries.LOCKED_CELESTIAL_CRYSTAL_GLASS.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private void spawn(ServerLevel level, BlockPos origin, City city, int mask) {
        for (int i=0; i<SPAWNS.size(); i++) {
            if ((mask & (1<<i)) == 0 || city.state.cleared(1<<i)) continue;
            BlockPos pos = origin.offset(SPAWNS.get(i));
            if (!level.isPositionEntityTicking(pos)) continue;
            if (city.owners[i] != null) {
                if (level.getEntity(city.owners[i]) != null) {
                    city.missingSince[i] = 0;
                    continue;
                }
                // Wait for entity chunks to finish loading. A replacement invalidates the old UUID.
                if (city.missingSince[i] == 0) city.missingSince[i] = level.getGameTime();
                if (level.getGameTime()-city.missingSince[i] < 120) continue;
            }
            StarGuardian mob = ModRegistries.STAR_GUARDIAN.get().create(level);
            if (mob == null) continue;
            mob.bind(origin, i);
            if (!level.noCollision(mob) || !level.addFreshEntity(mob)) continue;
            city.owners[i] = mob.getUUID();
            city.missingSince[i] = 0;
            setDirty();
            if (i == 2) announce(level, origin, "sentinel");
        }
    }

    public static boolean owns(ServerLevel level, BlockPos origin, int slot, UUID uuid) {
        City city = get(level).cities.get(origin);
        return city != null && slot >= 0 && slot < city.owners.length && uuid.equals(city.owners[slot]);
    }

    public static boolean killed(ServerLevel level, BlockPos origin, int slot, UUID uuid) {
        if (!owns(level, origin, slot, uuid)) return false;
        StarTrials data = get(level);
        City city = data.cities.get(origin);
        city.owners[slot] = null;
        StarCircuit next = city.state.defeated(slot);
        if (slot == 2) announce(level, origin, "energy");
        if (slot < 2 && next.cleared(PATROL)) announce(level, origin, "solve");
        if (city.state.poolWave() == 1 && next.poolWave() == 2) {
            city.nextWave = level.getGameTime()+50;
            announce(level, origin, "ambush");
            level.playSound(null, origin.offset(POOL), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 1.5F, 1.25F);
        }
        data.change(level, origin, city, next);
        return true;
    }
}

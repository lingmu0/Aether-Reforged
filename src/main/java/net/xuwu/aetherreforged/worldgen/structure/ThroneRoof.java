package net.xuwu.aetherreforged.worldgen.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** The upper shell belongs to separate pieces. Replaying those would reset unrelated rooms. */
public final class ThroneRoof extends SavedData {
    private static final Set<String> AETHER_MATERIALS = Set.of(
            "holystone", "holystone_bricks", "pillar", "pillar_top",
            "angelic_stone", "light_angelic_stone", "locked_angelic_stone", "locked_light_angelic_stone",
            "trapped_angelic_stone", "trapped_light_angelic_stone",
            "angelic_stairs", "angelic_slab", "angelic_wall",
            "quicksoil_glass", "quicksoil_glass_pane");
    private static final Set<String> REFORGED_MATERIALS = Set.of(
            "locked_quicksoil_glass", "locked_pillar", "locked_pillar_top",
            "locked_angelic_stairs", "locked_angelic_slab", "locked_angelic_wall");
    private static final Set<String> VANILLA_MATERIALS = Set.of("gold_block", "glowstone");
    private final Map<Long, Map<BlockState, LongOpenHashSet>> rooms = new HashMap<>();

    private static ThroneRoof get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(ThroneRoof::new, ThroneRoof::load, null),
                "aether_reforged_throne_roof");
    }

    private static long key(AABB room) {
        return BlockPos.containing(room.minX, room.minY, room.minZ).asLong();
    }

    public static void remember(ServerLevel level, AABB room, BlockPos pos, BlockState state) {
        Recorder recorder = beginRemember(level, room);
        recorder.remember(pos, state);
        recorder.finish();
    }

    public static Recorder beginRemember(ServerLevel level, AABB room) {
        return new Recorder(level, room);
    }

    public static final class Recorder {
        private final ServerLevel level;
        private final AABB room;
        private final long roomKey;
        private ThroneRoof data;
        private Map<BlockState, LongOpenHashSet> roomMap;
        private boolean dirty;

        private Recorder(ServerLevel level, AABB room) {
            this.level = level;
            this.room = room;
            this.roomKey = key(room);
        }

        public void remember(BlockPos pos, BlockState state) {
            if (pos.getY() < room.maxY || pos.getX() < room.minX || pos.getX() >= room.maxX
                    || pos.getZ() < room.minZ || pos.getZ() >= room.maxZ) return;
            var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            boolean allowed = (id.getNamespace().equals("aether") && AETHER_MATERIALS.contains(id.getPath()))
                    || (id.getNamespace().equals("aether_reforged") && REFORGED_MATERIALS.contains(id.getPath()))
                    || (id.getNamespace().equals("minecraft") && VANILLA_MATERIALS.contains(id.getPath()));
            if (!allowed) return;
            if (this.data == null) {
                this.data = get(this.level);
                this.roomMap = this.data.rooms.computeIfAbsent(this.roomKey, ignored -> new HashMap<>());
            }
            if (this.roomMap.computeIfAbsent(state, ignored -> new LongOpenHashSet()).add(pos.asLong())) {
                this.dirty = true;
            }
        }

        public void finish() {
            if (this.dirty && this.data != null) {
                this.data.setDirty();
                this.dirty = false;
            }
        }
    }

    public static void restore(ServerLevel level, AABB room) {
        ThroneRoof data = get(level);
        var missing = data.rooms.remove(key(room));
        if (missing == null) return;
        missing.forEach((state, positions) -> positions.forEach((long packed) -> {
            BlockPos pos = BlockPos.of(packed);
            if (level.isEmptyBlock(pos)) level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }));
        data.setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag layers = new ListTag();
        rooms.forEach((room, blocks) -> blocks.forEach((state, positions) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Room", room);
            entry.put("State", NbtUtils.writeBlockState(state));
            entry.putLongArray("Blocks", positions.toLongArray());
            layers.add(entry);
        }));
        tag.put("Layers", layers);
        return tag;
    }

    private static ThroneRoof load(CompoundTag tag, HolderLookup.Provider registries) {
        ThroneRoof data = new ThroneRoof();
        var blocks = registries.lookupOrThrow(Registries.BLOCK);
        for (Tag layer : tag.getList("Layers", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) layer;
            BlockState state = NbtUtils.readBlockState(blocks, entry.getCompound("State"));
            data.rooms.computeIfAbsent(entry.getLong("Room"), ignored -> new HashMap<>())
                    .put(state, new LongOpenHashSet(entry.getLongArray("Blocks")));
        }
        return data;
    }
}

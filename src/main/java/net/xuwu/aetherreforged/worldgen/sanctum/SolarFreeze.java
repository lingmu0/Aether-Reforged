package net.xuwu.aetherreforged.worldgen.sanctum;

import com.aetherteam.aether.block.AetherBlocks;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** One encounter. Preload only template chunks, bucket the actual hot blocks by distance from the pupil. */
public final class SolarFreeze {
    private static final TicketType<Integer> TICKET = TicketType.create("solar_freeze", Integer::compareTo);
    private final ServerLevel level;
    private final int ox, oz;
    private final List<ChunkPos> chunks;
    private final LongArrayList[] shells = new LongArrayList[256];
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private int requested, scanned, shell, index;
    private boolean braziersOut;

    public SolarFreeze(ServerLevel level, int x, int z) {
        this.level = level;
        ox = x;
        oz = z;
        chunks = new ArrayList<>(Footprint.CHUNKS.size());
        for (ChunkPos p : Footprint.CHUNKS) chunks.add(new ChunkPos((x >> 4) + p.x, (z >> 4) + p.z));
        for (int i = 0; i < shells.length; i++) shells[i] = new LongArrayList();
    }

    private static final class Footprint {
        static final Set<ChunkPos> CHUNKS = new LinkedHashSet<>();
        static {
            var data = SolarSanctumArenaLoader.load();
            var keys = new it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet();
            for (int i = 0; i < data.runLen.length; i++) {
                int x = data.runRelX[i];
                for (int cx = x >> 4; cx <= (x + data.runLen[i] - 1) >> 4; cx++)
                    keys.add(ChunkPos.asLong(cx, data.runRelZ[i] >> 4));
            }
            keys.forEach((long k) -> CHUNKS.add(new ChunkPos(k)));
        }
    }

    public void prepare() {
        for (int i = 0; i < 6 && requested < chunks.size() && requested - scanned < 20; i++)
            level.getChunkSource().addRegionTicket(TICKET, chunks.get(requested++), 0, ox);
        for (int i = 0; i < 6 && scanned < requested; i++) {
            ChunkPos pos = chunks.get(scanned);
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) break;
            collect(chunk);
            scanned++;
        }
    }

    public static BlockState frozen(BlockState state) {
        if (state.is(Blocks.MAGMA_BLOCK)) return Blocks.BLUE_ICE.defaultBlockState();
        if (state.is(Blocks.LAVA)) return Blocks.PACKED_ICE.defaultBlockState();
        if (state.is(Blocks.NETHERRACK)) return AetherBlocks.ICESTONE.get().defaultBlockState();
        if (state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)) return Blocks.AIR.defaultBlockState();
        if (state.is(Blocks.REDSTONE_LAMP) && state.getValue(BlockStateProperties.LIT))
            return state.setValue(BlockStateProperties.LIT, false);
        return null;
    }

    private void collect(LevelChunk chunk) {
        for (int s = 0; s < chunk.getSections().length; s++) {
            var section = chunk.getSection(s);
            int bottom = chunk.getSectionYFromSectionIndex(s) << 4;
            if (bottom > 192 || bottom < -16 || section.hasOnlyAir() || !section.maybeHas(b -> frozen(b) != null)) continue;
            for (int i = 0; i < 4096; i++) {
                int x = i & 15, z = i >> 4 & 15, y = i >> 8;
                if (frozen(section.getBlockState(x, y, z)) == null) continue;
                int dx = chunk.getPos().getBlockX(x) - ox, dz = chunk.getPos().getBlockZ(z) - oz;
                int wy = bottom + y;
                if (dx < -99 || dx > 99 || dz < -101 || dz > 99 || wy < -13 || wy > 192) continue;
                int r = (int) Math.sqrt(dx * dx + (dz + 92) * (dz + 92) + (wy - 92) * (wy - 92));
                shells[r].add(BlockPos.asLong(ox + dx, wy, oz + dz));
            }
        }
    }

    public int radius() { return shell; }

    public boolean advance() {
        if (scanned < chunks.size()) return false;
        int budget = 1280;
        int max = Math.min(shells.length, shell + 4);
        long until = System.nanoTime() + 4_000_000;
        while (shell < max) {
            LongArrayList band = shells[shell];
            while (index < band.size()) {
                cursor.set(band.getLong(index++));
                var replacement = frozen(level.getBlockState(cursor));
                if (replacement != null) {
                    int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
                    if (replacement.is(Blocks.REDSTONE_LAMP)) {
                        // The template has seven powered lamps. Prevent later neighbor updates from relighting them.
                        for (var face : net.minecraft.core.Direction.values()) {
                            BlockPos source = cursor.relative(face);
                            if (level.getBlockState(source).is(Blocks.REDSTONE_BLOCK))
                                level.setBlock(source, Blocks.PACKED_ICE.defaultBlockState(), flags);
                        }
                    }
                    level.setBlock(cursor, replacement, flags);
                }
                if (--budget <= 0 || (budget % 64 == 0 && System.nanoTime() >= until)) return false;
            }
            shell++;
            index = 0;
        }
        if (shell >= 92 && !braziersOut) {
            braziersOut = true;
            // Four braziers are block displays. The pupil is the only item display.
            for (int i = 0; i < SolarSanctumArenaLoader.load().displayCount; i++) {
                var entity = level.getEntity(SolarSanctumArenaLoader.displayId(ox, oz, i));
                if (entity instanceof Display.BlockDisplay) entity.discard();
            }
        }
        if (shell < shells.length) return false;
        SolarSanctumArenaLoader.removePupil(level, ox, oz);
        return true;
    }

    public void release() {
        for (int i = 0; i < requested; i++)
            level.getChunkSource().removeRegionTicket(TICKET, chunks.get(i), 0, ox);
        requested = 0;
    }
}

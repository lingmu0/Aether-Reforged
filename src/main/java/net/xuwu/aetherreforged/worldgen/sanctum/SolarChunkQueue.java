package net.xuwu.aetherreforged.worldgen.sanctum;

import net.minecraft.world.level.ChunkPos;

import java.util.Comparator;
import java.util.TreeMap;

/** Short-lived queue for a single arrival. Retains positions, never packets or chunks. */
final class SolarChunkQueue {
    private final TreeMap<ChunkPos, Runnable> pending;
    private ChunkPos sending;

    SolarChunkQueue(int centerX, int centerZ) {
        pending = new TreeMap<>(Comparator
                .comparingInt((ChunkPos pos) -> Math.max(Math.abs(pos.x - centerX), Math.abs(pos.z - centerZ)))
                .thenComparingInt(pos -> Math.abs(pos.x - centerX) + Math.abs(pos.z - centerZ))
                .thenComparingLong(ChunkPos::toLong));
    }

    boolean defer(ChunkPos pos, Runnable send) {
        if (pos.equals(sending)) return false;
        pending.put(pos, send);
        return true;
    }

    void forget(ChunkPos pos) {
        pending.remove(pos);
    }

    void flush(int limit) {
        for (int n = Math.min(limit, pending.size()); n > 0 && !pending.isEmpty(); n--) {
            var next = pending.pollFirstEntry();
            sending = next.getKey();
            try {
                next.getValue().run();
            } finally {
                sending = null;
            }
        }
    }
}

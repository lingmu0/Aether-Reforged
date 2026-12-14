package net.xuwu.aetherreforged.worldgen.sanctum;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

public final class SolarEntryTest {
    public static void verify() {
        // Forge's standalone verifier has no bootstrapped dimension registry.
        var pit = new BlockPos(-1066, 69, 205);
        var cleared = new SolarSanctumManager.SlotRecord(0, null, pit, pit.above(), 1, true);
        var fresh = new SolarSanctumManager.SlotRecord(1, null, pit.east(256), pit.above(), 1, false);
        if (!cleared.sealed() || fresh.sealed()) throw new AssertionError("Incorrect pit state");
        cleared.beginRematch();
        if (cleared.sealed()) throw new AssertionError("Rematch did not reopen");

        var pending = new java.util.HashMap<ChunkPos, String>();
        var sameCoords = new ChunkPos(-1, 1);
        pending.put(sameCoords, "source");
        int removed = SolarChunkSending.separate(pending, () -> {
            if (!pending.isEmpty()) throw new AssertionError("Old dimension still queued");
            pending.put(sameCoords, "destination");
        }, () -> false);
        if (removed != 1 || !"destination".equals(pending.get(sameCoords)))
            throw new AssertionError("Lost destination at overlapping coordinates");
        SolarChunkSending.separate(pending, () -> {}, () -> true);
        if (!"destination".equals(pending.get(sameCoords))) throw new AssertionError("Cancelled transfer lost packets");

        var queue = new SolarChunkQueue(-1, 1);
        var sent = new java.util.ArrayList<ChunkPos>();
        for (int x = 4; x >= -4; x--) for (int z = 4; z >= -4; z--) {
            var pos = new ChunkPos(x - 1, z + 1);
            queue.defer(pos, () -> { throw new AssertionError("Duplicate"); });
            queue.defer(pos, () -> {
                if (queue.defer(pos, () -> {})) throw new AssertionError("Requeued during send");
                sent.add(pos);
            });
        }
        var ignored = new ChunkPos(3, 5);
        queue.forget(ignored);
        queue.flush(9);
        if (sent.size() != 9 || !sent.get(0).equals(new ChunkPos(-1, 1))
                || sent.stream().anyMatch(c -> Math.abs(c.x + 1) > 1 || Math.abs(c.z - 1) > 1))
            throw new AssertionError("Shaft must arrive first");
        queue.flush(6);
        if (sent.size() != 15) throw new AssertionError("Quota exceeded");
        queue.flush(Integer.MAX_VALUE);
        if (sent.size() != 80 || sent.contains(ignored) || sent.stream().distinct().count() != 80)
            throw new AssertionError("Incorrect final tracking set");
    }
}

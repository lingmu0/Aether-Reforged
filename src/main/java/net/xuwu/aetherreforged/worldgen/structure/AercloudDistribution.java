package net.xuwu.aetherreforged.worldgen.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

import java.util.Map;
import java.util.Set;

public final class AercloudDistribution {
    private AercloudDistribution() {}

    /** Aether has already created an empty bucket for every occupied chunk.
     * Iterating its linked set once preserves the original per-bucket insertion order. */
    public static void distribute(Map<ChunkPos, Set<BlockPos>> chunks, Set<BlockPos> positions) {
        for (BlockPos pos : positions) {
            chunks.get(new ChunkPos(pos)).add(pos);
        }
    }
}

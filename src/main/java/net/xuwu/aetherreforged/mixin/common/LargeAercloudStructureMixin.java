package net.xuwu.aetherreforged.mixin.common;

import com.aetherteam.aether.world.structure.LargeAercloudStructure;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.xuwu.aetherreforged.worldgen.structure.AercloudDistribution;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

@Mixin(value = LargeAercloudStructure.class, remap = false)
public abstract class LargeAercloudStructureMixin {
    // Only replace the copy-and-filter pass. The second forEach creates the pieces in RNG order.
    @WrapWithCondition(method = "generatePieces(Lnet/minecraft/world/level/levelgen/structure/pieces/StructurePiecesBuilder;"
            + "Lnet/minecraft/world/level/levelgen/structure/Structure$GenerationContext;"
            + "Lnet/minecraft/world/level/levelgen/feature/stateproviders/BlockStateProvider;II)V",
            at = @At(value = "INVOKE", ordinal = 0, target = "Ljava/util/Map;forEach(Ljava/util/function/BiConsumer;)V"),
            require = 0, remap = false)
    private static boolean aetherReforged$partition(Map<ChunkPos, Set<BlockPos>> chunks,
            BiConsumer<ChunkPos, Set<BlockPos>> original, @Local(ordinal = 0) Set<BlockPos> positions) {
        // Leave a pre-partitioned map to Aether or any other worldgen mod.
        for (Set<BlockPos> bucket : chunks.values()) {
            if (!bucket.isEmpty()) return true;
        }
        AercloudDistribution.distribute(chunks, positions);
        return false;
    }
}

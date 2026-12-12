package net.xuwu.aetherreforged.mixin.common;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** Retain vanilla tracking, ordering, acknowledgements and quota accounting on both server types. */
@Mixin(PlayerChunkSender.class)
abstract class PlayerChunkSenderMixin {
    @Unique
    private static final String aetherreforged$COLLECT = "collectChunksToSend(Lnet/minecraft/server/level/ChunkMap;"
            + "Lnet/minecraft/world/level/ChunkPos;)Ljava/util/List;";
    @Unique
    private int aetherreforged$pitBatchLimit;

    @WrapOperation(
            method = "sendNextChunks(Lnet/minecraft/server/level/ServerPlayer;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/PlayerChunkSender;" + aetherreforged$COLLECT),
            require = 0
    )
    private List<LevelChunk> aetherreforged$paceArrival(PlayerChunkSender sender, ChunkMap map, ChunkPos center,
                                                       Operation<List<LevelChunk>> original, ServerPlayer player) {
        this.aetherreforged$pitBatchLimit = SolarSanctumManager.pitArrivalChunkLimit(player);
        try {
            return original.call(sender, map, center);
        } finally {
            this.aetherreforged$pitBatchLimit = 0;
        }
    }

    // The integrated server normally bypasses the quota and emits every ready chunk at once.
    @ModifyExpressionValue(method = aetherreforged$COLLECT, require = 0,
            at = @At(value = "FIELD", target = "Lnet/minecraft/server/network/PlayerChunkSender;memoryConnection:Z"))
    private boolean aetherreforged$useQuotaDuringArrival(boolean memory) {
        return memory && this.aetherreforged$pitBatchLimit == 0;
    }

    @ModifyExpressionValue(method = aetherreforged$COLLECT, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;floor(F)I"))
    private int aetherreforged$capArrivalQuota(int quota) {
        return this.aetherreforged$pitBatchLimit == 0 ? quota : Math.min(quota, this.aetherreforged$pitBatchLimit);
    }
}

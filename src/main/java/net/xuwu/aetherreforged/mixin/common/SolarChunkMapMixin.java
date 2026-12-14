package net.xuwu.aetherreforged.mixin.common;

import com.llamalad7.mixinextras.injector.WrapWithCondition;
import net.minecraft.network.protocol.Packet;
import net.minecraftforge.fml.ModList;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.20.1 counterpart of the 1.21.1 PlayerChunkSender arrival quota. */
@Mixin(ChunkMap.class)
abstract class SolarChunkMapMixin {
    @Shadow private int viewDistance;
    @Shadow protected abstract void updateChunkTracking(ServerPlayer player, ChunkPos pos,
            MutableObject<ClientboundLevelChunkWithLightPacket> packet, boolean wasWatching, boolean watching);

    @Inject(method = "playerLoadedChunk(Lnet/minecraft/server/level/ServerPlayer;Lorg/apache/commons/lang3/mutable/MutableObject;Lnet/minecraft/world/level/chunk/LevelChunk;)V",
            at = @At("HEAD"), cancellable = true)
    private void aetherreforged$defer(ServerPlayer player, MutableObject<ClientboundLevelChunkWithLightPacket> packet,
                                      LevelChunk chunk, CallbackInfo ci) {
        if (chunk.getLevel() != player.level() || !SolarSanctumManager.isInSolarSanctum(player.level())) return;
        ChunkPos pos = chunk.getPos();
        if (SolarSanctumManager.deferArrivalChunk(player, pos, () -> {
            ChunkPos center = player.chunkPosition();
            if (ChunkMap.isChunkInRange(pos.x, pos.z, center.x, center.z, viewDistance)) {
                // Re-resolve the ticking chunk, its light and its entities when actually sent.
                updateChunkTracking(player, pos, new MutableObject<>(), false, true);
            }
        })) ci.cancel();
    }

    // Already ordered and paced at the end of the tick. A second queue would hold
    // these snapshots back while vanilla continues sending entity and light updates.
    @WrapWithCondition(method = "playerLoadedChunk(Lnet/minecraft/server/level/ServerPlayer;Lorg/apache/commons/lang3/mutable/MutableObject;Lnet/minecraft/world/level/chunk/LevelChunk;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;trackChunk(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/network/protocol/Packet;)V"))
    private boolean aetherreforged$sendOnce(ServerPlayer player, ChunkPos pos, Packet<?> packet) {
        if (SolarSanctumManager.pitArrivalChunkLimit(player) == 0 || !ModList.get().isLoaded("chunksending")) return true;
        player.connection.send(packet);
        return false;
    }

    @Inject(method = "updateChunkTracking(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/ChunkPos;Lorg/apache/commons/lang3/mutable/MutableObject;ZZ)V",
            at = @At("HEAD"))
    private void aetherreforged$unwatch(ServerPlayer player, ChunkPos pos,
                                        MutableObject<ClientboundLevelChunkWithLightPacket> packet,
                                        boolean wasWatching, boolean watching, CallbackInfo ci) {
        if (wasWatching && !watching && SolarSanctumManager.isInSolarSanctum(player.level())) {
            SolarSanctumManager.forgetArrivalChunk(player, pos);
        }
    }
}

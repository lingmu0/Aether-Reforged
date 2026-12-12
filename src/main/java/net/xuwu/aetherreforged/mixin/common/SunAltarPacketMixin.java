package net.xuwu.aetherreforged.mixin.common;

import com.aetherteam.aether.network.packet.serverbound.SunAltarUpdatePacket;
import com.aetherteam.aether.attachment.AetherDataAttachments;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

@Mixin(value = SunAltarUpdatePacket.class, remap = false)
abstract class SunAltarPacketMixin {
    // The original block and packet both retain their player whitelist checks.
    @Redirect(method = "execute(Lcom/aetherteam/aether/network/packet/serverbound/SunAltarUpdatePacket;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V", at = @At(value = "INVOKE", target = "Ljava/util/List;contains(Ljava/lang/Object;)Z"))
    private static boolean reforged$allowDimension(List<?> dimensions, Object dimension) {
        return true;
    }

    @Redirect(method = "execute(Lcom/aetherteam/aether/network/packet/serverbound/SunAltarUpdatePacket;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;setDayTime(J)V"))
    private static void reforged$updateSharedClock(ServerLevel level, long time) {
        if (level.hasData(AetherDataAttachments.AETHER_TIME)) {
            var clock = level.getData(AetherDataAttachments.AETHER_TIME);
            if (clock.isEternalDay()) {
                clock.setEternalDay(false);
                clock.setShouldWait(false);
                clock.updateEternalDay(level);
            }
            if (!clock.isTimeSynced()) {
                clock.setDayTime(time);
                return;
            }
        }
        level.setDayTime(time);
        // DerivedLevelData delegates reads to the overworld and ignores writes.
        if (level.getDayTime() != time && level != level.getServer().overworld()) {
            level.getServer().overworld().setDayTime(time);
        }
    }
}

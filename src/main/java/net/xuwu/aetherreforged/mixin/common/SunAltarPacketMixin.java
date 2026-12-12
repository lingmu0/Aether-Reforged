package net.xuwu.aetherreforged.mixin.common;

import com.aetherteam.aether.network.packet.serverbound.SunAltarUpdatePacket;
import com.aetherteam.aether.capability.time.AetherTime;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

@Mixin(value = SunAltarUpdatePacket.class, remap = false)
abstract class SunAltarPacketMixin {
    // The original block and packet both retain their player whitelist checks.
    @Redirect(method = "execute(Lnet/minecraft/world/entity/player/Player;)V", at = @At(value = "INVOKE", target = "Ljava/util/List;contains(Ljava/lang/Object;)Z"))
    private boolean reforged$allowDimension(List<?> dimensions, Object dimension) {
        return true;
    }

    @Redirect(method = "execute(Lnet/minecraft/world/entity/player/Player;)V", at = @At(value = "INVOKE", remap = true, target = "Lnet/minecraft/server/level/ServerLevel;setDayTime(J)V"))
    private void reforged$updateSharedClock(ServerLevel level, long time) {
        AetherTime.get(level).ifPresent(clock -> {
            if (clock.getEternalDay()) {
                clock.setEternalDay(false);
                clock.updateEternalDay();
            }
            clock.setDayTime(time);
        });
        level.setDayTime(time);
        // DerivedLevelData delegates reads to the overworld and ignores writes.
        if (level.getDayTime() != time && level != level.getServer().overworld()) {
            level.getServer().overworld().setDayTime(time);
        }
    }
}

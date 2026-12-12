package net.xuwu.aetherreforged.mixin.client;

import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.network.protocol.game.ClientboundBossEventPacket;
import net.xuwu.aetherreforged.client.hud.ReforgedBossHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BossHealthOverlay.class)
abstract class BossHealthOverlayMixin {
    @Inject(method = "update(Lnet/minecraft/network/protocol/game/ClientboundBossEventPacket;)V", at = @At("TAIL"))
    private void aetherreforged$onBossEventUpdated(ClientboundBossEventPacket packet, CallbackInfo ci) {
        ReforgedBossHud.onBossEventUpdated(packet);
    }

    @Inject(method = "reset()V", at = @At("TAIL"))
    private void aetherreforged$onBossEventsReset(CallbackInfo ci) {
        ReforgedBossHud.clearAll();
    }
}

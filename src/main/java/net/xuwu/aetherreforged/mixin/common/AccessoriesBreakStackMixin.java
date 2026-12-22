package net.xuwu.aetherreforged.mixin.common;

import io.wispforest.accessories.api.AccessoriesAPI;
import io.wispforest.accessories.api.slot.SlotReference;
import net.xuwu.aetherreforged.compat.AccessoryMode;
import net.xuwu.aetherreforged.compat.curios.CuriosSlotReference;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AccessoriesAPI.class, remap = false)
public abstract class AccessoriesBreakStackMixin {
    @Inject(
            method = "breakStack(Lio/wispforest/accessories/api/slot/SlotReference;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void aetherReforged$broadcastCurioBreak(SlotReference reference, CallbackInfo ci) {
        if (!AccessoryMode.enabled()) return;
        if (CuriosSlotReference.tryBroadcastBreak(reference)) {
            ci.cancel();
        }
    }
}

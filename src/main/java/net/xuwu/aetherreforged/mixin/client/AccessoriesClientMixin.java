package net.xuwu.aetherreforged.mixin.client;

import io.wispforest.accessories.client.AccessoriesClient;
import net.xuwu.aetherreforged.compat.AccessoryMode;
import net.xuwu.aetherreforged.client.compat.AetherCurioRenderers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AccessoriesClient.class, remap = false)
public abstract class AccessoriesClientMixin {
    @Inject(method = "initLayer()V", at = @At("HEAD"), cancellable = true)
    private static void aetherReforged$disableAccessoriesInventoryButton(CallbackInfo ci) {
        if (!AccessoryMode.enabled()) return;
        ci.cancel();
    }

    @Inject(method = "attemptToOpenScreen(Z)Z", at = @At("HEAD"), cancellable = true)
    private static void aetherReforged$redirectAccessoriesKeybindToCurios(
            boolean unused, CallbackInfoReturnable<Boolean> cir) {
        if (!AccessoryMode.enabled()) return;
        cir.setReturnValue(AetherCurioRenderers.openCuriosScreen());
    }
}

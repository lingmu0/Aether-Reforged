package net.xuwu.aetherreforged.mixin.client;

import com.aetherteam.aether.AetherConfig;
import com.aetherteam.aether.client.AetherKeys;
import com.aetherteam.aether.client.event.hooks.GuiHooks;
import net.minecraft.client.Minecraft;
import net.xuwu.aetherreforged.compat.AccessoryMode;
import net.xuwu.aetherreforged.client.compat.AetherCurioRenderers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = GuiHooks.class, remap = false)
public abstract class AetherGuiHooksMixin {
    @Inject(method = "isAccessoryButtonEnabled()Z", at = @At("HEAD"), cancellable = true)
    private static void aetherReforged$hideAetherAccessoriesButton(CallbackInfoReturnable<Boolean> cir) {
        if (!AccessoryMode.enabled()) return;
        cir.setReturnValue(false);
    }

    @Inject(method = "openAccessoryMenu()V", at = @At("HEAD"), cancellable = true)
    private static void aetherReforged$openCuriosInstead(CallbackInfo ci) {
        if (!AccessoryMode.enabled()) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null
                && minecraft.getOverlay() == null
                && minecraft.screen == null
                && !AetherConfig.CLIENT.disable_accessory_button.get()
                && AetherKeys.OPEN_ACCESSORY_INVENTORY.consumeClick()) {
            if (minecraft.gameMode != null && minecraft.gameMode.isServerControlledInventory()) {
                minecraft.player.sendOpenInventory();
            } else {
                AetherCurioRenderers.openCuriosScreen();
            }
        }
        ci.cancel();
    }
}

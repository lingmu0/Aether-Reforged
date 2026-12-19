package net.xuwu.aetherreforged.mixin.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.xuwu.aetherreforged.client.vfx.SeamlessSolarTransferScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    // NeoForge calls its dimension screen factory twice. Suppress only the forced
    // setLevel frame. The later wait screen retains the live level-ready supplier.
    @WrapWithCondition(method = "updateScreenAndTick(Lnet/minecraft/client/gui/screens/Screen;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"))
    private boolean aetherreforged$showProgress(Minecraft minecraft, Screen screen) {
        return !(screen instanceof ReceivingLevelScreen
                && (SeamlessSolarTransferScreen.enteringSanctum(minecraft)
                || net.xuwu.aetherreforged.client.vfx.AstralRiftTransition.isSuppressingLoadingScreen(minecraft)));
    }

    @WrapWithCondition(method = "updateScreenAndTick(Lnet/minecraft/client/gui/screens/Screen;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runTick(Z)V"))
    private boolean aetherreforged$renderForcedFrame(Minecraft minecraft, boolean advanceGameTime, Screen requested) {
        return !(requested instanceof ReceivingLevelScreen
                && (SeamlessSolarTransferScreen.enteringSanctum(minecraft)
                || net.xuwu.aetherreforged.client.vfx.AstralRiftTransition.isSuppressingLoadingScreen(minecraft)));
    }
}

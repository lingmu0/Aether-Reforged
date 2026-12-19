package net.xuwu.aetherreforged.mixin.client;

import com.llamalad7.mixinextras.injector.WrapWithCondition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.Screen;
import net.xuwu.aetherreforged.client.vfx.SeamlessSolarTransferScreen;
import net.xuwu.aetherreforged.client.vfx.SolarPortalRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @WrapWithCondition(method = "runTick(Z)V", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runAllTasks()V"))
    private boolean aetherreforged$paceArrival(Minecraft minecraft) {
        return !SolarPortalRenderer.drainArrivalTasks(minecraft);
    }

    // Forge 1.20.1 opens a ProgressScreen ("connect.joining") in setLevel
    // before the later ReceivingLevelScreen. Keep sound/camera cleanup intact.
    @WrapWithCondition(method = "updateScreenAndTick(Lnet/minecraft/client/gui/screens/Screen;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"))
    private boolean aetherreforged$showProgress(Minecraft minecraft, Screen screen) {
        return !(screen instanceof ProgressScreen
                && (SeamlessSolarTransferScreen.enteringSanctum(minecraft)
                || net.xuwu.aetherreforged.client.vfx.AstralRiftTransition.isSuppressingLoadingScreen(minecraft)));
    }

    @WrapWithCondition(method = "updateScreenAndTick(Lnet/minecraft/client/gui/screens/Screen;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runTick(Z)V"))
    private boolean aetherreforged$renderForcedFrame(Minecraft minecraft, boolean advanceGameTime, Screen requested) {
        return !(requested instanceof ProgressScreen
                && (SeamlessSolarTransferScreen.enteringSanctum(minecraft)
                || net.xuwu.aetherreforged.client.vfx.AstralRiftTransition.isSuppressingLoadingScreen(minecraft)));
    }
}

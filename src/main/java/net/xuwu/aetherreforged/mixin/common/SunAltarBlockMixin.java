package net.xuwu.aetherreforged.mixin.common;

import com.aetherteam.aether.block.utility.SunAltarBlock;
import com.aetherteam.aether.attachment.AetherTimeAttachment;
import org.spongepowered.asm.mixin.injection.Redirect;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SunAltarBlock.class, remap = false)
abstract class SunAltarBlockMixin {
    @Redirect(method = "useWithoutItem(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/BlockHitResult;)"
            + "Lnet/minecraft/world/InteractionResult;", at = @At(value = "INVOKE",
            target = "Lcom/aetherteam/aether/attachment/AetherTimeAttachment;isEternalDay()Z"))
    private boolean reforged$allowClockSelection(AetherTimeAttachment clock) {
        return false;
    }

    @Inject(method = "canControlDimension(Lnet/minecraft/world/level/Level;)Z", at = @At("HEAD"), cancellable = true)
    private void reforged$allDimensions(Level level, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(true);
    }
}

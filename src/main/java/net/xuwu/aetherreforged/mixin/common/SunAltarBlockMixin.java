package net.xuwu.aetherreforged.mixin.common;

import com.aetherteam.aether.block.utility.SunAltarBlock;
import com.aetherteam.aether.capability.time.AetherTime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(SunAltarBlock.class)
abstract class SunAltarBlockMixin {
    @Redirect(method = "use(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;", at = @At(value = "INVOKE", target = "Ljava/util/List;contains(Ljava/lang/Object;)Z", remap = false))
    private boolean reforged$allowDimension(java.util.List<?> dimensions, Object dimension) { return true; }

    @Redirect(method = "use(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;", at = @At(value = "INVOKE", target = "Lcom/aetherteam/aether/capability/time/AetherTime;getEternalDay()Z", remap = false))
    private boolean reforged$allowClockSelection(AetherTime clock) { return false; }
}

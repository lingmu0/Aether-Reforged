package net.xuwu.aetherreforged.mixin.common;

import com.aetherteam.aether.event.hooks.AbilityHooks;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AbilityHooks.ToolHooks.class, remap = false)
abstract class AetherToolEfficiencyMixin {
    @Inject(method = "reduceToolEffectiveness(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/item/ItemStack;F)F",
            at = @At("HEAD"), cancellable = true)
    private static void reforged$preserveMiningSpeed(Player player, BlockState block, ItemStack stack,
                                                     float speed, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(speed);
    }
}

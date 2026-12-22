package net.xuwu.aetherreforged.mixin.common;

import com.aetherteam.aether.mixin.AetherMixinHooks;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.xuwu.aetherreforged.compat.AccessoryMode;
import net.xuwu.aetherreforged.compat.curios.AetherCuriosBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AetherMixinHooks.class, remap = false)
public abstract class AetherMixinHooksCuriosMixin {
    @Inject(
            method = "isCapeVisible(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/item/ItemStack;",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void aetherReforged$capeFromCurios(LivingEntity livingEntity, CallbackInfoReturnable<ItemStack> cir) {
        if (!AccessoryMode.enabled()) return;
        ItemStack cape = AetherCuriosBridge.findVisibleCapeInCurios(livingEntity);
        if (!cape.isEmpty()) {
            cir.setReturnValue(cape);
        }
    }
}

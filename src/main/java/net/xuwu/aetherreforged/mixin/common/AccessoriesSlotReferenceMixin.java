package net.xuwu.aetherreforged.mixin.common;

import io.wispforest.accessories.api.slot.SlotReference;
import net.minecraft.world.item.ItemStack;
import net.xuwu.aetherreforged.compat.AccessoryMode;
import net.xuwu.aetherreforged.compat.curios.CuriosSlotReference;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SlotReference.class, remap = false)
public interface AccessoriesSlotReferenceMixin {
    @Shadow
    String slotName();

    @Inject(method = "isValid()Z", at = @At("HEAD"), cancellable = true)
    private void aetherReforged$curiosIsValid(CallbackInfoReturnable<Boolean> cir) {
        if (!AccessoryMode.enabled()) return;
        if (CuriosSlotReference.isCuriosSlotName(this.slotName())) {
            cir.setReturnValue(((SlotReference) (Object) this).entity() != null);
        }
    }

    @Inject(method = "getStack()Lnet/minecraft/world/item/ItemStack;", at = @At("HEAD"), cancellable = true)
    private void aetherReforged$curiosGetStack(CallbackInfoReturnable<ItemStack> cir) {
        if (!AccessoryMode.enabled()) return;
        if (CuriosSlotReference.isCuriosSlotName(this.slotName())) {
            ItemStack stack = CuriosSlotReference.getStack((SlotReference) (Object) this);
            cir.setReturnValue(stack != null ? stack : ItemStack.EMPTY);
        }
    }

    @Inject(method = "setStack(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void aetherReforged$curiosSetStack(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!AccessoryMode.enabled()) return;
        if (CuriosSlotReference.isCuriosSlotName(this.slotName())) {
            cir.setReturnValue(CuriosSlotReference.setStack((SlotReference) (Object) this, stack));
        }
    }
}

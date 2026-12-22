package net.xuwu.aetherreforged.mixin.common;

import com.aetherteam.aether.item.EquipmentUtil;
import io.wispforest.accessories.api.slot.SlotEntryReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.xuwu.aetherreforged.compat.AccessoryMode;
import net.xuwu.aetherreforged.compat.curios.AetherCuriosBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

@Mixin(value = EquipmentUtil.class, remap = false)
public abstract class AetherEquipmentUtilMixin {
    @Inject(
            method = "findFirstAccessory(Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Predicate;)Ljava/util/Optional;",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void aetherReforged$findFirstInCurios(
            LivingEntity entity, Predicate<ItemStack> predicate, CallbackInfoReturnable<Optional<SlotEntryReference>> cir) {
        if (!AccessoryMode.enabled()) return;
        Optional<SlotEntryReference> found = AetherCuriosBridge.findFirstInCurios(entity, predicate);
        if (found.isPresent()) {
            cir.setReturnValue(found);
        }
    }

    @Inject(
            method = "getAccessories(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/Item;)Ljava/util/List;",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void aetherReforged$getAllInCurios(
            LivingEntity entity, Item item, CallbackInfoReturnable<List<SlotEntryReference>> cir) {
        if (!AccessoryMode.enabled()) return;
        List<SlotEntryReference> found = AetherCuriosBridge.findAllInCurios(entity, item);
        if (!found.isEmpty()) {
            cir.setReturnValue(found);
        }
    }
}

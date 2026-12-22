package net.xuwu.aetherreforged.mixin.common;

import com.aetherteam.aether.item.combat.abilities.armor.PhoenixArmor;
import io.wispforest.accessories.api.slot.SlotEntryReference;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.xuwu.aetherreforged.compat.AccessoryMode;
import net.xuwu.aetherreforged.compat.curios.CuriosSlotReference;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PhoenixArmor.class, remap = false)
public interface AetherPhoenixArmorMixin {
    @Inject(
            method = "breakPhoenixGloves(Lnet/minecraft/world/entity/LivingEntity;Lio/wispforest/accessories/api/slot/SlotEntryReference;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void aetherReforged$quenchPhoenixGlovesInCurios(
            LivingEntity entity, SlotEntryReference slotEntry, ItemStack equippedStack, CallbackInfo ci) {
        if (!AccessoryMode.enabled()) return;
        if (CuriosSlotReference.isCuriosSlotName(slotEntry.reference().slotName())) {
            ItemStack obsidianGloves = new ItemStack(equippedStack.getItemHolder(), 1, slotEntry.stack().getComponentsPatch());
            CuriosSlotReference.setStack(slotEntry.reference(), obsidianGloves);
            if (entity instanceof ServerPlayer serverPlayer) {
                CriteriaTriggers.INVENTORY_CHANGED.trigger(serverPlayer, serverPlayer.getInventory(), obsidianGloves);
            }
            ci.cancel();
        }
    }
}

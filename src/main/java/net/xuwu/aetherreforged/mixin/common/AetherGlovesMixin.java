package net.xuwu.aetherreforged.mixin.common;

import com.aetherteam.aether.item.accessories.gloves.GlovesItem;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.xuwu.aetherreforged.combat.AetherGear;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Adjust the native glove value so switching accessory backends never stacks another bonus. */
@Mixin(value = GlovesItem.class, remap = false)
abstract class AetherGlovesMixin {
    @ModifyExpressionValue(method = {"getDamage()D",
            "getDynamicModifiers(Lnet/minecraft/world/item/ItemStack;Lio/wispforest/accessories/api/slot/SlotReference;Lio/wispforest/accessories/api/attributes/AccessoryAttributeBuilder;)V"},
            at = @At(value = "FIELD", target = "Lcom/aetherteam/aether/item/accessories/gloves/GlovesItem;damage:D"))
    private double aetherReforged$gloveDamage(double base) {
        var id = BuiltInRegistries.ITEM.getKey((Item) (Object) this);
        return id.getNamespace().equals("aether") ? base + AetherGear.gloveBonus(id.getPath()) : base;
    }
}

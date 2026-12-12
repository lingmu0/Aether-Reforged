package net.xuwu.aetherreforged.mixin.common;

import com.aetherteam.aether.event.hooks.AbilityHooks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AbilityHooks.WeaponHooks.class, remap = false)
abstract class AetherCombatEquipmentMixin {
    // Both hooks receive the damage after any preceding modifiers. Armor has its own independent penalty.
    @Inject(method = {
            "reduceWeaponEffectiveness(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/Entity;F)F",
            "reduceArmorEffectiveness(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/Entity;F)F"
    }, at = @At("HEAD"), cancellable = true)
    private static void reforged$preserveDamage(LivingEntity victim, Entity attacker, float damage,
                                                CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(damage);
    }
}

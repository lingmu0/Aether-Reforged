package net.xuwu.aetherreforged.mixin.common;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.PickaxeItem;
import net.xuwu.aetherreforged.core.AetherReforgedConfig;
import net.xuwu.aetherreforged.entity.slider.RemasteredSliderEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class PlayerPickaxeMixin {
    // Only the primary hit in Player.attack, never thorns, sweep, damage callbacks or offhand projectiles.
    @WrapOperation(method = "attack(Lnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean aetherReforged$pickaxeStrike(Entity target, DamageSource source, float amount, Operation<Boolean> hit) {
        Player player = (Player) (Object) this;
        if (target instanceof RemasteredSliderEntity && source.getEntity() == player && source.getDirectEntity() == player
                && source.is(DamageTypes.PLAYER_ATTACK) && player.getMainHandItem().getItem() instanceof PickaxeItem) {
            amount *= AetherReforgedConfig.SLIDER_PICKAXE_MULTIPLIER.get().floatValue();
        }
        return hit.call(target, source, amount);
    }
}

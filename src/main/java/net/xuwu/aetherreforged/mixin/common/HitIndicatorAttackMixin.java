package net.xuwu.aetherreforged.mixin.common;

import net.minecraft.world.damagesource.DamageTypes;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.xuwu.aetherreforged.combat.RemasteredBossEntity;
import net.xuwu.aetherreforged.core.AetherReforgedConfig;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.misanthropy.hit_indicator.server.AttackInterceptor", remap = false)
abstract class HitIndicatorAttackMixin {
    @Inject(method = "onLivingAttack(Lnet/neoforged/neoforge/event/entity/living/LivingIncomingDamageEvent;)V",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void reforged$preserveAttackTiming(LivingIncomingDamageEvent event, CallbackInfo ci) {
        if (!AetherReforgedConfig.hitIndicatorCompatEnabled()) return;
        // These skills already resolve on an animation frame. Replaying them via doHurtTarget
        // loses their damage, area hits and knockback. Leave ordinary minion attacks alone.
        var source = event.getSource();
        var attacker = source.getDirectEntity();
        if (attacker != source.getEntity()
                || !(attacker instanceof RemasteredBossEntity<?> || attacker instanceof ValkyrieGuardEntity)) return;
        if (source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MAGIC)
                || source.is(DamageTypes.FALL) || source.is(DamageTypes.IN_FIRE)) {
            ci.cancel();
        }
    }
}

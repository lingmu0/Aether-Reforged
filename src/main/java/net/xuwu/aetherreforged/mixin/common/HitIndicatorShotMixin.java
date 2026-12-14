package net.xuwu.aetherreforged.mixin.common;

import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.xuwu.aetherreforged.combat.RemasteredBossEntity;
import net.xuwu.aetherreforged.core.AetherReforgedConfig;
import net.xuwu.aetherreforged.entity.slider.SliderStonePlateEntity;
import net.xuwu.aetherreforged.entity.sunspirit.SunFrostOrbEntity;
import net.xuwu.aetherreforged.entity.sunspirit.SunSolarFireballEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieFeatherBladeEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieHeavenSpearEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieThunderOrbEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.misanthropy.hit_indicator.server.ShotInterceptor", remap = false)
abstract class HitIndicatorShotMixin {
    @Inject(method = "onEntityJoin(Lnet/neoforged/neoforge/event/entity/EntityJoinLevelEvent;)V",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void reforged$preserveShotTiming(EntityJoinLevelEvent event, CallbackInfo ci) {
        if (!AetherReforgedConfig.hitIndicatorCompatEnabled()) return;
        // The indicator queues one shot per shooter and re-aims it from the shooter's head.
        // Preserve scripted origins and volleys. Players also use the feather projectile.
        if (!(event.getEntity() instanceof Projectile shot)) return;
        if (!(shot instanceof ValkyrieFeatherBladeEntity || shot instanceof ValkyrieHeavenSpearEntity
                || shot instanceof ValkyrieThunderOrbEntity || shot instanceof SliderStonePlateEntity
                || shot instanceof SunFrostOrbEntity || shot instanceof SunSolarFireballEntity)) return;
        var owner = shot.getOwner();
        if (owner instanceof RemasteredBossEntity<?> || owner instanceof ValkyrieGuardEntity) {
            ci.cancel();
        }
    }
}

package net.xuwu.aetherreforged.combat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.xuwu.aetherreforged.compat.AccessoryMode;
import net.xuwu.aetherreforged.core.AetherReforgedConfig;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.entity.lunar.AstralLunarisEntity;
import net.xuwu.aetherreforged.entity.slider.RemasteredSliderEntity;
import net.xuwu.aetherreforged.entity.sunspirit.LegendarySunSpiritEntity;
import net.xuwu.aetherreforged.entity.valkyrie.RemasteredValkyrieQueenEntity;

public final class BossCombatEvents {
    private BossCombatEvents() {}

    private static AetherReforgedConfig.Protection rules(Entity attacker) {
        if (attacker instanceof AstralLunarisEntity) return AetherReforgedConfig.DIAMOND;
        if (attacker instanceof RemasteredSliderEntity) return AetherReforgedConfig.SLIDER;
        if (attacker instanceof RemasteredValkyrieQueenEntity) return AetherReforgedConfig.QUEEN;
        if (attacker instanceof LegendarySunSpiritEntity) return AetherReforgedConfig.SUN;
        return null;
    }

    @SubscribeEvent
    public static void onMinionJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof com.aetherteam.aether.entity.monster.dungeon.FireMinion minion
                && minion.targetSelector.getAvailableGoals().stream().noneMatch(g -> g.getGoal() instanceof BossTargets.KeepMobTargetGoal)) {
            minion.targetSelector.addGoal(0, new BossTargets.KeepMobTargetGoal(minion));
        }
    }

    @SubscribeEvent
    public static void onAttack(LivingIncomingDamageEvent event) {
        Entity attacker = event.getSource().getEntity();
        var rules = rules(attacker);
        if (rules == null || attacker == event.getEntity() || !rules.percentEnabled.get()
                || event.getAmount() <= 0 || event.getSource().is(RemasteredValkyrieQueenEntity.EXCALIBUR_DAMAGE)) return;
        event.setAmount(event.getAmount() + event.getEntity().getMaxHealth() * rules.percent.get().floatValue());
    }

    @SubscribeEvent
    public static void afterHit(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof RemasteredValkyrieQueenEntity queen)
                || event.getNewDamage() <= 0 || event.getEntity() == queen || !queen.isAlive()
                || !queen.isBossFight() || queen.level().isClientSide() || !AetherReforgedConfig.QUEEN_SUSTAIN.get()) return;
        var grace = ModRegistries.VALKYRIE_GRACE;
        var old = queen.getEffect(grace);
        int stacks = Math.min(AetherReforgedConfig.QUEEN_MAX_STACKS.get(), old == null ? 1 : old.getAmplifier() + 2);
        queen.addEffect(new MobEffectInstance(grace, AetherReforgedConfig.QUEEN_BUFF_TICKS.get(), stacks - 1, false, false, true));
        queen.heal(queen.getMaxHealth() * stacks * AetherReforgedConfig.QUEEN_HEAL_PER_STACK.get().floatValue());
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LegendarySunSpiritEntity.restoreUpdraftFlightIfTagged(player, false);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LegendarySunSpiritEntity.restoreUpdraftFlightIfTagged(player, false);
            if (AccessoryMode.enabled()) {
                net.xuwu.aetherreforged.compat.curios.AetherCuriosBridge.migrateLegacyAccessories(player);
            } else if (AccessoryMode.missingCurios()) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                        "message.aether_reforged.curios_missing"));
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LegendarySunSpiritEntity.restoreUpdraftFlightIfTagged(player, false);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LegendarySunSpiritEntity.restoreUpdraftFlightIfTagged(player, false);
        }
    }
}

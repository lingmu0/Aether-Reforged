package net.xuwu.aetherreforged.combat;

import com.aetherteam.aether.item.EquipmentUtil;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.network.ModNetworking;

import java.util.Map;
import java.util.WeakHashMap;

import static net.xuwu.aetherreforged.core.AetherReforgedConfig.*;

public final class DawnwingDash {
    private static final String FULL_AT = "AetherReforgedDawnwingFullAt";
    private static final Map<ServerPlayer, DawnwingDash> STATES = new WeakHashMap<>();
    private long lastRequest = Long.MIN_VALUE;
    private long nextDash;
    private long protectedUntil;
    private boolean equipped;
    private net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
    private int lastMax;
    private int lastCooldown;

    private static boolean worn(ServerPlayer player) {
        return !player.isSpectator() && player.isAlive()
                && EquipmentUtil.hasCurio(player, ModRegistries.DAWNWING_CHARM.get());
    }

    private static int debt(ServerPlayer player, long now, int max, int cooldown) {
        return (int) Math.min((long) max * cooldown, Math.max(0L, player.getPersistentData().getLong(FULL_AT) - now));
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        // Only probe equipment periodically. Every dash request is checked again immediately.
        if (player.tickCount % 5 != 0 && player.tickCount != 1) return;
        DawnwingDash state = STATES.computeIfAbsent(player, ignored -> new DawnwingDash());
        boolean equipped = worn(player);
        int max = DASH_CHARGES.get(), cooldown = DASH_COOLDOWN.get();
        if (state.equipped == equipped && (!equipped || (state.lastMax == max && state.lastCooldown == cooldown
                && state.dimension == player.level().dimension() && player.tickCount % 100 != 0))) return;
        state.dimension = player.level().dimension();
        state.equipped = equipped;
        state.lastMax = max;
        state.lastCooldown = cooldown;
        if (!equipped) state.protectedUntil = 0;
        ModNetworking.syncDash(player, equipped ? max : 0, cooldown,
                debt(player, player.level().getGameTime(), max, cooldown), Vec3.ZERO);
    }

    public static void request(ServerPlayer player, int left, int forward) {
        if (left < -1 || left > 1 || forward < -1 || forward > 1) return;
        DawnwingDash state = STATES.computeIfAbsent(player, ignored -> new DawnwingDash());
        long now = player.level().getGameTime();
        if (state.lastRequest == now || now < state.nextDash) return;
        state.lastRequest = now;
        if (player.isPassenger() || player.isSleeping() || player.isSwimming() || !worn(player)) return;
        int max = DASH_CHARGES.get(), cooldown = DASH_COOLDOWN.get();
        int debt = debt(player, now, max, cooldown);
        if (DashMeter.charges(max, cooldown, debt) == 0) return;

        Vec3 motion = DashMeter.displacement(left, forward, player.getYRot(), DASH_DISTANCE.get());
        player.getPersistentData().putLong(FULL_AT, now + debt + cooldown);
        state.nextDash = now + DashMeter.DURATION;
        state.protectedUntil = now + DASH_INVULNERABLE.get();
        player.causeFoodExhaustion(0.1F);
        ModNetworking.syncDash(player, max, cooldown, debt + cooldown, motion);
    }

    @SubscribeEvent
    public static void protect(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        DawnwingDash state = STATES.get(player);
        if (state != null && player.level().getGameTime() < state.protectedUntil && worn(player)) {
            event.setCanceled(true);
        }
    }
}

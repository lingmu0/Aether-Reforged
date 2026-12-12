package net.xuwu.aetherreforged.combat;

import com.aetherteam.aether.entity.monster.dungeon.FireMinion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.xuwu.aetherreforged.entity.slider.LittleSliderEntity;
import net.xuwu.aetherreforged.entity.slider.RemasteredSliderEntity;
import net.xuwu.aetherreforged.entity.sunspirit.LegendarySunSpiritEntity;
import net.xuwu.aetherreforged.entity.sunspirit.RemasteredSunSpiritEntity;
import net.xuwu.aetherreforged.entity.valkyrie.RemasteredValkyrieQueenEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity;

import javax.annotation.Nullable;
import java.util.EnumSet;

/** Separate area damage from aggro. A bystander can be hit without starting an encounter. */
public final class BossTargets {
    private BossTargets() {}

    private static int faction(Entity entity) {
        if (entity instanceof RemasteredSliderEntity || entity instanceof LittleSliderEntity) return 1;
        if (entity instanceof RemasteredValkyrieQueenEntity || entity instanceof ValkyrieGuardEntity) return 2;
        if (entity instanceof LegendarySunSpiritEntity || entity instanceof RemasteredSunSpiritEntity
                || entity instanceof FireMinion) return 3;
        return 0;
    }

    public static boolean canHit(@Nullable Entity owner, @Nullable LivingEntity victim) {
        if (owner == null || victim == null || owner == victim || victim.level() != owner.level()
                || !victim.isAlive() || victim.isSpectator() || victim instanceof ArmorStand
                || victim instanceof Player player && player.isCreative() || owner.isAlliedTo(victim)) return false;
        int side = faction(owner);
        return side == 0 || side != faction(victim);
    }

    public static boolean projectileCanHit(@Nullable Entity owner, Entity target) {
        // The player whistle shares the Queen's projectile and keeps vanilla projectile collision.
        return !(owner instanceof RemasteredBossEntity<?> || owner instanceof ValkyrieGuardEntity)
                || !(target instanceof LivingEntity living) || canHit(owner, living);
    }

    public static boolean hasMobTarget(Mob owner) {
        LivingEntity current = owner.getTarget();
        return !(current instanceof Player) && canHit(owner, current);
    }

    public static boolean engaged(Mob owner, LivingEntity target) {
        return canHit(owner, target) && (target instanceof Player || target == owner.getTarget()
                || target == owner.getLastHurtByMob() || target instanceof Mob mob && mob.getTarget() == owner);
    }

    /** Respect the current target (including one assigned by another mod) before nearby players. */
    @Nullable
    public static LivingEntity acquire(Mob owner, AABB bounds) {
        LivingEntity current = owner.getTarget();
        if (canHit(owner, current) && bounds.intersects(current.getBoundingBox())) return current;
        LivingEntity next = owner.getLastHurtByMob();
        if (!canHit(owner, next) || !bounds.intersects(next.getBoundingBox())) {
            next = null;
            double best = Double.MAX_VALUE;
            for (LivingEntity candidate : owner.level().getEntitiesOfClass(LivingEntity.class, bounds,
                    entity -> engaged(owner, entity))) {
                double distance = owner.distanceToSqr(candidate);
                if (distance < best) {
                    best = distance;
                    next = candidate;
                }
            }
        }
        if (current != next) owner.setTarget(next);
        // A target-change event may have cancelled or redirected that assignment.
        LivingEntity selected = owner.getTarget();
        return canHit(owner, selected) && bounds.intersects(selected.getBoundingBox()) ? selected : null;
    }

    /** Lock only the vanilla target selector. Movement and attack goals still run normally. */
    public static final class KeepMobTargetGoal extends Goal {
        private final Mob mob;
        private LivingEntity pending;

        public KeepMobTargetGoal(Mob mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override public boolean canUse() {
            pending = hasMobTarget(mob) ? mob.getTarget() : null;
            return pending != null;
        }

        @Override public void start() {
            // Stopping NearestAttackableTargetGoal can clear the already assigned target.
            if (mob.getTarget() == null && canHit(mob, pending)) mob.setTarget(pending);
            pending = null;
        }

        @Override public boolean canContinueToUse() { return hasMobTarget(mob); }
    }
}

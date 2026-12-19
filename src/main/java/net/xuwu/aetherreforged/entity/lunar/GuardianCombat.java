package net.xuwu.aetherreforged.entity.lunar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static net.xuwu.aetherreforged.entity.lunar.GuardianSkill.*;

/** Server collision and damage for one guardian. A cast can hit any given player at most once. */
final class GuardianCombat {
    private final StarGuardian mob;
    private final Set<UUID> struck = new HashSet<>();

    GuardianCombat(StarGuardian mob) {
        this.mob = mob;
    }

    static Vec3 flat(Vec3 v) {
        return new Vec3(v.x, 0, v.z);
    }

    private HitResult clip(Vec3 from, Vec3 to) {
        return mob.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
    }

    private boolean clear(Vec3 from, Vec3 to) {
        return clip(from, to).getType() == HitResult.Type.MISS;
    }

    /** Lock a floor point even if the victim is jumping during the tell. */
    Vec3 ground(Vec3 feet) {
        HitResult floor = clip(feet.add(0, 0.1, 0), feet.add(0, -6, 0));
        return floor.getType() == HitResult.Type.MISS ? feet : floor.getLocation();
    }

    /** Sample the full body and its footing when locking a destination and when taking a step. */
    Vec3 reachable(Vec3 displacement) {
        Vec3 start = mob.position();
        Vec3 last = start;
        AABB body = mob.getBoundingBox();
        int steps = (int) Math.ceil(displacement.length() * 4);
        for (int i = 1; i <= steps; ++i) {
            Vec3 offset = displacement.scale((double) i / steps);
            Vec3 next = start.add(offset);
            if (!mob.level().hasChunkAt(BlockPos.containing(next))
                    || (mob.trialBound() && next.distanceToSqr(Vec3.atBottomCenterOf(mob.home())) > 22 * 22)
                    || !mob.level().noCollision(mob, body.move(offset))
                    || clear(next.add(0, 0.05, 0), next.add(0, -0.3, 0))) break;
            last = next;
        }
        return last;
    }

    void step(Vec3 displacement) {
        Vec3 allowed = reachable(flat(displacement)).subtract(mob.position());
        mob.move(MoverType.SELF, allowed);
    }

    static Vec3 lanceRay(Vec3 center, int index) {
        // Vec3.yRot rounds the negative and positive bearings differently in the float lookup table.
        double angle = Math.toRadians((index - LANCE.primaryRay()) * LANCE_STEP_DEGREES);
        double sin = Math.sin(angle), cos = Math.cos(angle);
        return new Vec3(center.x * cos + center.z * sin, center.y, center.z * cos - center.x * sin);
    }

    void lock(GuardianSkill skill, Vec3 aim) {
        struck.clear();
        if (skill == LANCE) {
            Vec3 from = mob.origin().add(0, 2.55, 0);
            Vec3 center = aim.subtract(from).normalize().scale(24);
            for (int i = 0; i < skill.rayCount(); i++) {
                Vec3 ray = lanceRay(center, i);
                mob.setRay(i, from, clip(from, from.add(ray)).getLocation());
            }
        } else if (skill == REFRACT) {
            Vec3 center = mob.origin().add(0, 1.55, 0);
            Vec3 right = new Vec3(-mob.forward().z, 0, mob.forward().x);
            for (int i = 0; i < skill.rayCount(); ++i) {
                Vec3 offset = right.scale(i == 0 ? -2.25 : 2.25);
                HitResult side = clip(center, center.add(offset));
                Vec3 from = center.lerp(side.getLocation(), side.getType() == HitResult.Type.MISS ? 1 : 0.9);
                Vec3 ray = aim.subtract(from).normalize().scale(24);
                mob.setRay(i, from, clip(from, from.add(ray)).getLocation());
            }
        }
    }

    record LockedRay(Vec3 from, Vec3 to, double width) {
        AABB bounds() {
            return new AABB(from, to).inflate(width);
        }

        boolean canHit(UUID player, AABB target, Set<UUID> struck) {
            if (struck.contains(player)) return false;
            AABB box = target.inflate(width);
            return box.contains(from) || box.clip(from, to).isPresent();
        }
    }

    void fire(ServerLevel level) {
        GuardianSkill skill = mob.skill();
        double width = skill.radius();
        for (int i = 0; i < skill.rayCount(); ++i) {
            Vec3 from = mob.rayStart(i);
            Vec3 to = clip(from, mob.rayEnd(i)).getLocation();
            // A newly placed obstacle may shorten a telegraphed beam, never lengthen it.
            mob.setRay(i, from, to);
            if (to.distanceToSqr(from) < 1.0e-6) continue;
            LockedRay ray = new LockedRay(from, to, width);
            for (Player player : level.getEntitiesOfClass(Player.class, ray.bounds(), mob::opponent)) {
                AABB target = player.getBoundingBox();
                if (ray.canHit(player.getUUID(), target, struck) && clear(from, target.getCenter())) {
                    hit(player, from);
                }
            }
        }
    }

    void area(ServerLevel level) {
        GuardianSkill skill = mob.skill();
        Vec3 center = skill == NOVA || skill == RIPOSTE ? mob.mark() : mob.origin();
        double r = skill.radius();
        double height = skill == QUAKE ? 0.72 : skill == NOVA ? 3.5 : skill == BASH ? 2.2 : 1.75;
        AABB area = new AABB(center, center).inflate(r, height + 1, r);
        Vec3 source = center.add(0, skill == QUAKE ? 0.48 : mob.sentinel() ? 1.45 : 1.1, 0);
        for (Player player : level.getEntitiesOfClass(Player.class, area, mob::opponent)) {
            double dy = player.getY() - center.y;
            if (dy > height || dy < -1.2) continue;
            Vec3 offset = flat(player.position().subtract(center));
            if (skill.contains(offset.length(), offset.normalize().dot(mob.forward()))
                    && clear(source, player.getBoundingBox().getCenter())) {
                hit(player, center);
            }
        }
    }

    /** Continuous capsule between the two actual feet positions, including the last shortened step. */
    void dash(ServerLevel level, Vec3 before) {
        Vec3 path = flat(mob.position().subtract(before));
        double r = DASH.radius();
        AABB area = new AABB(before, mob.position()).inflate(r, 1.5, r);
        for (Player player : level.getEntitiesOfClass(Player.class, area, mob::opponent)) {
            if (Math.abs(player.getY() - before.y) > 1.45) continue;
            Vec3 rel = flat(player.position().subtract(before));
            double t = net.minecraft.util.Mth.clamp(rel.dot(path) / Math.max(1.0e-8, path.lengthSqr()), 0, 1);
            Vec3 nearest = path.scale(t);
            if (rel.distanceToSqr(nearest) <= r * r
                    && clear(before.add(nearest).add(0, 1, 0), player.getBoundingBox().getCenter())) {
                hit(player, before);
            }
        }
    }

    private void hit(Player victim, Vec3 source) {
        if (!mob.isAlive() || !struck.add(victim.getUUID())) return;
        GuardianSkill skill = mob.skill();
        DamageSource damage = switch (skill) {
            case LANCE, REFRACT, NOVA, REPULSE -> mob.damageSources().indirectMagic(mob, mob);
            default -> mob.damageSources().mobAttack(mob);
        };
        float multiplier = switch (skill) {
            case QUAKE, RIPOSTE -> 1.375F;
            case LANCE, DASH -> 1.5F;
            case REFRACT -> 1.75F;
            case NOVA -> 2.0F;
            default -> 1.0F;
        };
        float amount = (float) mob.getAttributeValue(Attributes.ATTACK_DAMAGE) * multiplier;
        if (!victim.hurt(damage, amount)) return;
        double push = switch (skill) {
            case REPULSE -> 0.85;
            case BASH, QUAKE -> 0.56;
            case DASH, RIPOSTE -> 0.30;
            default -> 0;
        };
        if (push > 0) {
            victim.knockback(push, source.x - victim.getX(), source.z - victim.getZ());
            victim.hurtMarked = true;
        }
    }
}

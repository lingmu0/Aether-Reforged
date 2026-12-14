package net.xuwu.aetherreforged.combat;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Deterministic spatial combat geometry helpers for boss skills, telegraphs, and parries.
 */
public final class CombatGeometry {
    public static final double LOW_HOVER_HEIGHT = 0.75;

    private CombatGeometry() {}

    // Leaving the throne room is allowed. A long-distance teleport away from the Queen ends pursuit.
    public static boolean inQueenPursuitRange(AABB room, Vec3 queen, Vec3 target, double followRange) {
        double range = followRange * 2.0;
        return room.contains(target) || queen.distanceToSqr(target) <= range * range;
    }

    public static double lowHoverVelocity(double feetY, double targetFeetY) {
        return net.minecraft.util.Mth.clamp((targetFeetY + LOW_HOVER_HEIGHT - feetY) * 0.32, -0.55, 0.45);
    }

    /** Keep the horizontal sweep independent of tracking. Pitch passes through torso height
     * at the target's current radius and the ray continues just beyond that point. */
    public static Vec3 heliosBeamOffset(Vec3 emitter, Vec3 targetCenter, double yawRad) {
        double radius = Math.max(0.05, targetCenter.subtract(emitter).horizontalDistance());
        double drop = Math.max(0.15, emitter.y - targetCenter.y);
        Vec3 aim = new Vec3(-Math.sin(yawRad) * radius, -drop, Math.cos(yawRad) * radius);
        double length = aim.length();
        return aim.scale(Math.min(32.0, length + Math.min(6.0, length / drop)) / length);
    }

    public record RayAim(float yaw, float pitch, float length) {}

    public static RayAim aimRay(Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        return new RayAim((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)),
                (float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance())), (float) delta.length());
    }

    /**
     * Checks whether targetPos lies within a horizontal sector/arc around origin.
     */
    public static boolean isInsideArc(
            Vec3 origin,
            double facingYawRad,
            Vec3 targetPos,
            double minRadius,
            double maxRadius,
            double halfAngleRad,
            double maxVerticalDiff
    ) {
        double dy = Math.abs(targetPos.y - origin.y);
        if (dy > maxVerticalDiff) {
            return false;
        }
        double dx = targetPos.x - origin.x;
        double dz = targetPos.z - origin.z;
        double distSq = dx * dx + dz * dz;
        if (distSq < minRadius * minRadius || distSq > maxRadius * maxRadius) {
            return false;
        }
        if (distSq < 1.0e-6) {
            return true;
        }
        double fx = -Math.sin(facingYawRad);
        double fz = Math.cos(facingYawRad);
        double invDist = 1.0 / Math.sqrt(distSq);
        double dot = (dx * invDist) * fx + (dz * invDist) * fz;
        return dot >= Math.cos(halfAngleRad);
    }

    /**
     * Checks whether targetPos is hit by an expanding ground shockwave ring.
     * Players jumping above origin.y + jumpClearanceY cleanly leap over the ring.
     */
    public static boolean isInsideShockwaveRing(
            Vec3 origin,
            Vec3 targetPos,
            double ringRadius,
            double ringHalfThickness,
            double jumpClearanceY
    ) {
        double relY = targetPos.y - origin.y;
        if (relY < -1.5 || relY > jumpClearanceY) {
            return false;
        }
        double dx = targetPos.x - origin.x;
        double dz = targetPos.z - origin.z;
        double dist = Math.hypot(dx, dz);
        return Math.abs(dist - ringRadius) <= ringHalfThickness;
    }

    /**
     * Checks whether targetPos lies inside an oriented horizontal bounding box starting at origin
     * and extending along facingYawRad up to length, with halfWidth and verticalHalfHeight.
     */
    public static boolean isInsideObb(
            Vec3 origin,
            double facingYawRad,
            Vec3 targetPos,
            double length,
            double halfWidth,
            double minRelY,
            double maxRelY
    ) {
        double relY = targetPos.y - origin.y;
        if (relY < minRelY || relY > maxRelY) {
            return false;
        }
        double dx = targetPos.x - origin.x;
        double dz = targetPos.z - origin.z;
        double fx = -Math.sin(facingYawRad);
        double fz = Math.cos(facingYawRad);
        double rx = fz;
        double rz = -fx;
        double forward = dx * fx + dz * fz;
        double lateral = Math.abs(dx * rx + dz * rz);
        return forward >= -0.5 && forward <= length && lateral <= halfWidth;
    }

    /**
     * Minimum 3D distance from point P to segment AB (used for sweeping laser beams).
     */
    public static double distanceToSegment(Vec3 a, Vec3 b, Vec3 p) {
        Vec3 ab = b.subtract(a);
        double lenSq = ab.lengthSqr();
        if (lenSq < 1.0e-8) {
            return p.distanceTo(a);
        }
        double t = p.subtract(a).dot(ab) / lenSq;
        t = Math.max(0.0, Math.min(1.0, t));
        Vec3 closest = a.add(ab.scale(t));
        return p.distanceTo(closest);
    }

    /**
     * Computes a forgiving auto-assisted deflection velocity when a player parries a projectile back toward a boss.
     * Blends player look direction with the true vector toward bossCenter so slightly off-center hits still feel great.
     */
    public static Vec3 computeDeflectionVelocity(
            Vec3 projectilePos,
            Vec3 bossCenter,
            Vec3 playerLook,
            double speed,
            double homingAssistBlend
    ) {
        Vec3 toBoss = bossCenter.subtract(projectilePos);
        Vec3 normBoss = toBoss.lengthSqr() > 1.0e-6 ? toBoss.normalize() : playerLook.normalize();
        Vec3 normLook = playerLook.lengthSqr() > 1.0e-6 ? playerLook.normalize() : normBoss;
        double blend = Math.max(0.0, Math.min(1.0, homingAssistBlend));
        Vec3 dir = normLook.scale(1.0 - blend).add(normBoss.scale(blend));
        if (dir.lengthSqr() < 1.0e-6) {
            dir = normBoss;
        }
        return dir.normalize().scale(speed);
    }

    /**
     * Converts Minecraft entity Y rotation degrees to radians matching forward (-sin, cos).
     */
    public static double yawDegreesToRad(float yawDeg) {
        return Math.toRadians(yawDeg);
    }
}

package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.client.LunarRenderEntities;
import net.xuwu.aetherreforged.entity.lunar.AstralPrismEntity;
import net.xuwu.aetherreforged.entity.lunar.GuardianSkill;
import net.xuwu.aetherreforged.entity.lunar.StarGuardian;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.List;
import java.util.WeakHashMap;

import static net.xuwu.aetherreforged.client.vfx.GuardianVoxels.*;
import static net.xuwu.aetherreforged.entity.lunar.GuardianSkill.*;

/** Server-locked footprints and bone-attached light for the three Diamond Acropolis guards. */
public final class GuardianSpellVfx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final double FLOOR = .067;
    private static final int RELEASE = 6;
    private static final double LENS_SPACING = Math.sin(Math.toRadians(LANCE_STEP_DEGREES * .5));
    private final GuardianVoxels vox;
    private final GuardianSkill skill;
    private final Vec3 position;
    private final Vec3 forward;
    private final float ticks;
    private final float age;
    private final float charge;
    private final float sinceHit;
    private final float release;
    private final float opacity;
    private final int tint;

    // Geometry depends only on the locked positions and cast clock, even in a reflected view.
    GuardianSpellVfx(GuardianVoxels vox, GuardianSkill skill, Vec3 position, Vec3 forward,
                     float ticks, float age, int tint) {
        this.vox = vox;
        this.skill = skill;
        this.position = position;
        this.forward = forward;
        this.ticks = ticks;
        this.age = age;
        this.tint = tint;
        charge = Mth.clamp(age / Math.max(1, skill.impact()), 0, 1);
        sinceHit = age - skill.impact();
        release = Mth.clamp((age - skill.activeUntil()) / RELEASE, 0, 1);
        opacity = sinceHit < 0 ? .59F + .41F * charge : 1 - release * release;
    }

    public static AABB bounds(StarGuardian guard) {
        GuardianSkill skill = guard.skill();
        AABB bounds = guard.getBoundingBoxForCulling().inflate(guard.sentinel() ? 2.3 : 1.7);
        if (!guard.isAlive() || guard.isInvisible() || LunarShaderCompat.isRenderingShadowPass()) return bounds;
        if (guard.sentinel()) {
            for (AstralPrismEntity prism : LunarRenderEntities.relays(guard)) {
                bounds = bounds.minmax(prism.getBoundingBox());
            }
        }
        if (skill == NONE) return bounds;
        AABB area = new AABB(guard.origin(), guard.origin());
        switch (skill) {
            case DASH, RIPOSTE, NOVA -> area = new AABB(guard.origin(), guard.mark());
            case LANCE, REFRACT -> {
                for (int i = 0; i < skill.rayCount(); i++) {
                    bounds = bounds.minmax(rayBounds(guard.rayStart(i), guard.rayEnd(i)));
                }
                return bounds;
            }
            case RELAY -> area = new AABB(guard.relayAnchor(0), guard.relayAnchor(1));
        }
        return bounds.minmax(area.inflate(skill.radius() + .85, 3.9, skill.radius() + .85));
    }

    static AABB rayBounds(Vec3 start, Vec3 end) {
        // Include the charging lens and the endpoint sparks even when the caster is off-screen.
        return new AABB(start, end).inflate(1.15, 1.65, 1.15);
    }

    /** One lunar draw per guard, including its relay links. Mirror passes only read trail history. */
    public static void render(StarGuardian guard, float partial, PoseStack poses, @Nullable Vec3 tip) {
        if (LunarShaderCompat.isRenderingShadowPass() || !guard.isAlive() || guard.isInvisible()) return;
        List<AstralPrismEntity> prisms = guard.sentinel() ? LunarRenderEntities.relays(guard) : List.of();
        GuardianSkill skill = guard.skill();
        float age = guard.skillAge(partial);
        if (prisms.isEmpty() && (skill == NONE || age >= skill.activeUntil() + RELEASE)) return;
        float ticks = guard.tickCount + partial;
        LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_GUARD_VOXEL, ticks * .05F,
                1, false, !LunarMirrorWaterRenderer.isRenderingMirror(), false, vertices -> {
            GuardianSpellVfx fx = new GuardianSpellVfx(new GuardianVoxels(vertices, poses.last().pose()),
                    skill, guard.getPosition(partial), guard.forward(), ticks, age,
                    guard.sentinel() ? GOLD : guard.mage() ? VIOLET : CYAN);
            if (!prisms.isEmpty()) fx.tethers(prisms, partial);
            if (skill == NONE || fx.opacity <= 0) return;
            if (tip != null) fx.weapon(guard, tip);
            switch (skill) {
                case CUT, BASH, RIPOSTE -> fx.sweep(guard.origin(), guard.mark());
                case DASH -> fx.dash(guard.origin(), guard.mark());
                case AEGIS -> fx.aegis(guard.guarding());
                case QUAKE, NOVA, REPULSE -> fx.burst(skill == NOVA ? guard.mark() : guard.origin());
                case LANCE, REFRACT -> {
                    for (int i = 0; i < skill.rayCount(); i++) fx.ray(i, guard.rayStart(i), guard.rayEnd(i));
                }
                case RELAY -> fx.relay(guard);
            }
        });
    }

    private Vec3 floor(Vec3 world) {
        return world.subtract(position).add(0, FLOOR, 0);
    }

    private static Vec3 radial(double yaw) {
        return new Vec3(Math.sin(yaw), 0, Math.cos(yaw));
    }

    // World positions keep a fast dash from dragging historical samples along with the weapon.
    // Weak keys do not retain unloaded entities. A point never holds a reference to its owner.
    private record Sample(Vec3 point, float tick) {}
    private static final WeakHashMap<StarGuardian, ArrayDeque<Sample>> TRAILS = new WeakHashMap<>();

    private void weapon(StarGuardian guard, Vec3 tip) {
        double size = (.105 + .20 * charge * charge) * (guard.sentinel() ? 1.25 : 1);
        if (sinceHit >= 0 && sinceHit < 2) size *= 1.6 - .3 * sinceHit;
        vox.star(tip, size, tint, opacity);
        if (sinceHit < 0 && (skill == LANCE || skill == RELAY || guard.mage())) {
            for (int i = 0; i < 5; i++) {
                Vec3 p = tip.add(radial(age * .29 + i * Mth.TWO_PI / 5).scale(.53 - .31 * charge));
                vox.cube(p, .035 + .022 * charge, i % 2 == 0 ? MOON : tint, opacity);
            }
        }

        if (skill != BASH && skill != CUT && skill != RIPOSTE && skill != QUAKE && skill != DASH && skill != REPULSE) return;
        if (sinceHit < -4) return;
        boolean sample = !LunarMirrorWaterRenderer.isRenderingMirror() && !Minecraft.getInstance().isPaused();
        ArrayDeque<Sample> trail = TRAILS.get(guard);
        if (trail == null) {
            if (!sample) return;
            trail = new ArrayDeque<>();
            TRAILS.put(guard, trail);
        }
        Vec3 head = position.add(tip);
        if (sample) {
            while (!trail.isEmpty() && ticks - trail.getLast().tick() >= 4) trail.removeLast();
            if (!trail.isEmpty() && head.distanceToSqr(trail.getFirst().point()) > 36) trail.clear();
            if (age <= skill.activeUntil() + 1 && (trail.isEmpty() || ticks - trail.getFirst().tick() >= .4F)) {
                trail.addFirst(new Sample(head, ticks));
            }
        }
        Vec3 previous = tip;
        for (Sample s : trail) {
            float weight = 1 - (ticks - s.tick()) * .25F;
            if (weight <= 0 || weight > 1) continue;
            Vec3 point = s.point().subtract(position);
            double half = weight * (guard.sentinel() ? .22 : .105);
            if (point.distanceToSqr(previous) < 9) vox.beam(point, previous, half * .68, tint, weight * .55F);
            vox.cube(point, half, weight > .7F ? MOON : tint, weight * .78F);
            previous = point;
        }
    }

    /** Box chords follow the locked reach. Each outer corner lies exactly on the server radius. */
    private void rim(Vec3 center, Vec3 direction, double radius, double halfAngle, int rgb, float alpha) {
        if (radius < .04 || alpha <= 0) return;
        int count = Mth.clamp((int) Math.ceil(radius * halfAngle * 5), 9, 64);
        double halfStep = halfAngle / count;
        double yaw = Math.atan2(direction.x, direction.z) - halfAngle + halfStep;
        double width = radius * Math.sin(halfStep);
        double depth = Math.min(.065, radius * .08);
        double r = radius * Math.cos(halfStep) - depth;
        for (int i = 0; i < count; i++, yaw += 2 * halfStep) {
            Vec3 middle = center.add(radial(yaw).scale(r));
            vox.panel(middle, yaw, width, .036, depth, i % 5 == 0 ? MOON : rgb, alpha);
        }
    }

    /** The moon-white cutting edge and shorter coloured heel taper to separate square tips. */
    private void crescent(Vec3 center, Vec3 axis, double reach, double half, double slope, int rgb, float alpha) {
        int count = Mth.clamp((int) Math.ceil(reach * half * 5), 9, 28);
        double step = half / count;
        double yaw = Math.atan2(axis.x, axis.z) - half + step;
        for (int i = 0; i < count; i++, yaw += 2 * step) {
            double f = (i + .5) / count;
            double taper = Math.sin(f * Math.PI);
            double h = .045 + taper * .12;
            Vec3 dir = radial(yaw);
            Vec3 front = center.add(dir.scale(reach * Math.cos(step) - h)).add(0, (f * 2 - 1) * slope, 0);
            vox.panel(front, yaw, reach * Math.sin(step), h, h, MOON, alpha);
            if (taper > .34) {
                vox.cube(front.subtract(dir.scale(h * 1.77)), h * 1.2, rgb, alpha * .88F);
                if ((i & 1) == 0) vox.cube(front.subtract(dir.scale(h * 3.8)), h * .58, rgb, alpha * .58F);
            }
        }
    }

    void sweep(Vec3 origin, Vec3 mark) {
        if (sinceHit < 0) {
            if (skill == RIPOSTE) echo(floor(origin), CYAN, .65F * (1 - charge));
            return;
        }
        Vec3 middle = (skill == RIPOSTE ? mark : origin).subtract(position).add(0, skill == BASH ? 1.56 : 1.02, 0);
        double reach = skill.radius();
        double half = Math.toRadians(skill.halfAngle());
        double slope = skill == RIPOSTE ? .83 : skill == CUT ? -.27 : .07;
        crescent(middle, forward, reach, half, slope, tint, opacity);
        if (skill == RIPOSTE) {
            crescent(middle.add(0, .13, 0), forward, reach * .78, half * .79, slope, VIOLET, .56F * opacity);
        }
        vox.sparks(middle.add(forward.scale(reach * .71)), release, reach * .29, skill == BASH ? 12 : 6, tint);
    }

    private static final int[] SIGNS = {-1, 1};

    private void echo(Vec3 feet, int rgb, float alpha) {
        Vec3 center = feet.add(0, .94, 0);
        Vec3 side = forward.cross(UP);
        vox.box(center, .17, .71, .17, rgb, alpha * .61F);
        vox.cube(center.add(0, .89, 0), .16, MOON, alpha);
        for (int sign : SIGNS) {
            vox.box(center.add(side.scale(sign * .30)).add(0, .23, 0), .10, .44, .10, rgb, alpha);
        }
    }

    void dash(Vec3 origin, Vec3 mark) {
        if (sinceHit < 0) return;
        Vec3 start = floor(origin);
        Vec3 end = floor(mark);
        Vec3 delta = end.subtract(start).multiply(1, 0, 1);
        if (delta.lengthSqr() < .0004) return;
        Vec3 dir = delta.normalize();
        double width = skill.radius();
        // Use the current swept step rather than the renderer-interpolated feet, which can lag several ticks.
        int steps = skill.activeUntil() - skill.impact() + 1;
        double progress = Math.min(1, (Math.floor(sinceHit) + 1) / steps);
        Vec3 front = start.lerp(end, progress);
        for (int i = 1; i <= 2; i++) {
            if (progress * steps >= i) echo(start.lerp(end, progress - (double) i / steps), CYAN, opacity * .49F / i);
        }
        crescent(front.add(0, .80, 0), dir, width, Mth.HALF_PI, .09, CYAN, opacity);
    }

    private void aegis(boolean active) {
        if (age >= skill.activeUntil() + 1) return;
        double half = Math.toRadians(skill.halfAngle());
        rim(new Vec3(0, FLOOR, 0), forward, 1.65, half, active ? GOLD : CYAN, opacity);
        // Raised caps meet the full-height columns precisely at the beginning of the block window.
        double step = half / 11;
        double extent = 1.48 * Math.tan(step);
        double bearing = Math.atan2(forward.x, forward.z);
        for (int i = -5; i <= 5; i++) {
            double yaw = bearing + 2 * i * step;
            Vec3 center = radial(yaw).scale(1.48).add(0, 1.68, 0);
            double h = (1.38 - .065 * Math.abs(i)) * charge;
            if (active) vox.panel(center, yaw, extent, h, .05, CYAN, Math.abs(i) == 5 ? .73F : .28F);
            for (int s : SIGNS) {
                vox.panel(center.add(0, s * h, 0), yaw, extent, .071, .091, s > 0 ? MOON : GOLD, opacity);
            }
            if (active && (i & 1) == 0) {
                vox.cube(center.add(0, h * .8 * Math.sin(i + ticks * .26), 0), .082, GOLD, .92F);
            }
        }
        vox.star(forward.scale(1.60).add(0, 1.68, 0), .39 * charge, active ? GOLD : CYAN, opacity);
    }

    void burst(Vec3 target) {
        Vec3 center = floor(target);
        double radius = skill.radius();
        if (skill == REPULSE) {
            rim(center, forward, radius, Math.PI, tint, opacity);
        }
        if (sinceHit < 0) {
            vox.halo(center, radius * charge, .045,
                    skill == REPULSE ? MOON : (skill == QUAKE ? GOLD : CYAN), opacity * .82F);
            if (skill != REPULSE) return;
        } else {
            double wave = radius * (1 - .87 * Math.pow(1 - release, 3));
            vox.halo(center, wave, .052, tint, opacity);
            vox.halo(center, wave * .74, .028, MOON, .68F * opacity);
        }
        switch (skill) {
            case QUAKE -> {
                // The spikes stay below the jump clearance of the low ground shock.
                for (int i = 0; i < 16; i++) {
                    Vec3 foot = center.add(radial(i * Mth.TWO_PI / 16).scale(radius - .29));
                    double h = (i % 2 == 0 ? .268 : .18) * opacity;
                    vox.box(foot.add(0, h, 0), .13, h, .13, GOLD, opacity);
                    vox.cube(foot.add(0, h * 2, 0), .081, MOON, opacity);
                }
                vox.sparks(center, release, radius * .89, 16, GOLD);
            }
            case NOVA -> {
                Vec3 focus = center.add(0, .46, 0);
                Vec3 peak = center.add(0, 3.5 - FLOOR, 0);
                vox.beam(center, peak, .38 * opacity, VIOLET, .21F * opacity);
                vox.beam(center, peak, .135 * opacity, MOON, .62F * opacity);
                vox.sparks(focus, release, radius * .88, 10, VIOLET);
                vox.star(focus, .84 * opacity, VIOLET, opacity);
            }
            case REPULSE -> {
                // The pressure wall reaches the outside warning rim on the damage tick.
                for (int i = 0; i < 12; i++) {
                    Vec3 dir = radial(i * Mth.TWO_PI / 12 + .92 * charge);
                    Vec3 point = center.add(dir.scale((radius - .14) * charge)).add(0, .47 * charge, 0);
                    vox.box(point, .084, .44 * charge, .084, CYAN, .61F * opacity);
                    vox.beam(point, point.add(dir.cross(UP).scale(.71 * charge)).add(0, .16, 0), .047, VIOLET, opacity);
                    vox.cube(point, .097, MOON, opacity);
                }
            }
        }
    }

    void ray(int i, Vec3 start, Vec3 end) {
        Vec3 from = start.subtract(position);
        Vec3 to = end.subtract(position);
        Vec3 path = to.subtract(from);
        double length = path.length();
        if (length < .02) return;
        Vec3 dir = path.scale(1 / length);
        Vec3 side = dir.cross(UP);
        side = side.lengthSqr() > .001 ? side.normalize() : new Vec3(1, 0, 0);
        boolean primary = i == skill.primaryRay();
        int rgb = primary ? tint : CYAN;
        if (skill == LANCE) {
            // All five damage rays share one origin. Place each aperture on its own axis just
            // ahead of the armour. Shorten the offset at a wall and fit the projected yaw gap.
            double offset = Math.min(1.8, length * .45);
            Vec3 lens = from.add(dir.scale(offset));
            double gap = offset * dir.horizontalDistance() * LENS_SPACING;
            double radius = Math.clamp(gap, .055, .25) * (.91 - .15 * charge);
            vox.lens(lens, dir, radius, Math.min(.037, offset * .3), rgb, opacity);
            vox.star(lens, radius * (.32 + .21 * charge), MOON, opacity);
        } else {
            vox.lens(from, dir, .94 - .14 * charge, .041, rgb, opacity);
            mirror(from, side, side.cross(dir), rgb);
        }
        if (sinceHit < 0) {
            if (skill == REFRACT || primary) vox.star(from, .12 + .24 * charge, rgb, opacity);
            vox.beam(from, to, .017 + .021 * charge, rgb, opacity * .78F);
            return;
        }
        vox.beam(from, to, skill.radius(), rgb, opacity * .15F);
        vox.beam(from, to, skill.radius() * .54, rgb, opacity * .36F);
        vox.beam(from, to, skill.radius() * .23, MOON, opacity * .62F);
        Vec3 offset = side.scale(skill.radius() * .91);
        for (int j = 0; j < 5; j++) {
            Vec3 mid = from.lerp(to, (j + release) / 5);
            vox.cube(mid.add(offset), .081, MOON, opacity);
            vox.cube(mid.subtract(offset), .081, MOON, opacity);
        }
        vox.sparks(to, release, .93, 5, rgb);
        if (skill == REFRACT || primary) vox.star(from, .65, rgb, opacity);
        vox.star(to, .48, rgb, opacity);
    }

    private void mirror(Vec3 center, Vec3 side, Vec3 up, int rgb) {
        double pixel = .108 + .044 * charge;
        for (int row = -4; row <= 4; row++) {
            Vec3 mid = center.add(up.scale(row * pixel));
            Vec3 edge = side.scale((4 - Math.abs(row)) * pixel);
            if (Math.abs(row) < 4) {
                vox.beam(mid.subtract(edge), mid.add(edge), pixel * .46, rgb, .36F * opacity);
                vox.cube(mid.subtract(edge), pixel * .54, GOLD, opacity);
            }
            vox.cube(mid.add(edge), pixel * .54, Math.abs(row) == 4 ? MOON : GOLD, opacity);
        }
    }

    private void relay(StarGuardian guard) {
        for (int i = 0; i < 2; i++) {
            Vec3 foot = floor(guard.relayAnchor(i));
            vox.halo(foot, 1.12, .046, VIOLET, opacity);
            Vec3 focus = foot.add(0, (1.65 - FLOOR) * charge, 0);
            vox.halo(focus, 1.12 - .49 * charge, .029, GOLD, opacity);
            for (int j = 0; j < 6; j++) {
                Vec3 offset = radial(j * Mth.TWO_PI / 6 + charge * .87).scale(.87);
                Vec3 top = focus.add(offset.scale(1 - .44 * charge));
                vox.beam(foot.add(offset), top, .044, CYAN, opacity * .70F);
                vox.cube(top, .078, MOON, opacity);
            }
            vox.star(focus, sinceHit < 0 ? .28 * charge : .55, CYAN, opacity);
        }
    }

    private void tethers(List<AstralPrismEntity> prisms, float partial) {
        Vec3 chest = new Vec3(0, 1.90, 0);
        for (AstralPrismEntity prism : prisms) {
            Vec3 source = prism.getPosition(partial).subtract(position).add(0, 1.65, 0);
            vox.beam(source, chest, .064, CYAN, .18F);
            vox.beam(source, chest, .027, MOON, .54F);
            // One gold star travels inward per healing interval. Tapered blocks point toward the recipient.
            float phase = (ticks % 20) / 20;
            for (int i = 1; i <= 5; i++) {
                double t = phase - i * .034;
                if (t > 0) vox.cube(source.lerp(chest, t), .117 - i * .014, i < 3 ? GOLD : CYAN, .85F);
            }
            vox.star(source.lerp(chest, phase), .22, GOLD, .94F);
        }
    }
}

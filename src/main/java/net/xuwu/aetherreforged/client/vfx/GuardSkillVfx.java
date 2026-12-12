package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity.GuardEffect;
import org.joml.Matrix4f;

/** Golden-white geometry for the six pairs of Guard skills. Position/color vertices in the lightning batch. */
final class GuardSkillVfx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 FLOOR = UP.scale(.065);
    private static final int GOLD = 0xFFB92F;
    private static final int LIGHT = 0xFFF9D5;

    private final VertexConsumer vertices;
    private final Matrix4f matrix;

    private GuardSkillVfx(VertexConsumer vertices, Matrix4f matrix) {
        this.vertices = vertices;
        this.matrix = matrix;
    }

    // Local to the interpolated Guard. Tip is sampled after GeckoLib poses the arm, wrist and lance.
    static void attached(ValkyrieGuardEntity guard, VertexConsumer vertices, Matrix4f matrix, float partial, Vec3 tip) {
        GuardSkillVfx fx = new GuardSkillVfx(vertices, matrix);
        float age = guard.attackAge(partial);
        Vec3 forward = Vec3.directionFromRotation(0, guard.attackYaw());
        Vec3 side = forward.cross(UP);
        switch (guard.attack()) {
            case SPEAR_LUNGE -> {
                float charge = window(age, 0, 10, 13, 17);
                fx.star(tip, .13 + charge * .22, charge);
                if (age >= 11 && age < 21) {
                    float flash = window(age, 11, 12, 16, 21);
                    Vec3 tail = tip.subtract(forward.scale(Math.min(4.5, (age - 11) * 1.1)));
                    fx.ray(tip, tail, .095 * flash, flash);
                    if (age >= 12 && age < 20) {
                        for (int i = 1; i <= 2; i++) {
                            fx.echo(forward.scale(-i * .67), side, flash * .60F / i);
                        }
                    }
                    for (int s = -1; s <= 1; s += 2) {
                        Vec3 offset = side.scale(s * .14);
                        fx.beam(tip.add(offset), tail.add(offset.scale(2.3)), .031, GOLD, flash * .62F);
                    }
                }
            }
            case FLANK_BLINK_SLASH -> {
                if (age >= 11) return;
                var blink = guard.blink();
                if (blink == null) {
                    float spread = Mth.clamp(age / 5, 0, 1);
                    fx.echoes(Vec3.ZERO, side, spread, spread);
                } else {
                    float fade = Mth.clamp((11 - age) / 6, 0, 1);
                    Vec3 origin = guard.getPosition(partial);
                    fx.echoes(blink.from().subtract(origin), Vec3.directionFromRotation(0, blink.fromYaw() + 90),
                            1.2F - .2F * fade, fade * fade);
                    fx.echoes(blink.to().subtract(origin), side, fade, fade);
                }
            }
            case RADIANT_ORBS -> {
                float charge = window(age, 1, 12, 15, 20);
                fx.star(tip, .19 * charge + .32 * window(age, 13, 15, 15, 19), charge);
                fx.halo(tip, side, UP, .28 + .22 * charge, .034, charge, LIGHT);
                for (int i = 0; i < 6; i++) {
                    Vec3 spark = tip.add(radial(side, UP, age * .39 + i * Math.PI / 3).scale(.28 + .22 * charge));
                    fx.cube(spark, .051, GOLD, charge);
                }
            }
            case AEGIS_BRACE -> fx.aegis(forward, side, age);
            case WHIRLWIND_SPIN -> {
                float intensity = window(age, 8, 10, 19, 23);
                if (intensity <= 0) return;
                Vec3 center = UP.scale(1.02);
                double angle = -(age - 10) * Math.PI * 2 / 9;
                Vec3 blade = forward.yRot((float) angle);
                fx.halo(center, forward, side, 2.65, .085, .74F * intensity, GOLD);
                for (int i = 0; i < 2; i++) {
                    Vec3 axis = i == 0 ? blade : blade.reverse();
                    fx.crescent(center.add(0, i * .13, 0), axis, axis.cross(UP).add(0, .09, 0),
                            2.66, 1.47, .42, intensity);
                }
            }
            case HEAVEN_JAVELIN -> {
                float charge = window(age, 1, 10, 14, 17);
                Vec3 crown = UP.scale(2.23 + .12 * charge);
                fx.halo(crown, forward, side, .62, .065, charge, GOLD);
                for (int i = 0; i < 8; i++) {
                    Vec3 spoke = radial(forward, side, age * .12 + i * Math.PI / 4);
                    fx.ray(crown.add(spoke.scale(.57)), crown.add(spoke.scale(.85)).add(0, .19, 0), .038, charge);
                }
                if (age < 14) fx.star(tip, .24, charge);
            }
            case DAWN_DIVE -> {
                float lift = window(age, 2, 6, 12, 16);
                if (lift > 0) {
                    fx.halo(UP.scale(.35), forward, side, .72 + .15 * lift, .075, lift, GOLD);
                    for (int i = -6; i <= 6; i += 2) {
                        double fan = i / 6.0;
                        Vec3 a = side.scale(fan * .48).add(0, .22, 0).subtract(forward.scale(.12));
                        Vec3 b = side.scale(fan * 1.52).add(0, 1.15 + Math.abs(fan) * .90, 0).subtract(forward.scale(.48));
                        fx.ray(b, a, .067, lift * .86F);
                    }
                }
                float dive = window(age, 13, 17, 22, 24);
                if (dive > 0) {
                    Vec3 spine = UP.scale(1.1);
                    fx.ray(spine, spine.add(0, 4.25 * dive, 0), .29, dive);
                    for (int i = 0; i < 6; i++) {
                        Vec3 ray = radial(forward, side, i * Math.PI / 3 + age * .19).scale(.48);
                        fx.ray(spine.add(ray), spine.add(ray.scale(1.6)).add(0, 3 * dive, 0), .06, dive);
                    }
                }
            }
            default -> { }
        }
    }

    // Server-confirmed, world-anchored events. Remain visible with the caster outside the frustum.
    static void world(VertexConsumer vertices, Matrix4f matrix, GuardEffect effect, Vec3 origin, Vec3 direction,
                      float radius, float progress) {
        GuardSkillVfx fx = new GuardSkillVfx(vertices, matrix);
        float p = Mth.clamp(progress, 0, 1);
        float fade = 1 - p * p;
        Vec3 forward = effect == GuardEffect.SKY_STRIKE ? new Vec3(0, 0, 1) : direction;
        Vec3 side = forward.cross(UP);
        switch (effect) {
            case WARNING -> {
                fx.halo(FLOOR, forward, side, radius, .10, .9F, GOLD);
                fx.halo(FLOOR, forward, side, radius * p, .055, .75F, LIGHT);
            }
            case GOLD_BITS, WHITE_BITS -> fx.bits(radius, p, effect == GuardEffect.GOLD_BITS ? GOLD : LIGHT);
            case TWIN_CUT, TWIN_RISE -> {
                int s = effect == GuardEffect.TWIN_CUT ? -1 : 1;
                Vec3 edge = side.scale(.73).add(0, s * .68, 0);
                fx.crescent(UP.scale(1.08), forward, edge, radius * (.70 + .30 * p), .69, .32, fade);
                fx.sparks(forward.scale(2.3).add(0, 1.12, 0), p, .68, 6);
            }
            case WING_FAN -> {
                Vec3 center = UP.scale(1.24).add(forward.scale(1.62 * p));
                fx.crescent(center, forward, side.add(0, .12, 0), radius, 1.22, .48, fade);
                for (int i = -4; i <= 4; i++) {
                    Vec3 dir = forward.yRot(i * .20F);
                    Vec3 feather = center.add(dir.scale(1.22 + p * (3.6 - Math.abs(i) * .30)))
                            .add(0, .13 * Math.cos(i * 1.53 + p * 5), 0);
                    fx.beam(feather.add(dir.scale(.34)), feather.subtract(dir.scale(.64)), .052, LIGHT, fade);
                    fx.cube(feather, .11, GOLD, fade * .7F);
                }
            }
            case WIND_BURST -> {
                fx.shock(forward, side, radius, p);
                for (int i = 0; i < 9; i++) {
                    Vec3 gust = radial(forward, side, i * Math.PI * 2 / 9 + 1.1 * p);
                    Vec3 base = gust.scale((.31 + .65 * p) * radius).add(0, .23 + p * .56, 0);
                    fx.ray(base, base.add(gust.cross(UP).scale(.96)).add(0, .16, 0), .05, fade);
                }
            }
            case SKY_RUNE -> {
                fx.halo(FLOOR, forward, side, radius, .09, .93F, GOLD);
                fx.halo(FLOOR, forward, side, .26 + 1.08 * (1 - p), .055, .86F, GOLD);
                for (int i = 0; i < 8; i++) {
                    Vec3 a = radial(forward, side, i * Math.PI / 4 + p * .86);
                    fx.beam(FLOOR.add(a.scale(.93)), FLOOR.add(a.scale(1.55)), .057, LIGHT, .9F);
                }
                fx.star(FLOOR.add(0, .06, 0), .22, .45F + .52F * p);
            }
            case SKY_STRIKE -> {
                Vec3 summit = direction.subtract(origin);
                fx.shock(forward, side, radius, p);
                fx.ray(FLOOR, summit, .32 * fade, fade);
                for (int path = 0; path < 2; path++) {
                    Vec3 last = FLOOR;
                    for (int i = 1; i <= 9; i++) {
                        Vec3 next = summit.scale(i / 9.0);
                        if (i < 9) {
                            next = next.add(radial(forward, side, path * 2.09 + i * 1.69 + (int) (p * 3))
                                    .scale(.12 + .32 * Math.abs(Math.sin(i * 3.87 + path))));
                        }
                        fx.beam(last, next, .055, LIGHT, fade);
                        last = next;
                    }
                }
                fx.star(UP.scale(.35), .76 * fade, fade);
            }
            case COUNTER, SLAM, LANDING -> {
                fx.shock(forward, side, radius, p);
                if (effect == GuardEffect.COUNTER) {
                    fx.crescent(UP.scale(.80), forward, side, radius * (.28 + .72 * p), Math.PI / 3, .31, fade);
                } else if (effect == GuardEffect.SLAM) {
                    fx.sparks(FLOOR, p, radius * .78, 12);
                } else {
                    fx.halo(FLOOR, side, forward, radius * (.22 + .56 * p), .08, fade, LIGHT);
                    fx.star(UP.scale(.35), .62, fade);
                }
            }
            case FLANK -> {
                Vec3 center = UP.scale(1.16);
                fx.crescent(center, forward, side, radius * (.81 + .19 * p), 1.13, .53, fade);
                fx.crescent(center.add(0, .12, 0), forward, side, radius * (.74 + .16 * p), .92, .11, fade);
            }
        }
    }

    private final Matrix4f local = new Matrix4f();

    // Short columns of light replace up to four extra draws of the entire animated guard.
    private void echoes(Vec3 offset, Vec3 side, float spread, float alpha) {
        if (alpha < .04F) return;
        Vec3 delta = side.scale(spread * 1.26);
        echo(offset.add(delta), side, alpha * .6F);
        echo(offset.subtract(delta), side, alpha * .6F);
    }

    private void echo(Vec3 offset, Vec3 side, float alpha) {
        Vec3 center = offset.add(0, 1.04, 0);
        box(center, .17, .73, .17, GOLD, alpha * .62F);
        cube(center.add(0, .96, 0), .15, LIGHT, alpha);
        for (int i = -2; i <= 2; i++) {
            if (i == 0) continue;
            Vec3 p = center.add(side.scale(.29 * i)).add(0, .22 * Math.abs(i), 0);
            box(p, .105, .48 - .1 * Math.abs(i), .105, LIGHT, alpha * .78F);
        }
    }

    private void aegis(Vec3 forward, Vec3 side, float age) {
        float strength = window(age, 1, 4, 22, 26);
        if (strength <= 0) return;
        for (int i = -4; i <= 4; i++) {
            Vec3 middle = radial(forward, side, i * .235).scale(1.18).add(0, 1.06, 0);
            double h = .97 - .075 * Math.abs(i);
            box(middle, .134, h, .134, GOLD, strength * (Math.abs(i) == 4 ? .72F : .21F));
            box(middle.add(0, h, 0), .14, .05, .14, LIGHT, strength);
            box(middle.add(0, -h, 0), .14, .05, .14, GOLD, strength);
        }
        star(forward.scale(1.37).add(0, 1.06, 0), .28, strength);
    }

    private void shock(Vec3 forward, Vec3 side, float radius, float p) {
        float fade = 1 - p * p;
        double r = radius * (1 - .87 * Math.pow(1 - p, 3));
        halo(FLOOR, forward, side, r, .10, fade, GOLD);
        halo(FLOOR, forward, side, r * .78, .04, .66F * fade, LIGHT);
    }

    private void sparks(Vec3 origin, float p, double radius, int count) {
        for (int i = 0; i < count; i++) {
            double angle = i * 2.39996;
            double r = (.33 + .67 * p) * (.76 + .24 * Math.cos(i * 6.91)) * radius;
            double h = p * (1 - p) * (4.8 + 2.7 * Math.sin(i * 4.71));
            Vec3 spark = origin.add(Math.sin(angle) * r, h, Math.cos(angle) * r);
            cube(spark, .082 - .046 * p, (i & 1) == 0 ? GOLD : LIGHT, 1 - p);
        }
    }

    private void bits(float radius, float p, int color) {
        int count = Mth.clamp(Math.round(radius * 10), 2, 9);
        for (int i = 0; i < count; i++) {
            double a = i * 2.40;
            double r = radius * (.14 + p * .86);
            cube(new Vec3(r * Math.sin(a), r * Math.sin(3 * a + .5) - p * p * .24, r * Math.cos(a)),
                    .068 - .04 * p, i % 3 == 1 ? LIGHT : color, 1 - p * p);
        }
    }

    static void floorRing(VertexConsumer vertices, Matrix4f matrix, Vec3 center, double radius, float alpha, int rgb) {
        new GuardSkillVfx(vertices, matrix).halo(center, Vec3.ZERO, Vec3.ZERO, radius, .052, alpha, rgb);
    }

    // A 17-pixel circle, merging adjacent pixels on each row into a single box.
    // The outer face, including the half-pixel border, is exactly at the advertised radius.
    private void halo(Vec3 origin, Vec3 a, Vec3 b, double radius, double width, float alpha, int color) {
        if (alpha <= 0 || radius < .025) return;
        double unit = radius / 8.5;
        boolean upright = b.y > .9;
        local.set(matrix).translate((float) origin.x, (float) origin.y, (float) origin.z);
        if (upright) local.rotateY((float) Math.atan2(-a.z, a.x)).rotateX(Mth.HALF_PI);
        double h = Math.min(width, .056);
        for (int sign = -1; sign <= 1; sign += 2) {
            for (int row = -2; row <= 2; row++) {
                int distance = Math.abs(row);
                double along = (row == 0 ? 0 : Math.copySign(distance == 1 ? 3.5 : 5, row)) * unit;
                double cross = sign * (8 - distance) * unit;
                double length = (distance == 0 ? 2.5 : distance == 1 ? 1 : .5) * unit;
                block(local, along, 0, cross, length, h, unit * .5, color, alpha);
                block(local, cross, 0, along, unit * .5, h, length, color, alpha);
            }
        }
    }

    private void crescent(Vec3 origin, Vec3 forward, Vec3 side, double radius, double halfArc, double width, float alpha) {
        if (alpha <= 0) return;
        int n = Mth.clamp((int) Math.ceil(radius * halfArc * 7), 8, 24);
        double step = radius * halfArc / n;
        for (int i = 0; i < n; i++) {
            double f = (i + .5) / n;
            Vec3 normal = radial(forward, side, halfArc * (2 * f - 1));
            double size = Math.max(.043, step * (.62 + .45 * Math.sin(Math.PI * f)));
            Vec3 edge = origin.add(normal.scale(radius - size));
            cube(edge, size, LIGHT, alpha);
            if (f > .16 && f < .84 && width > .15) {
                cube(edge.subtract(normal.scale(width * .72)), size * .93, GOLD, .68F * alpha);
            }
        }
    }

    private void star(Vec3 p, double size, float alpha) {
        if (alpha <= 0 || size <= 0) return;
        double h = size * .18;
        box(p, h, size * 1.4, h, LIGHT, alpha);
        box(p, size, h, h, GOLD, alpha);
        box(p, h, h, size, GOLD, alpha);
    }

    private void ray(Vec3 head, Vec3 tail, double width, float alpha) {
        beam(head, tail, width, GOLD, alpha * .69F);
        cube(head, width * 1.24, LIGHT, alpha);
    }

    private void beam(Vec3 a, Vec3 b, double width, int color, float alpha) {
        if (alpha <= 0 || width <= 0) return;
        Vec3 d = b.subtract(a);
        double len = d.length();
        if (len < .001) return;
        local.set(matrix).translate((float) a.x, (float) a.y, (float) a.z)
                .rotateTowards((float) d.x, (float) d.y, (float) d.z, 0, 1, Math.abs(d.y) > .98 * len ? 1 : 0);
        block(local, 0, 0, len * .5, width, width, len * .5, color, alpha);
    }

    private void cube(Vec3 p, double h, int color, float alpha) {
        box(p, h, h, h, color, alpha);
    }

    private void box(Vec3 p, double x, double y, double z, int color, float alpha) {
        block(matrix, p.x, p.y, p.z, x, y, z, color, alpha);
    }

    private void block(Matrix4f m, double x, double y, double z, double w, double h, double d, int color, float alpha) {
        if (alpha <= 0 || w <= 0) return;
        VoxelLight.drawBox(vertices, m, (float) (x-w), (float) (y-h), (float) (z-d),
                (float) (x+w), (float) (y+h), (float) (z+d),
                (color >> 16) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, alpha);
    }

    private static Vec3 radial(Vec3 a, Vec3 b, double angle) {
        return a.scale(Math.cos(angle)).add(b.scale(Math.sin(angle)));
    }

    private static float window(float age, float start, float full, float end, float gone) {
        return Mth.clamp(Math.min((age - start) / (full - start), (gone - age) / (gone - end)), 0, 1);
    }
}

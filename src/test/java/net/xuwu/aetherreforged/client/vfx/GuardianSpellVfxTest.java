package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.entity.lunar.GuardianSkill;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

import static net.xuwu.aetherreforged.entity.lunar.GuardianSkill.*;

/** Measure actual vertices before and on the damage tick without a graphics context. */
public final class GuardianSpellVfxTest {
    private static final Vec3 ORIGIN = new Vec3(328.5, 91, -216.5);
    private static final Vec3 FORWARD = new Vec3(0, 0, 1);

    public static void verify() {
        verifyRays(LANCE, GuardianVoxels.GOLD);
        verifyRays(REFRACT, GuardianVoxels.VIOLET);
        for (var skill : List.of(QUAKE, NOVA, BASH, CUT, RIPOSTE, DASH)) {
            for (float age = .5F; age < skill.impact(); age++) {
                Mesh warning = draw(skill, age);
                switch (skill) {
                    case QUAKE, NOVA -> require(warning.minY >= 0 && warning.maxY < .13
                            && Math.abs(warning.width - skill.radius() * age / skill.impact()) < .001,
                            skill + " must have only a growing halo at tick " + age);
                    case RIPOSTE -> require(warning.vertices > 0 && warning.minY > .2
                            && warning.width < .45 && warning.depth < .2, "Expected only a sidestep echo");
                    default -> require(warning.vertices == 0, skill + " has a ground warning");
                }
            }
            Mesh impact = draw(skill, skill.impact());
            require(impact.vertices > 24 && impact.maxY > .5, skill + " lost its impact effect");
        }
        require(draw(DASH, DASH.activeUntil()).depth > 6, "Dash should still slash at the final step");
    }

    private static Mesh draw(GuardianSkill skill, float age) {
        var mesh = new Mesh();
        var fx = new GuardianSpellVfx(new GuardianVoxels(mesh, new Matrix4f()), skill, ORIGIN, FORWARD,
                100 + age, age, GuardianVoxels.GOLD);
        switch (skill) {
            case NOVA, QUAKE -> fx.burst(ORIGIN);
            case DASH -> fx.dash(ORIGIN, ORIGIN.add(0, 0, 7));
            case BASH, CUT, RIPOSTE -> fx.sweep(ORIGIN, ORIGIN.add(1.25, 0, 0));
            default -> throw new IllegalArgumentException(skill.name());
        }
        return mesh;
    }

    private static void verifyRays(GuardianSkill skill, int tint) {
        Vec3 start = ORIGIN.add(0, 2, 0);
        Vec3 end = start.add(0, 0, 12);
        for (int i = 0; i < skill.rayCount(); i++) {
            int color = i == skill.primaryRay() ? tint : GuardianVoxels.CYAN;
            for (float age = 0; age <= skill.impact(); age += .5F) {
                var mesh = new RayMesh(start, end, skill);
                var fx = new GuardianSpellVfx(new GuardianVoxels(mesh, new Matrix4f()), skill,
                        ORIGIN, FORWARD, 100 + age, age, tint);
                fx.ray(i, start, end);
                require(mesh.quadrants == 15, "Missing lens on " + skill + " ray " + i + " at " + age);
                if (age < skill.impact()) {
                    require(mesh.beams.size() == 1, "Expected one warning line per locked ray");
                    Beam line = mesh.beams.get(0);
                    double charge = age / skill.impact();
                    require(line.halfWidth > 0 && line.halfWidth < .023 + .028 * charge
                            && line.alpha > .4 && line.alpha < .59 + .41 * charge, "Warning is too thick or opaque");
                    require(line.rgb == color, "Incorrect primary or secondary ray color");
                } else {
                    require(mesh.beams.size() == 3, "Missing live laser layers");
                    double[] widths = {1, .54, .23}, alpha = {.15, .36, .62};
                    for (int layer = 0; layer < 3; layer++) {
                        Beam beam = mesh.beams.get(layer);
                        require(Math.abs(beam.halfWidth - widths[layer] * skill.radius()) < .0001
                                && Math.abs(beam.alpha - alpha[layer]) < .005
                                && beam.rgb == (layer == 2 ? GuardianVoxels.MOON : color), "Changed live laser");
                    }
                }
            }
        }
        // Check a steep shot and a nearby wall, including the outermost fan index.
        for (Vec3 target : List.of(start.add(0, -12, 0), start.add(.3, -.1, .2), start.add(12, -3, 19))) {
            for (float age : new float[]{0, skill.impact(), skill.impact() + 3}) {
                var mesh = new RayMesh(start, target, skill);
                new GuardianSpellVfx(new GuardianVoxels(mesh, new Matrix4f()), skill, ORIGIN,
                        FORWARD, 100 + age, age, tint).ray(skill.rayCount() - 1, start, target);
                require(mesh.vertices > 24, "Missing clipped or vertical lens");
            }
        }
    }

    private record Beam(float halfWidth, float alpha, int rgb) {}

    // A six-face voxel spanning the full path is a beam. The smaller lens voxels must
    // surround the axis, and all vertices must remain inside the frustum query.
    private static final class RayMesh extends Mesh {
        final List<Beam> beams = new ArrayList<>();
        final AABB bounds;
        final boolean sentinel;
        int quadrants, color;
        float near, far, halfWidth;

        RayMesh(Vec3 start, Vec3 end, GuardianSkill skill) {
            bounds = GuardianSpellVfx.rayBounds(start, end).move(ORIGIN.scale(-1));
            sentinel = skill == LANCE;
        }

        @Override public VertexConsumer vertex(double px, double py, double pz) {
            float x = (float) px, y = (float) py, z = (float) pz;
            require(bounds.contains(x, y, z), "Ray vertex outside culling bounds");
            if (vertices % 24 == 0) {
                near = far = z;
                halfWidth = 0;
            }
            near = Math.min(near, z);
            far = Math.max(far, z);
            halfWidth = Math.max(halfWidth, Math.abs(x));
            if (Math.abs(z - (sentinel ? 1.8 : 0)) < .05
                    && Math.hypot(x, y - 2) > (sentinel ? .15 : .74)) {
                quadrants |= 1 << ((x < 0 ? 1 : 0) + (y < 2 ? 2 : 0));
            }
            return super.vertex(x, y, z);
        }

        @Override public VertexConsumer color(int r, int g, int b, int a) {
            if (vertices % 24 == 1) color = r << 16 | g << 8 | b;
            if (vertices % 24 == 0 && far - near > 11.99) beams.add(new Beam(halfWidth, a / 255F, color));
            return this;
        }
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static class Mesh implements VertexConsumer {
        int vertices;
        float width, depth, minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;

        @Override public VertexConsumer vertex(double px, double py, double pz) {
            float x = (float) px, y = (float) py, z = (float) pz;
            width = Math.max(width, Math.abs(x));
            depth = Math.max(depth, Math.abs(z));
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
            vertices++;
            return this;
        }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer uv(float u, float v) { return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public void endVertex() {}
        @Override public void defaultColor(int r, int g, int b, int a) {}
        @Override public void unsetDefaultColor() {}
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
    }
}

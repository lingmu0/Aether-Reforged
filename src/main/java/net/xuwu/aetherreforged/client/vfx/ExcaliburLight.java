package net.xuwu.aetherreforged.client.vfx;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.xuwu.aetherreforged.entity.valkyrie.ExcaliburGeometry;
import org.joml.Matrix4f;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static net.xuwu.aetherreforged.client.vfx.VoxelLight.drawBox;

/** Geometry in hilt space (+Y blade) and impact space (+Z forward). */
final class ExcaliburLight {
    private ExcaliburLight() {}

    // Blockbench scale channels in modeling/excalibur_ignition.bbmodel, with tick zero at the lance tip.
    private static final float[][] IGNITION = loadIgnition();

    private static float[][] loadIgnition() {
        try (var in = new InputStreamReader(Objects.requireNonNull(ExcaliburLight.class.getResourceAsStream(
                "/assets/aether_reforged/vfx/excalibur_ignition.json")), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(in, float[][].class);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not load Excalibur ignition", ex);
        }
    }

    record Ignition(float shaft, float reach, float bloom, float aura) {
        private static final Ignition FULL = new Ignition(0, 1, 1, 1);

        float length(ExcaliburGeometry.Pillar pillar, float lanceLength, float swing) {
            // The leading edge travels up the metal before it projects beyond the point.
            // Scaled models can be longer than the initial pillar. Never pull light back into the tip.
            float extended = Mth.lerp(bloom, lanceLength, Math.max(lanceLength, pillar.height()));
            return Mth.lerp(swing, Mth.lerp(reach, .08F, extended), ExcaliburGeometry.REACH);
        }

        float width(ExcaliburGeometry.Pillar pillar, float t, float length, float swing) {
            float seed = .19F + .18F * reach;
            float envelope = Mth.lerp(bloom, seed, pillar.radiusAt(t * length));
            return Math.max(seed, envelope) * (1 - .65F * swing) * Math.min(1, (1 - t) * 5);
        }
    }

    static Ignition ignition(float age) {
        for (int i = 1; i < IGNITION.length; i++) {
            float[] a = IGNITION[i - 1], b = IGNITION[i];
            if (age > b[0]) continue;
            float t = net.minecraft.util.Mth.clamp((age - a[0]) / (b[0] - a[0]), 0, 1);
            return new Ignition(Mth.lerp(t, a[1], b[1]), Mth.lerp(t, a[2], b[2]),
                    Mth.lerp(t, a[3], b[3]), Mth.lerp(t, a[4], b[4]));
        }
        return Ignition.FULL;
    }

    static void blade(VertexConsumer vc, Matrix4f m, ExcaliburGeometry.Pillar pillar, float swing,
                      Ignition light, float length) {
        // One continuous stack from the grip through the point. No mesh switch at ignition.
        float alpha = light.reach();
        int steps = (int) ExcaliburGeometry.PILLAR_HEIGHT;
        float grip = Math.min(.38F, light.width(pillar, 0, length, swing));
        float[] widths = new float[steps];
        for (int i = 0; i < steps; i++) {
            widths[i] = light.width(pillar, (i + .5F) / steps, length, swing);
        }
        // Complete each translucent shell before rendering the next one.
        shell(vc, m, widths, length, grip, 1, .62F, .61F, .04F, .13F * alpha);
        shell(vc, m, widths, length, grip, .46F, 1, .78F, .14F, .17F * alpha);
        shell(vc, m, widths, length, grip, .40F, .24F, .72F, .055F, .88F * alpha);
        shell(vc, m, widths, length, grip, .216F, .216F, .99F, .79F, .97F * alpha);
    }

    private static void shell(VertexConsumer vc, Matrix4f m, float[] widths, float length, float grip,
                              float xScale, float zScale, float green, float blue, float alpha) {
        float x = grip * xScale, z = grip * zScale;
        VoxelLight.drawSection(vc, m, -x, -1.16F, -z, x, 0, z, 1, green, blue, alpha, true, false);
        for (int i = 0; i < widths.length; i++) {
            float y = length * i / widths.length;
            float top = length * (i + 1) / widths.length;
            float nx = widths[i] * xScale, nz = widths[i] * zScale;
            // Connect only the exposed ledge. Full caps would stack dozens of bright planes from below.
            if (x != nx) {
                ledge(vc, m, y, x, z, nx, nz, green, blue, alpha);
                ledge(vc, m, y, -x, -z, -nx, -nz, green, blue, alpha);
            }
            VoxelLight.drawSection(vc, m, -nx, y, -nz, nx, top, nz, 1, green, blue, alpha,
                    false, i + 1 == widths.length);
            x = nx;
            z = nz;
        }
    }

    private static void ledge(VertexConsumer vc, Matrix4f m, float y, float x, float z, float nx, float nz,
                              float green, float blue, float alpha) {
        vc.vertex(m, -x, y, z).color(1F, green, blue, alpha).endVertex();
        vc.vertex(m, x, y, z).color(1F, green, blue, alpha).endVertex();
        vc.vertex(m, nx, y, nz).color(1F, green, blue, alpha).endVertex();
        vc.vertex(m, -nx, y, nz).color(1F, green, blue, alpha).endVertex();
        vc.vertex(m, x, y, z).color(1F, green, blue, alpha).endVertex();
        vc.vertex(m, x, y, -z).color(1F, green, blue, alpha).endVertex();
        vc.vertex(m, nx, y, -nz).color(1F, green, blue, alpha).endVertex();
        vc.vertex(m, nx, y, nz).color(1F, green, blue, alpha).endVertex();
    }

    // Stable per-particle speed and handedness, independent of frame rate.
    static float orbitSpeed(int index) {
        float speed = .105F + .115F * Mth.frac(index * .381966F);
        return (index & 1) == 0 ? speed : -speed;
    }

    static void gather(VertexConsumer vc, Matrix4f local, Matrix4f blade, ExcaliburGeometry.Pillar pillar,
                       float age, float hiltHeight, float swing, Ignition light, float length) {
        // Keep a warm reflection over the actual metal as the same white center extends into the blade.
        if (light.shaft() > 0) {
            float w = .09F + .065F * light.reach();
            float head = length * .93F;
            drawBox(vc, blade, -w, -1.16F, -w, w, head, w, 1, .88F, .46F, .58F * light.shaft());
            drawBox(vc, blade, -2*w, head-.06F, -w, 2*w, head+.06F, w, 1, .92F, .66F, light.shaft());
        }
        if (light.aura() == 0) return;
        float growth = pillar.growth();
        float spread = 2.0F + 9.0F * growth;
        // Renew two expanding ripples at the caster, independent of the falling blade.
        for (int ring = 0; ring < 2; ring++) {
            float t = Mth.frac(age / 32 + ring * .5F);
            float radius = .56F + t * (3.2F + 2 * growth);
            GuardSkillVfx.floorRing(vc, new Matrix4f(local).rotateY(age * (ring == 0 ? .13F : -.19F)), new net.minecraft.world.phys.Vec3(0, -hiltHeight + .12 + t * .58, 0),
                    radius, (1-t) * (1-swing) * .78F * light.aura(), 0xFFDB66);
        }
        // The motes rise from below the hands, gathering faster towards the end of the charge.
        for (int i = 0; i < 76; i++) {
            float t = Mth.frac(age * (0.014F + 0.0001F * age) + i * 0.618034F);
            float angle = i * 2.399963F + age * orbitSpeed(i) * (1 + .24F * growth);
            float radius = spread * (1 - t * t) * (0.55F + 0.45F * Mth.frac(i * 0.37F));
            float x = Mth.cos(angle) * radius;
            float z = Mth.sin(angle) * radius;
            float y = Mth.lerp(t, -hiltHeight, 0.4F);
            float size = 0.028F + Mth.frac(0.48F * i) * 0.058F;
            float a = Mth.sin(t * Mth.PI) * (1 - swing) * light.aura();
            drawBox(vc, local, x - size, y, z - size, x + size, y + size * (2 + 5 * t), z + size, 1, 0.81F, 0.18F, a);
        }
        // Offset bars race up the facets. The outer light narrows as the blade swings forward.
        for (int i = 0; i < 52; i++) {
            float t = Mth.frac(i * 0.618034F + age * (0.022F + (i % 4) * 0.004F));
            float angle = (i % 16) * Mth.TWO_PI / 16 + age * orbitSpeed(i + 77);
            float y = t * length;
            float radius = light.width(pillar, t, length, swing) * (.68F + .46F * Mth.frac(i * .74F));
            float x = Mth.cos(angle) * radius;
            float z = Mth.sin(angle) * radius;
            float size = 0.04F + growth * (0.085F + 0.14F * Mth.frac(i * 0.53F));
            float top = Math.min(length, y + length * (0.04F + (i % 5) * 0.025F));
            drawBox(vc, blade, x - size, y, z - size, x + size, top, z + size,
                    1, 0.80F, 0.15F, Mth.sin(t * Mth.PI) * 0.60F * light.aura());
        }
        float guard = 0.55F + growth * 1.25F;
        drawBox(vc, blade, -guard, -0.08F, -0.12F, guard, 0.13F, 0.12F, 1, 0.86F, 0.28F, 0.80F * light.aura());
    }

    static void cut(VertexConsumer vc, Matrix4f m, float reach, float progress) {
        float front = reach * (1 - (float) Math.pow(1 - Math.min(1, progress * 4.5F), 3));
        float fade = (1 - progress) * (1 - progress);
        float half = ExcaliburGeometry.HALF_WIDTH * (0.65F + 0.35F * fade);
        float center = 2.0F + 0.8F * fade;
        // Horizontal white core and gold mantle. Keep a strong leading face visible head-on.
        drawBox(vc, m, -half, 0.08F, 0, half, center * 2, front, 1, 0.66F, 0.04F, 0.31F * fade);
        drawBox(vc, m, -half * 0.62F, 0.45F, 0, half * 0.62F, center * 1.7F, front, 1, 0.92F, 0.48F, 0.75F * fade);
        drawBox(vc, m, -half * 0.72F, center - 0.28F, 0, half * 0.72F, center + 0.28F, front, 1, 1, 0.85F, fade);
        // A stepped wake recedes from the impact line, revealing the fine cracks underneath.
        for (int z = 0; z < front; z++) {
            float crest = Math.max(0, 1 - (front - z) / 11);
            float h = ExcaliburGeometry.CUT_HEIGHT * fade * (0.42F + 0.58F * crest);
            float width = 0.28F + Mth.frac(z * 0.618034F) * 0.59F;
            float end = Math.min(front, z + 1);
            drawBox(vc, m, -width, 0.1F, z, width, Math.max(0.1F, h), end, 1, 0.82F, 0.18F, 0.40F * fade);
            for (int sign = -1; sign <= 1; sign += 2) {
                float x = sign * (half + progress * (2 + 4 * width));
                float y = Math.max(0, Mth.sin(progress * Mth.PI) * (1 + 6 * width));
                drawBox(vc, m, x - 0.09F, y, z, x + 0.09F, y + 0.15F + width * fade, end, 1, 0.86F, 0.28F, fade);
            }
        }
    }
}

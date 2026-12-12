package net.xuwu.aetherreforged.client.renderer;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.client.vfx.VoxelLight;
import org.joml.Matrix4f;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** Rigid ice pieces from modeling/solar_fracture.bbmodel. Keys are in ticks and arena-local blocks. */
final class SolarFracture {
    private record Piece(boolean core, float[] center, float[] size, float[][] p, float[][] s, float[][] r) {}
    private static final Piece[] PIECES = load();

    private static final float[][] FOCUS = loadFocus();

    static float focus(int axis, float age) { return sample(FOCUS, axis, age); }

    private static float[][] loadFocus() {
        try (var in = new InputStreamReader(Objects.requireNonNull(SolarFracture.class.getResourceAsStream(
                "/assets/aether_reforged/vfx/solar_focus.json")), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(in, float[][].class);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read solar focus track", ex);
        }
    }

    private static Piece[] load() {
        try (var in = new InputStreamReader(Objects.requireNonNull(SolarFracture.class.getResourceAsStream(
                "/assets/aether_reforged/vfx/solar_fracture.json")), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(in, Piece[].class);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read solar fracture tracks", ex);
        }
    }

    private static float sample(float[][] keys, int axis, float age) {
        if (age <= keys[0][0]) return keys[0][axis];
        for (int i = 1; i < keys.length; i++) {
            float[] b = keys[i], a = keys[i - 1];
            if (age <= b[0]) return Mth.lerp((age - a[0]) / (b[0] - a[0]), a[axis], b[axis]);
        }
        return keys[keys.length - 1][axis];
    }

    // Intersect the advancing sphere with the arena floor. Only draw the visible arc inside the caldera.
    static void front(PoseStack poses, MultiBufferSource buffers, Vec3 eye, int radius) {
        if (radius < 36 || radius > 189) return;
        var out = buffers.getBuffer(RenderType.lightning());
        double r = Math.sqrt(radius * radius - 35.5 * 35.5);
        Matrix4f m = new Matrix4f(poses.last().pose()).translate((float) eye.x, (float) eye.y - 35.4F, (float) eye.z);
        for (int i = -88; i <= 88; i++) {
            double angle = i * .016;
            float x = (float) (Math.sin(angle) * r), z = (float) (Math.cos(angle) * r);
            if (x*x + (z-91.5F)*(z-91.5F) > 80*80) continue;
            float w = .32F + (i & 3) * .08F;
            VoxelLight.drawBox(out, m, x-w, -.18F, z-w, x+w, .24F + w, z+w, .28F, .84F, 1, .66F);
            VoxelLight.drawBox(out, m, x-.14F, w, z-.14F, x+.14F, 3*w, z+.14F, .76F, .95F, 1, .76F);
        }
    }

    static void render(PoseStack poses, MultiBufferSource buffers, Vec3 eye, float age) {
        VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        Matrix4f m = new Matrix4f();
        for (int i = 0; i < PIECES.length; i++) {
            Piece part = PIECES[i];
            if (!part.core && eye == null) continue;
            float scale = sample(part.s, 1, age);
            if (scale < 0.01F) continue;
            m.set(poses.last().pose());
            if (!part.core) m.translate((float) eye.x, (float) eye.y, (float) eye.z);
            m.translate(part.center[0] + sample(part.p, 1, age), part.center[1] + sample(part.p, 2, age),
                    part.center[2] + sample(part.p, 3, age));
            m.rotateZYX(sample(part.r, 3, age) * Mth.DEG_TO_RAD, sample(part.r, 2, age) * Mth.DEG_TO_RAD,
                    sample(part.r, 1, age) * Mth.DEG_TO_RAD).scale(scale);
            float x = part.size[0] * 0.5F, y = part.size[1] * 0.5F, z = part.size[2] * 0.5F;
            float tint = (i * 13 % 7) / 7.0F;
            float alpha = Math.min(1, scale * 1.6F);
            VoxelLight.drawBox(out, m, -x, -y, -z, x, y, z, .10F, .42F + .37F * tint, 1, .83F * alpha);
            // A rim of light follows the retreating edges as the frozen eye splits.
            if (age > 69 && age < 98) {
                float edge = Math.min(.09F, x * .25F);
                VoxelLight.drawBox(out, m, -x, -y, z, x, -y + edge, z + edge, .65F, .95F, 1, alpha);
                VoxelLight.drawBox(out, m, -x, -y, z, -x + edge, y, z + edge, .65F, .95F, 1, alpha);
            }
        }
    }

    private SolarFracture() {}
}

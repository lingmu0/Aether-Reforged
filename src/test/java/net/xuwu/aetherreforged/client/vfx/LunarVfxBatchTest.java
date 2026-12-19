package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.ByteOrder;
import java.util.function.Consumer;

/** Exercises the real Forge 1.20.1 builder without opening a game or a GL context. */
public final class LunarVfxBatchTest {
    private static final Matrix4f VIEW = new Matrix4f();
    private static final Vec3 START = new Vec3(0, 0, -5);

    public static void verify() {
        BufferBuilder buffer = new BufferBuilder(1024);
        try {
            LunarRibbonTrails.updateAstralTrail(1, START, .2F, .5F, true, 1);
            checkBatch(buffer, 0, b -> LunarRibbonTrails.emitTracks(b, VIEW, Vec3.ZERO, .025));

            // The next call used to throw Already building! on the first frame of a projectile.
            for (int i = 1; i <= 2; i++) {
                LunarIllusionerParticles.spawnRing(START, i, i + 1, 12, .2F, .6F, 1, .8F, 0, 0);
            }
            checkBatch(buffer, 8, b -> LunarIllusionerParticles.emitRings(b, VIEW, Vec3.ZERO, .5F));
            checkBatch(buffer, 0, b -> LunarIllusionerParticles.emitNeedles(b, VIEW, Vec3.ZERO, .5F));
            LunarIllusionerParticles.spawnNeedle(START, new Vec3(.1, .1, 0), .1F, 6, 8, 1, .5F, 1, 1, 1, 0);
            LunarIllusionerParticles.spawnStar(START, Vec3.ZERO, .4F, .1F, 6, 1, .5F, 1, 1, 1, 0);
            checkBatch(buffer, 4, b -> LunarIllusionerParticles.emitNeedles(b, VIEW, Vec3.ZERO, .5F));
            checkBatch(buffer, 4, b -> LunarIllusionerParticles.emitStars(b, VIEW, Vec3.ZERO,
                    new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), .5F));

            LunarRibbonTrails.updateAstralTrail(1, START.add(.4, 0, 0), .2F, .5F, true, 1);
            checkBatch(buffer, 4, b -> LunarRibbonTrails.emitTracks(b, VIEW, Vec3.ZERO, .025));
            checkBatch(buffer, 0, b -> LunarRibbonTrails.emitTracks(b, VIEW, Vec3.ZERO, .55));
            LunarRibbonTrails.updateAstralTrail(1, START.add(12, 0, 0), .2F, .5F, true, 1);
            checkBatch(buffer, 0, b -> LunarRibbonTrails.emitTracks(b, VIEW, Vec3.ZERO, .025));

            RuntimeException failure = new RuntimeException("interrupted emitter");
            try {
                LunarSpellShaders.buildMesh(buffer, b -> {
                    b.vertex(0, 0, 0);
                    throw failure;
                });
                throw new AssertionError("Lost emitter failure");
            } catch (RuntimeException ex) {
                if (ex != failure) throw ex;
            }
            checkBatch(buffer, 8, b -> LunarIllusionerParticles.emitRings(b, VIEW, Vec3.ZERO, .5F));
            verifyGradient(buffer);
        } finally {
            LunarRibbonTrails.clearAll();
            LunarIllusionerParticles.clearAll();
        }
    }

    private static void checkBatch(BufferBuilder buffer, int expected, Consumer<BufferBuilder> draw) {
        var mesh = LunarSpellShaders.buildMesh(buffer, draw);
        try {
            int count = mesh == null ? 0 : mesh.drawState().vertexCount();
            if (buffer.building() || count != expected || (expected == 0 && mesh != null))
                throw new AssertionError("Expected " + expected + " closed vertices, got " + count);
        } finally {
            if (mesh != null) mesh.release();
        }
    }

    private static void verifyGradient(BufferBuilder buffer) {
        Vec3[] path = {START, START.add(1, 0, 0), START.add(2, 0, 0)};
        var mesh = LunarSpellShaders.buildMesh(buffer, b -> LunarRibbonTrails.emitGradientRibbonWorld(
                b, VIEW, Vec3.ZERO, path, new float[]{0, .38F, 1}, .2F,
                1, .5F, 1, .74F, .24F, 1, .18F, .8F, 1, 1));
        if (mesh == null) throw new AssertionError("Missing gradient trail");
        try {
            var bytes = mesh.vertexBuffer().order(ByteOrder.nativeOrder());
            int stride = DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize();
            // Position (3 floats), UV (2 floats), RGBA (4 bytes).
            if (mesh.drawState().vertexCount() != 8 || bytes.getFloat(12) != 0 || bytes.getFloat(stride + 12) != 1
                    || (bytes.get(23) & 255) != 255 || bytes.get(6 * stride + 23) != 0
                    || (bytes.get(20) & 255) <= (bytes.get(6 * stride + 20) & 255)
                    || bytes.getFloat(6 * stride + 4) != 0)
                throw new AssertionError("Broken ribbon UVs, magenta-to-cyan gradient or taper");
        } finally {
            mesh.release();
        }
    }
}

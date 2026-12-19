package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure Illusioner-style GPU Procedural Particle Engine (zero blurry sprites or heavy cubes!).
 * <p>
 * Batches up to 1,800 crisp resolution-independent particles across 3 sleek geometric modes:
 * <ul>
 *   <li>{@link Kind#STAR_NODE}: 4-pointed astronomical diamond star-flares (✦)</li>
 *   <li>{@link Kind#NEEDLE_STREAK}: velocity-aligned razor light-needles streaking through space</li>
 *   <li>{@link Kind#VECTOR_RING}: expanding razor-thin glowing concentric rings (ground or tilted 3D!)</li>
 * </ul>
 */
public final class LunarIllusionerParticles {
    public enum Kind { STAR_NODE, NEEDLE_STREAK, VECTOR_RING }

    private static final int MAX_PARTICLES = 1800;
    private static final List<Spark> PARTICLES = new ArrayList<>(512);

    private LunarIllusionerParticles() {}

    public static void spawnStar(Vec3 pos, Vec3 vel, float startSize, float endSize, int lifeTicks,
                                 float r, float g, float b, float alpha, float drag, float gravity) {
        add(new Spark(Kind.STAR_NODE, pos, vel, startSize, endSize, lifeTicks, r, g, b, alpha,
                drag, gravity, 0.0F, 0.0F, (float) (Math.random() * Mth.TWO_PI), (float) ((Math.random() - 0.5) * 0.12)));
    }

    public static void spawnNeedle(Vec3 pos, Vec3 vel, float halfWidth, float lengthScale, int lifeTicks,
                                   float r, float g, float b, float alpha, float drag, float gravity) {
        add(new Spark(Kind.NEEDLE_STREAK, pos, vel, halfWidth, lengthScale, lifeTicks, r, g, b, alpha,
                drag, gravity, 0.0F, 0.0F, 0.0F, 0.0F));
    }

    public static void spawnRing(Vec3 pos, float startR, float endR, int lifeTicks,
                                 float r, float g, float b, float alpha,
                                 float tiltXRad, float tiltZRad) {
        add(new Spark(Kind.VECTOR_RING, pos, Vec3.ZERO, startR, endR, lifeTicks, r, g, b, alpha,
                1.0F, 0.0F, tiltXRad, tiltZRad, 0.0F, 0.0F));
    }

    private static void add(Spark s) {
        if (PARTICLES.size() >= MAX_PARTICLES) {
            PARTICLES.remove(0);
        }
        PARTICLES.add(s);
    }

    public static void clientTick() {
        if (Minecraft.getInstance().isPaused()) return;
        for (int i = PARTICLES.size() - 1; i >= 0; i--) {
            Spark s = PARTICLES.get(i);
            s.px = s.x; s.py = s.y; s.pz = s.z;
            s.pRot = s.rot;
            s.x += s.vx; s.y += s.vy; s.z += s.vz;
            s.vx *= s.drag;
            s.vy = s.vy * s.drag + s.gravity;
            s.vz *= s.drag;
            s.rot += s.rotSpd;
            if (++s.age >= s.maxAge) {
                PARTICLES.remove(i);
            }
        }
    }

    public static void clearAll() {
        PARTICLES.clear();
    }

    public static void render(PoseStack ps, Camera camera, float partialTick, float timeSec) {
        if (PARTICLES.isEmpty()) return;

        Vec3 cam = camera.getPosition();
        Matrix4f base = ps.last().pose();
        Quaternionf camRot = camera.rotation();
        Vector3f camRight = new Vector3f(1, 0, 0).rotate(camRot);
        Vector3f camUp = new Vector3f(0, 1, 0).rotate(camRot);

        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);

        try {
            // Pass 1: Expanding razor-thin Vector Rings
            flushRings(base, cam, partialTick, timeSec);
            // Pass 2: Velocity-aligned Needle Streaks
            flushNeedles(base, cam, partialTick, timeSec);
            // Pass 3: Crisp 4-pointed Diamond Star Nodes (✦)
            flushStars(base, cam, camRight, camUp, partialTick, timeSec);
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void flushRings(Matrix4f base, Vec3 cam, float pt, float timeSec) {
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = null;
        Matrix4f m = new Matrix4f();

        for (Spark s : PARTICLES) {
            if (s.kind != Kind.VECTOR_RING) continue;
            float prog = Mth.clamp((s.age + pt) / s.maxAge, 0.0F, 1.0F);
            float ease = 1.0F - (1.0F - prog) * (1.0F - prog);
            float rad = Mth.lerp(ease, s.p0, s.p1);
            if (rad <= 0.02F) continue;
            float a = s.alpha * (1.0F - prog * prog);
            if (a <= 0.015F) continue;

            if (buf == null) {
                LunarSpellShaders.bind(LunarSpellShaders.MODE_VECTOR_RING, timeSec, 0.84F);
                buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            }
            float x = (float) (Mth.lerp(pt, s.px, s.x) - cam.x);
            float y = (float) (Mth.lerp(pt, s.py, s.y) - cam.y);
            float z = (float) (Mth.lerp(pt, s.pz, s.z) - cam.z);
            m.set(base).translate(x, y, z).rotateX(s.tiltX).rotateZ(s.tiltZ);
            LunarVoxelFx.flatQuad(buf, false, m, 0, 0, 0, rad, 0.0F, s.r, s.g, s.b, a);
        }
        if (buf != null) {
            MeshData mesh = buf.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }
    }

    private static void flushNeedles(Matrix4f base, Vec3 cam, float pt, float timeSec) {
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = null;

        for (Spark s : PARTICLES) {
            if (s.kind != Kind.NEEDLE_STREAK) continue;
            float prog = Mth.clamp((s.age + pt) / s.maxAge, 0.0F, 1.0F);
            float fade = prog < 0.10F ? (prog / 0.10F) : (1.0F - prog * prog);
            float a = s.alpha * fade;
            if (a <= 0.015F) continue;

            Vec3 vel = new Vec3(s.vx, s.vy, s.vz);
            double spd = vel.length();
            if (spd < 0.004) continue;
            Vec3 dir = vel.scale(1.0 / spd);
            float halfW = s.p0 * (1.0F - prog * 0.65F);
            float len = Math.max(halfW * 4.0F, (float) (spd * s.p1) * (1.0F - prog * 0.45F));

            if (buf == null) {
                LunarSpellShaders.bind(LunarSpellShaders.MODE_SILK_RIBBON, timeSec, 0.88F);
                buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            }

            Vec3 head = new Vec3(Mth.lerp(pt, s.px, s.x) - cam.x,
                    Mth.lerp(pt, s.py, s.y) - cam.y,
                    Mth.lerp(pt, s.pz, s.z) - cam.z);
            Vec3 tail = head.subtract(dir.scale(len));
            Vec3 toCam = head.lengthSqr() > 1.0e-5 ? head.normalize().reverse() : new Vec3(0, 0, 1);
            Vec3 side = dir.cross(toCam);
            if (side.lengthSqr() < 1.0e-5) side = dir.cross(new Vec3(0, 1, 0));
            side = side.normalize().scale(halfW);

            buf.addVertex(base, (float) (head.x - side.x), (float) (head.y - side.y), (float) (head.z - side.z))
                    .setUv(0.0F, 0.0F).setColor(s.r, s.g, s.b, a);
            buf.addVertex(base, (float) (head.x + side.x), (float) (head.y + side.y), (float) (head.z + side.z))
                    .setUv(1.0F, 0.0F).setColor(s.r, s.g, s.b, a);
            buf.addVertex(base, (float) (tail.x + side.x * 0.15), (float) (tail.y + side.y * 0.15), (float) (tail.z + side.z * 0.15))
                    .setUv(1.0F, 1.0F).setColor(s.r * 0.45F, s.g * 0.65F, s.b, 0.0F);
            buf.addVertex(base, (float) (tail.x - side.x * 0.15), (float) (tail.y - side.y * 0.15), (float) (tail.z - side.z * 0.15))
                    .setUv(0.0F, 1.0F).setColor(s.r * 0.45F, s.g * 0.65F, s.b, 0.0F);
        }
        if (buf != null) {
            MeshData mesh = buf.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }
    }

    private static void flushStars(Matrix4f base, Vec3 cam, Vector3f camRight, Vector3f camUp, float pt, float timeSec) {
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = null;

        for (Spark s : PARTICLES) {
            if (s.kind != Kind.STAR_NODE) continue;
            float prog = Mth.clamp((s.age + pt) / s.maxAge, 0.0F, 1.0F);
            float rad = Mth.lerp(prog, s.p0, s.p1);
            if (rad <= 0.015F) continue;
            float fade = prog < 0.12F ? (prog / 0.12F) : (1.0F - prog * prog);
            float a = s.alpha * fade;
            if (a <= 0.015F) continue;

            if (buf == null) {
                LunarSpellShaders.bind(LunarSpellShaders.MODE_STAR_FLARE, timeSec, 0.86F);
                buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            }

            float x = (float) (Mth.lerp(pt, s.px, s.x) - cam.x);
            float y = (float) (Mth.lerp(pt, s.py, s.y) - cam.y);
            float z = (float) (Mth.lerp(pt, s.pz, s.z) - cam.z);
            float rot = Mth.lerp(pt, s.pRot, s.rot);
            float c = Mth.cos(rot) * rad;
            float sn = Mth.sin(rot) * rad;

            float rx = camRight.x * c - camUp.x * sn;
            float ry = camRight.y * c - camUp.y * sn;
            float rz = camRight.z * c - camUp.z * sn;
            float ux = camRight.x * sn + camUp.x * c;
            float uy = camRight.y * sn + camUp.y * c;
            float uz = camRight.z * sn + camUp.z * c;

            buf.addVertex(base, x - rx - ux, y - ry - uy, z - rz - uz).setUv(0, 1).setColor(s.r, s.g, s.b, a);
            buf.addVertex(base, x + rx - ux, y + ry - uy, z + rz - uz).setUv(1, 1).setColor(s.r, s.g, s.b, a);
            buf.addVertex(base, x + rx + ux, y + ry + uy, z + rz + uz).setUv(1, 0).setColor(s.r, s.g, s.b, a);
            buf.addVertex(base, x - rx + ux, y - ry + uy, z - rz + uz).setUv(0, 0).setColor(s.r, s.g, s.b, a);
        }
        if (buf != null) {
            MeshData mesh = buf.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        }
    }

    private static final class Spark {
        final Kind kind;
        double x, y, z, px, py, pz;
        double vx, vy, vz;
        final float p0, p1;
        final int maxAge;
        int age = 0;
        final float r, g, b, alpha;
        final float drag, gravity;
        final float tiltX, tiltZ;
        float rot, pRot;
        final float rotSpd;

        Spark(Kind kind, Vec3 pos, Vec3 vel, float p0, float p1, int maxAge,
              float r, float g, float b, float alpha, float drag, float gravity,
              float tiltX, float tiltZ, float initRot, float rotSpd) {
            this.kind = kind;
            this.x = this.px = pos.x;
            this.y = this.py = pos.y;
            this.z = this.pz = pos.z;
            this.vx = vel.x; this.vy = vel.y; this.vz = vel.z;
            this.p0 = p0; this.p1 = p1;
            this.maxAge = Math.max(3, maxAge);
            this.r = r; this.g = g; this.b = b; this.alpha = alpha;
            this.drag = drag; this.gravity = gravity;
            this.tiltX = tiltX; this.tiltZ = tiltZ;
            this.rot = this.pRot = initRot;
            this.rotSpd = rotSpd;
        }
    }
}

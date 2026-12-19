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

import java.util.ArrayList;
import java.util.List;

/**
 * Minecraft Dungeons-style 3D Tumbling Glowing Voxel-Cube &amp; Crystal-Shard Particle Engine!
 * <p>
 * Renders up to 1,200 concurrent real 3D rotating, faceted glowing cubes and diamond crystal shards
 * in a single batched draw call shaded through {@link LunarSpellShaders#MODE_VOXEL_CRYSTAL}
 * (automatic GPU facet shading + glowing beveled edges + Fresnel moonlight rim!).
 */
public final class LunarVoxelParticles {
    public enum Shape { CUBE, CRYSTAL_SHARD }

    private static final int MAX_PARTICLES = 1200;
    private static final List<VoxelParticle> PARTICLES = new ArrayList<>(512);

    private LunarVoxelParticles() {}

    public static void spawnCube(Vec3 pos, Vec3 vel, float startSize, float endSize, int lifeTicks,
                                 float r, float g, float b, float alpha,
                                 float drag, float gravity, boolean additive) {
        spawn(Shape.CUBE, pos, vel, startSize, endSize, lifeTicks, r, g, b, alpha, drag, gravity, additive);
    }

    public static void spawnShard(Vec3 pos, Vec3 vel, float startSize, float endSize, int lifeTicks,
                                  float r, float g, float b, float alpha,
                                  float drag, float gravity, boolean additive) {
        spawn(Shape.CRYSTAL_SHARD, pos, vel, startSize, endSize, lifeTicks, r, g, b, alpha, drag, gravity, additive);
    }

    public static void spawn(Shape shape, Vec3 pos, Vec3 vel, float startSize, float endSize, int lifeTicks,
                             float r, float g, float b, float alpha,
                             float drag, float gravity, boolean additive) {
        if (PARTICLES.size() >= MAX_PARTICLES) {
            PARTICLES.remove(0);
        }
        PARTICLES.add(new VoxelParticle(shape, pos, vel, startSize, endSize, Math.max(3, lifeTicks),
                r, g, b, alpha, drag, gravity, additive));
    }

    public static void clientTick() {
        if (Minecraft.getInstance().isPaused()) return;
        for (int i = PARTICLES.size() - 1; i >= 0; i--) {
            VoxelParticle p = PARTICLES.get(i);
            p.px = p.x;
            p.py = p.y;
            p.pz = p.z;
            p.pRx = p.rx;
            p.pRy = p.ry;
            p.pRz = p.rz;
            p.x += p.vx;
            p.y += p.vy;
            p.z += p.vz;
            p.vx *= p.drag;
            p.vy = p.vy * p.drag + p.gravity;
            p.vz *= p.drag;
            p.rx += p.vRx;
            p.ry += p.vRy;
            p.rz += p.vRz;
            if (++p.age >= p.maxAge) {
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

        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        try {
            // Pass 1: Solid-feeling crystalline MC voxel chunks (depth-masked alpha -> zero ghosting!)
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(true);
            LunarSpellShaders.bind(LunarSpellShaders.MODE_VOXEL_CRYSTAL, timeSec, 0.82F);
            flushBatch(base, cam, partialTick, false);

            // Pass 2: Controlled glowing Minecraft Dungeons voxel sparks (balanced non-blown-out additive)
            RenderSystem.depthMask(false);
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            LunarSpellShaders.bind(LunarSpellShaders.MODE_VOXEL_CRYSTAL, timeSec, 0.62F);
            flushBatch(base, cam, partialTick, true);
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void flushBatch(Matrix4f base, Vec3 cam, float pt, boolean additivePass) {
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = null;
        Matrix4f m = new Matrix4f();

        for (VoxelParticle p : PARTICLES) {
            if (p.additive != additivePass) continue;
            float prog = Mth.clamp((p.age + pt) / p.maxAge, 0.0F, 1.0F);
            float size = Mth.lerp(prog, p.startSize, p.endSize);
            if (size <= 0.008F) continue;
            float fade = prog < 0.12F ? (prog / 0.12F) : (1.0F - prog * prog);
            float a = p.alpha * fade;
            if (a <= 0.015F) continue;

            if (buf == null) {
                buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            }
            float x = (float) (Mth.lerp(pt, p.px, p.x) - cam.x);
            float y = (float) (Mth.lerp(pt, p.py, p.y) - cam.y);
            float z = (float) (Mth.lerp(pt, p.pz, p.z) - cam.z);
            float rx = Mth.lerp(pt, p.pRx, p.rx);
            float ry = Mth.lerp(pt, p.pRy, p.ry);
            float rz = Mth.lerp(pt, p.pRz, p.rz);

            m.set(base).translate(x, y, z).rotateY(ry).rotateX(rx).rotateZ(rz);
            if (p.shape == Shape.CRYSTAL_SHARD) {
                // Pure MC 2-block stepped rectangular crystal shard (no sharp triangular pyramids!)
                float s = size;
                LunarVoxelMeshes.box(buf, m, -s * 0.52F, -s * 1.15F, -s * 0.52F, s * 0.52F, s * 1.15F, s * 0.52F, p.r, p.g, p.b, a);
                LunarVoxelMeshes.box(buf, m, -s * 0.78F, -s * 0.48F, -s * 0.78F, s * 0.78F, s * 0.48F, s * 0.78F,
                        p.r * 0.82F, p.g * 0.86F, p.b, a);
            } else {
                LunarVoxelMeshes.box(buf, m, -size, -size, -size, size, size, size, p.r, p.g, p.b, a);
            }
        }

        if (buf != null) {
            MeshData mesh = buf.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
        }
    }

    private static final class VoxelParticle {
        final Shape shape;
        double x, y, z, px, py, pz;
        double vx, vy, vz;
        final float startSize, endSize;
        final int maxAge;
        int age = 0;
        final float r, g, b, alpha;
        float rx, ry, rz, pRx, pRy, pRz;
        final float vRx, vRy, vRz;
        final float drag, gravity;
        final boolean additive;

        VoxelParticle(Shape shape, Vec3 pos, Vec3 vel, float startSize, float endSize, int maxAge,
                      float r, float g, float b, float alpha, float drag, float gravity, boolean additive) {
            this.shape = shape;
            this.x = this.px = pos.x;
            this.y = this.py = pos.y;
            this.z = this.pz = pos.z;
            this.vx = vel.x;
            this.vy = vel.y;
            this.vz = vel.z;
            this.startSize = startSize;
            this.endSize = endSize;
            this.maxAge = maxAge;
            this.r = r;
            this.g = g;
            this.b = b;
            this.alpha = alpha;
            this.drag = drag;
            this.gravity = gravity;
            this.additive = additive;
            this.rx = this.pRx = (float) (Math.random() * Mth.TWO_PI);
            this.ry = this.pRy = (float) (Math.random() * Mth.TWO_PI);
            this.rz = this.pRz = (float) (Math.random() * Mth.TWO_PI);
            this.vRx = (float) ((Math.random() - 0.5) * 0.32);
            this.vRy = (float) ((Math.random() - 0.5) * 0.34);
            this.vRz = (float) ((Math.random() - 0.5) * 0.28);
        }
    }
}

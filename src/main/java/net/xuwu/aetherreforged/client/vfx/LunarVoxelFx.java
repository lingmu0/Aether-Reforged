package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Pure Elden Ring Sorcery 3D Sprite, Crossed-Ribbon, Beam &amp; Billboard Geometry Primitives.
 * <p>
 * Renders crisp nearest-neighbor pixel-art sprites from {@link LunarEldenParticles}
 * (MIT-licensed {@code Iron-Elden-Ring-Particle-library}) in volumetric 3D space with zero
 * clunky cube models. Supports both {@code NEW_ENTITY} format ({@code entityFormat = true})
 * and {@code POSITION_TEX_COLOR} format ({@code entityFormat = false}).
 */
public final class LunarVoxelFx {
    private LunarVoxelFx() {}

    public static boolean isPhase2Color(int argb) {
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        return r > 155 && g < 185;
    }

    public static void vtx(VertexConsumer vc, boolean ef, Matrix4f m,
                           float x, float y, float z, float u, float v,
                           float r, float g, float b, float a,
                           float nx, float ny, float nz) {
        float cr = Mth.clamp(r, 0.0F, 1.0F);
        float cg = Mth.clamp(g, 0.0F, 1.0F);
        float cb = Mth.clamp(b, 0.0F, 1.0F);
        float ca = Mth.clamp(a, 0.0F, 1.0F);
        if (ef) {
            vc.vertex(m, x, y, z)
                    .color(cr, cg, cb, ca)
                    .uv(u, v)
                    .overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(LightTexture.FULL_BRIGHT)
                    .normal(nx, ny, nz).endVertex();
        } else {
            vc.vertex(m, x, y, z)
                    .uv(u, v)
                    .color(cr, cg, cb, ca).endVertex();
        }
    }

    public static void quad(VertexConsumer vc, boolean ef, Matrix4f m,
                            float x0, float y0, float z0, float u0, float v0,
                            float x1, float y1, float z1, float u1, float v1,
                            float x2, float y2, float z2, float u2, float v2,
                            float x3, float y3, float z3, float u3, float v3,
                            float r, float g, float b, float a,
                            float nx, float ny, float nz) {
        vtx(vc, ef, m, x0, y0, z0, u0, v0, r, g, b, a, nx, ny, nz);
        vtx(vc, ef, m, x1, y1, z1, u1, v1, r, g, b, a, nx, ny, nz);
        vtx(vc, ef, m, x2, y2, z2, u2, v2, r, g, b, a, nx, ny, nz);
        vtx(vc, ef, m, x3, y3, z3, u3, v3, r, g, b, a, nx, ny, nz);
    }

    public static Matrix4f axisMatrix(Matrix4f base, Vec3 origin, Vec3 dir, float len) {
        return new Matrix4f(base)
                .translate((float) origin.x, (float) origin.y, (float) origin.z)
                .rotateTowards((float) dir.x, (float) dir.y, (float) dir.z, 0, 1, Math.abs(dir.y) > 0.97F * len ? 1 : 0);
    }

    /**
     * Horizontal XZ quad rotated around Y — used for 64x64 Elden Ring sigils, Mirror-Sea ripples,
     * crescent slash arcs, and tilted planetary rings.
     */
    public static void flatQuad(VertexConsumer vc, boolean ef, Matrix4f m,
                                double cx, double cy, double cz,
                                float radius, float rotRad,
                                float r, float g, float b, float alpha) {
        if (alpha <= 0.01F || radius <= 0.01F) return;
        float c = Mth.cos(rotRad) * radius;
        float s = Mth.sin(rotRad) * radius;
        float x = (float) cx, y = (float) cy, z = (float) cz;
        quad(vc, ef, m,
                x - c + s, y, z - s - c, 0.0F, 0.0F,
                x + c + s, y, z + s - c, 1.0F, 0.0F,
                x + c - s, y, z + s + c, 1.0F, 1.0F,
                x - c - s, y, z - s + c, 0.0F, 1.0F,
                r, g, b, alpha, 0, 1, 0);
    }

    /**
     * Three intersecting volumetric beam planes (0°, 60°, 120° around +Z) with seamless vertical UV scroll.
     * Renders vertical Elden Ring textures ({@code comet_azur_corkscrew}, {@code carian_filament},
     * {@code gravity_filament}, {@code dark_filament}, {@code comet_azur_jet_core}) as rich 3D energy beams!
     */
    public static void crossedBeamPlanes(VertexConsumer vc, boolean ef, Matrix4f axis,
                                         float z0, float z1, float r0, float r1,
                                         int planes, float rotOffset, float v0, float v1,
                                         float r, float g, float b, float a) {
        if (a <= 0.01F || z1 <= z0) return;
        for (int i = 0; i < planes; i++) {
            float ang = rotOffset + (i / (float) planes) * Mth.PI;
            float cx = Mth.cos(ang), sy = Mth.sin(ang);
            float nx = -sy, ny = cx;
            quad(vc, ef, axis,
                    -cx * r0, -sy * r0, z0, 0.0F, v0,
                     cx * r0,  sy * r0, z0, 1.0F, v0,
                     cx * r1,  sy * r1, z1, 1.0F, v1,
                    -cx * r1, -sy * r1, z1, 0.0F, v1,
                    r, g, b, a, nx, ny, 0.0F);
        }
    }

    /**
     * Volumetric 3D crossed-plane sprite along +Z that un-rotates 45° diagonal Elden Ring sprites
     * ({@code carian_needle}, {@code glintstone_shard}, {@code violet_shard}, {@code carian_shard},
     * {@code holy_shard}, {@code comet_azur_jet_stream}) so the tip points dead-straight along +Z!
     */
    public static void crossedDiagonalBlade(VertexConsumer vc, boolean ef, Matrix4f axis,
                                            float zBase, float zTip, float halfW,
                                            int planes, float rollRad,
                                            float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        // Original sprite runs from bottom-left (u=0,v=1) to top-right (u=1,v=0).
        // Mapping diamond corners: base -> (0,1), right -> (1,1), tip -> (1,0), left -> (0,0) aligns tip strictly to +Z!
        float zMid = (zBase + zTip) * 0.5F;
        for (int i = 0; i < planes; i++) {
            float ang = rollRad + (i / (float) planes) * Mth.PI;
            float cx = Mth.cos(ang) * halfW;
            float sy = Mth.sin(ang) * halfW;
            quad(vc, ef, axis,
                    0.0F, 0.0F, zBase, 0.0F, 1.0F,
                     cx,   sy,  zMid,  1.0F, 1.0F,
                    0.0F, 0.0F, zTip,  1.0F, 0.0F,
                    -cx,  -sy,  zMid,  0.0F, 0.0F,
                    r, g, b, a, -sy, cx, 0.0F);
        }
    }

    /**
     * Three intersecting vertical sprite planes (0°, 60°, 120° around +Y) so upright Elden Ring crystal/sigil
     * sprites ({@code carian_crystal}, {@code holy_crystal}, {@code carian_sigil}) appear volumetric from 360°!
     */
    public static void crossedVerticalSprite(VertexConsumer vc, boolean ef, Matrix4f m,
                                             float halfW, float halfH, int planes, float rotY,
                                             float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        for (int i = 0; i < planes; i++) {
            float ang = rotY + (i / (float) planes) * Mth.PI;
            float cx = Mth.cos(ang) * halfW;
            float sz = Mth.sin(ang) * halfW;
            quad(vc, ef, m,
                    -cx, -halfH, -sz, 0.0F, 1.0F,
                     cx, -halfH,  sz, 1.0F, 1.0F,
                     cx,  halfH,  sz, 1.0F, 0.0F,
                    -cx,  halfH, -sz, 0.0F, 0.0F,
                    r, g, b, a, -sz, 0, cx);
        }
    }

    /**
     * Camera-facing billboard sprite inside an EntityRenderer PoseStack (uses live camera orientation so
     * moons, comets, flares &amp; cores look cleanly spherical from every viewing angle).
     */
    public static void entityBillboard(VertexConsumer vc, Matrix4f unrotatedEntityMat,
                                       float ox, float oy, float oz,
                                       float radius, float spinRad,
                                       float r, float g, float b, float a) {
        if (a <= 0.01F || radius <= 0.01F) return;
        Quaternionf camRot = Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation();
        Vector3f right = new Vector3f(1, 0, 0).rotate(camRot);
        Vector3f up = new Vector3f(0, 1, 0).rotate(camRot);
        float c = Mth.cos(spinRad) * radius;
        float s = Mth.sin(spinRad) * radius;

        float rx = right.x * c - up.x * s;
        float ry = right.y * c - up.y * s;
        float rz = right.z * c - up.z * s;
        float ux = right.x * s + up.x * c;
        float uy = right.y * s + up.y * c;
        float uz = right.z * s + up.z * c;

        quad(vc, true, unrotatedEntityMat,
                ox - rx - ux, oy - ry - uy, oz - rz - uz, 0.0F, 1.0F,
                ox + rx - ux, oy + ry - uy, oz + rz - uz, 1.0F, 1.0F,
                ox + rx + ux, oy + ry + uy, oz + rz + uz, 1.0F, 0.0F,
                ox - rx + ux, oy - ry + uy, oz - rz + uz, 0.0F, 0.0F,
                r, g, b, a, 0, 1, 0);
    }
}

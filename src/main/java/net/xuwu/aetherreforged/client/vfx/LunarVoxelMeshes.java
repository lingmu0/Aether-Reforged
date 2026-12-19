package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Hybrid Illusioner × Cartoon Minecraft Voxel Geometry Primitives:
 * <ul>
 *   <li>Dual-layer shader Minecraft Moon Cubes ({@link #voxelMoonCube})</li>
 *   <li>Pure Minecraft stacked-block cartoon voxel models with matching inverted-hull thick-outline emitters
 *       for Ice Spires ({@link #voxelBlockSpire}), Corner Prisms ({@link #voxelBlockPrism}),
 *       Cruciform Cross-Needles ({@link #voxelBlockCrossNeedle}), and 3D Voxel Cross-Stars ({@link #voxelBlockCrossStar})</li>
 *   <li>Illusioner razor-thin vector rings, silky laser planes, plasma arcs, and star-flares</li>
 * </ul>
 */
public final class LunarVoxelMeshes {
    private LunarVoxelMeshes() {}

    private static void vtx(VertexConsumer vc, Matrix4f m, float x, float y, float z,
                            float u, float v, float r, float g, float b, float a) {
        vc.vertex(m, x, y, z)
                .uv(u, v)
                .color(Mth.clamp(r, 0.0F, 1.0F), Mth.clamp(g, 0.0F, 1.0F),
                        Mth.clamp(b, 0.0F, 1.0F), Mth.clamp(a, 0.0F, 1.0F)).endVertex();
    }

    private static void quad(VertexConsumer vc, Matrix4f m,
                             float x0, float y0, float z0, float u0, float v0,
                             float x1, float y1, float z1, float u1, float v1,
                             float x2, float y2, float z2, float u2, float v2,
                             float x3, float y3, float z3, float u3, float v3,
                             float r, float g, float b, float a) {
        vtx(vc, m, x0, y0, z0, u0, v0, r, g, b, a);
        vtx(vc, m, x1, y1, z1, u1, v1, r, g, b, a);
        vtx(vc, m, x2, y2, z2, u2, v2, r, g, b, a);
        vtx(vc, m, x3, y3, z3, u3, v3, r, g, b, a);
    }

    /** Reversed CW winding quad (faces point INWARD for back-face culled inverted-hull thick toon outlines!). */
    private static void invertedQuad(VertexConsumer vc, Matrix4f m,
                                     float x0, float y0, float z0,
                                     float x1, float y1, float z1,
                                     float x2, float y2, float z2,
                                     float x3, float y3, float z3,
                                     float r, float g, float b, float a) {
        vtx(vc, m, x0, y0, z0, 0, 0, r, g, b, a);
        vtx(vc, m, x3, y3, z3, 0, 1, r, g, b, a);
        vtx(vc, m, x2, y2, z2, 1, 1, r, g, b, a);
        vtx(vc, m, x1, y1, z1, 1, 0, r, g, b, a);
    }

    /** Crisp 6-face outward CCW Minecraft voxel block with full [0..1] UVs on every face. */
    public static void box(VertexConsumer vc, Matrix4f m,
                           float x0, float y0, float z0, float x1, float y1, float z1,
                           float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        quad(vc, m, x0, y1, z0, 0, 0, x0, y1, z1, 0, 1, x1, y1, z1, 1, 1, x1, y1, z0, 1, 0, r, g, b, a);
        quad(vc, m, x0, y0, z1, 0, 0, x0, y0, z0, 0, 1, x1, y0, z0, 1, 1, x1, y0, z1, 1, 0, r, g, b, a);
        quad(vc, m, x0, y0, z1, 0, 1, x1, y0, z1, 1, 1, x1, y1, z1, 1, 0, x0, y1, z1, 0, 0, r, g, b, a);
        quad(vc, m, x1, y0, z0, 0, 1, x0, y0, z0, 1, 1, x0, y1, z0, 1, 0, x1, y1, z0, 0, 0, r, g, b, a);
        quad(vc, m, x1, y0, z1, 0, 1, x1, y0, z0, 1, 1, x1, y1, z0, 1, 0, x1, y1, z1, 0, 0, r, g, b, a);
        quad(vc, m, x0, y0, z0, 0, 1, x0, y0, z1, 1, 1, x0, y1, z1, 1, 0, x0, y1, z0, 0, 0, r, g, b, a);
    }

    /**
     * Inverted-hull extruded box (expanded outward by {@code pad}, emitted with inward CW winding).
     * Rendered with {@code enableCull()} so only outer silhouette back-faces appear as a thick bold cartoon outline!
     */
    public static void invertedBox(VertexConsumer vc, Matrix4f m,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   float pad, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        float ax0 = x0 - pad, ay0 = y0 - pad, az0 = z0 - pad;
        float ax1 = x1 + pad, ay1 = y1 + pad, az1 = z1 + pad;
        invertedQuad(vc, m, ax0, ay1, az0, ax0, ay1, az1, ax1, ay1, az1, ax1, ay1, az0, r, g, b, a);
        invertedQuad(vc, m, ax0, ay0, az1, ax0, ay0, az0, ax1, ay0, az0, ax1, ay0, az1, r, g, b, a);
        invertedQuad(vc, m, ax0, ay0, az1, ax1, ay0, az1, ax1, ay1, az1, ax0, ay1, az1, r, g, b, a);
        invertedQuad(vc, m, ax1, ay0, az0, ax0, ay0, az0, ax0, ay1, az0, ax1, ay1, az0, r, g, b, a);
        invertedQuad(vc, m, ax1, ay0, az1, ax1, ay0, az0, ax1, ay1, az0, ax1, ay1, az1, r, g, b, a);
        invertedQuad(vc, m, ax0, ay0, az0, ax0, ay0, az1, ax0, ay1, az1, ax0, ay1, az0, r, g, b, a);
    }

    /** Outward-inflated CCW box for translucent outer shader shell pass ({@link LunarSpellShaders#MODE_MOON_CUBE_OUTER}). */
    public static void shellBox(VertexConsumer vc, Matrix4f m,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                float pad, float r, float g, float b, float a) {
        box(vc, m, x0 - pad, y0 - pad, z0 - pad, x1 + pad, y1 + pad, z1 + pad, r, g, b, a);
    }

    /** Unified dual-layer voxel block helper: core box when {@code shellPad <= 0}, outward translucent shader shell when {@code > 0}. */
    public static void toonBox(VertexConsumer vc, Matrix4f m,
                               float x0, float y0, float z0, float x1, float y1, float z1,
                               float shellPad, float r, float g, float b, float a) {
        if (shellPad > 0.0F) {
            shellBox(vc, m, x0, y0, z0, x1, y1, z1, shellPad, r, g, b, a);
        } else {
            box(vc, m, x0, y0, z0, x1, y1, z1, r, g, b, a);
        }
    }

    /** Crisp Minecraft Cube for Dual-Layer Shader Full Moon, Dark Moon &amp; Total Eclipse Falling Moon. */
    public static void voxelMoonCube(VertexConsumer vc, Matrix4f m, float halfSize,
                                     float r, float g, float b, float a) {
        box(vc, m, -halfSize, -halfSize, -halfSize, halfSize, halfSize, halfSize, r, g, b, a);
    }

    /**
     * Sleek floating Celestial Mirror Plate oriented in the XY plane (front reflective surface faces +Z!).
     * Used with {@link LunarSpellShaders#MODE_ASTRAL_MIRROR} + outer {@link LunarSpellShaders#MODE_MOON_CUBE_OUTER} frame.
     */
    public static void astralMirrorSlab(VertexConsumer vc, Matrix4f m,
                                        float halfW, float halfH, float halfDepth,
                                        float r, float g, float b, float a) {
        box(vc, m, -halfW, -halfH, -halfDepth, halfW, halfH, halfDepth, r, g, b, a);
    }

    /**
     * Clean 2-Tier Stepped Minecraft Voxel Ice Spire (两层阶梯冰锥):
     * Tier 1 wide base crystal block + Tier 2 tall slender upper crystal block!
     * Supports both Shader Inner Core ({@code shellPad = 0}) and Outer Translucent Energy Shell ({@code shellPad > 0})!
     */
    public static void voxelBlockSpire(VertexConsumer vc, Matrix4f m,
                                       float baseR, float midR, float height, int detail,
                                       float shellPad, float r, float g, float b, float a) {
        if (a <= 0.01F || height <= 0.05F) return;
        boolean shell = shellPad > 0.0F;
        float w0 = baseR;
        float w1 = Math.max(baseR * 0.54F, midR * 0.72F);
        float splitY = height * 0.44F;

        if (shell) {
            // Outer translucent plasma-glass shader shell cleanly hugging both tiers without protruding below ground!
            box(vc, m, -w0 - shellPad, 0.0F, -w0 - shellPad, w0 + shellPad, splitY + shellPad, w0 + shellPad, r, g, b, a);
            box(vc, m, -w1 - shellPad, splitY, -w1 - shellPad, w1 + shellPad, height + shellPad, w1 + shellPad, r, g, b, a);
        } else {
            // Tier 1: Lower wide frosted ice base block
            box(vc, m, -w0, 0.0F,   -w0, w0, splitY, w0, r * 0.84F, g * 0.90F, b, a);
            // Tier 2: Tall slender upper ice spire block
            box(vc, m, -w1, splitY, -w1, w1, height, w1, r, g, b, a);
        }
    }

    /**
     * Pure Minecraft Voxel Stacked-Block Cartoon Corner Prism Monolith (大招四个角 / 星棱柱):
     * 7 stepped orthogonal crystal tiers + bold square waist collar blocks!
     */
    public static void voxelBlockPrism(VertexConsumer vc, Matrix4f m,
                                       float rx, float ry, float rz,
                                       float outlinePad, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        boolean out = outlinePad > 0.0F;
        // Center widest crystal core block + bold stepped cross-flange blocks
        toonBox(vc, m, -rx, -ry * 0.24F, -rz, rx, ry * 0.24F, rz, outlinePad, r, g, b, a);
        toonBox(vc, m, -rx * 1.18F, -ry * 0.10F, -rz * 0.58F, rx * 1.18F, ry * 0.10F, rz * 0.58F, outlinePad,
                out ? r : Math.min(1.0F, r + 0.10F), out ? g : Math.min(1.0F, g + 0.08F), b, a);
        toonBox(vc, m, -rx * 0.58F, -ry * 0.10F, -rz * 1.18F, rx * 0.58F, ry * 0.10F, rz * 1.18F, outlinePad,
                out ? r : Math.min(1.0F, r + 0.10F), out ? g : Math.min(1.0F, g + 0.08F), b, a);
        // Upper & lower stepped shoulder blocks
        toonBox(vc, m, -rx * 0.74F,  ry * 0.24F, -rz * 0.74F, rx * 0.74F,  ry * 0.56F, rz * 0.74F, outlinePad,
                out ? r : Math.min(1.0F, r + 0.06F), out ? g : Math.min(1.0F, g + 0.06F), b, a);
        toonBox(vc, m, -rx * 0.74F, -ry * 0.56F, -rz * 0.74F, rx * 0.74F, -ry * 0.24F, rz * 0.74F, outlinePad,
                out ? r : r * 0.86F, out ? g : g * 0.88F, b, a);
        // Upper & lower slender shaft blocks
        toonBox(vc, m, -rx * 0.46F,  ry * 0.56F, -rz * 0.46F, rx * 0.46F,  ry * 0.82F, rz * 0.46F, outlinePad,
                out ? r : Math.min(1.0F, r + 0.14F), out ? g : Math.min(1.0F, g + 0.14F), b, a);
        toonBox(vc, m, -rx * 0.46F, -ry * 0.82F, -rz * 0.46F, rx * 0.46F, -ry * 0.56F, rz * 0.46F, outlinePad,
                out ? r : r * 0.76F, out ? g : g * 0.80F, b, a);
        // Top & bottom crisp square pixel-cap cubes
        toonBox(vc, m, -rx * 0.22F,  ry * 0.82F, -rz * 0.22F, rx * 0.22F,  ry,         rz * 0.22F, outlinePad,
                out ? r : Math.min(1.0F, r + 0.24F), out ? g : Math.min(1.0F, g + 0.22F), b, a);
        toonBox(vc, m, -rx * 0.22F, -ry,         -rz * 0.22F, rx * 0.22F, -ry * 0.82F, rz * 0.22F, outlinePad,
                out ? r : r * 0.70F, out ? g : g * 0.74F, b, a);
    }

    /**
     * Pure Minecraft Voxel Stacked-Block Cartoon Cross-Needle / Star-Lance (十字光针弹幕 / 浮游星剑):
     * Orthogonal stacked-block cruciform cross-needle pointing along +Z with bold cartoon outline support!
     */
    public static void voxelBlockCrossNeedle(VertexConsumer vc, Matrix4f axis, float scale,
                                             float outlinePad, float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        boolean out = outlinePad > 0.0F;
        float s = scale;
        // Rear pommel cube & grip shaft block
        toonBox(vc, axis, -0.11F * s, -0.11F * s, -0.82F * s, 0.11F * s, 0.11F * s, -0.58F * s, outlinePad,
                out ? r : 0.96F, out ? g : 0.82F, out ? b : 0.40F, a);
        toonBox(vc, axis, -0.075F * s, -0.075F * s, -0.58F * s, 0.075F * s, 0.075F * s, -0.10F * s, outlinePad,
                out ? r : r * 0.72F, out ? g : g * 0.74F, b, a);
        // Bold cruciform cross-needle wings (both X and Y stepped cross arms -> unmistakable 十字光针 silhouette!)
        toonBox(vc, axis, -0.56F * s, -0.085F * s, -0.12F * s, 0.56F * s, 0.085F * s, 0.12F * s, outlinePad,
                out ? r : Math.min(1.0F, r + 0.16F), out ? g : Math.min(1.0F, g + 0.14F), b, a);
        toonBox(vc, axis, -0.74F * s, -0.055F * s, -0.06F * s, 0.74F * s, 0.055F * s, 0.06F * s, outlinePad, r, g, b, a);
        toonBox(vc, axis, -0.085F * s, -0.44F * s, -0.10F * s, 0.085F * s, 0.44F * s, 0.10F * s, outlinePad,
                out ? r : Math.min(1.0F, r + 0.16F), out ? g : Math.min(1.0F, g + 0.14F), b, a);
        toonBox(vc, axis, -0.17F * s, -0.17F * s, -0.16F * s, 0.17F * s, 0.17F * s, 0.16F * s, outlinePad,
                out ? r : 0.96F, out ? g : 0.92F, out ? b : 1.00F, a);
        // 5-tier stepped orthogonal Minecraft voxel needle blade along +Z!
        toonBox(vc, axis, -0.21F * s, -0.085F * s, 0.14F * s, 0.21F * s, 0.085F * s, 0.96F * s, outlinePad, r, g, b, a);
        toonBox(vc, axis, -0.16F * s, -0.075F * s, 0.96F * s, 0.16F * s, 0.075F * s, 1.56F * s, outlinePad,
                out ? r : Math.min(1.0F, r + 0.08F), out ? g : Math.min(1.0F, g + 0.08F), b, a);
        toonBox(vc, axis, -0.115F * s, -0.065F * s, 1.56F * s, 0.115F * s, 0.065F * s, 2.02F * s, outlinePad,
                out ? r : Math.min(1.0F, r + 0.16F), out ? g : Math.min(1.0F, g + 0.14F), b, a);
        toonBox(vc, axis, -0.068F * s, -0.055F * s, 2.02F * s, 0.068F * s, 0.055F * s, 2.40F * s, outlinePad,
                out ? r : Math.min(1.0F, r + 0.24F), out ? g : Math.min(1.0F, g + 0.22F), b, a);
        // Raised central needle spine block
        toonBox(vc, axis, -0.06F * s, -0.12F * s, 0.16F * s, 0.06F * s, 0.12F * s, 1.72F * s, outlinePad,
                out ? r : r * 0.70F, out ? g : g * 0.78F, b, a);
    }

    /**
     * Pure Minecraft Voxel Stacked-Block 3D Cross-Needle Star (体素十字星芒 / 十字光针星核):
     * 6-way stepped orthogonal rectangular light-needle arms radiating from a chunky cubic diamond center!
     * Looks like a stylized cartoon 3D Minecraft pixel-star with thick bold comic outlines!
     */
    public static void voxelBlockCrossStar(VertexConsumer vc, Matrix4f m, float armLen, float coreHalf,
                                           float outlinePad, float r, float g, float b, float a) {
        if (a <= 0.01F || armLen <= 0.02F) return;
        boolean out = outlinePad > 0.0F;
        float c = coreHalf;
        float w1 = c * 0.62F;
        float w2 = c * 0.34F;
        float l1 = armLen * 0.56F;
        float l2 = armLen;

        // Bright stepped center voxel core cube
        toonBox(vc, m, -c, -c, -c, c, c, c, outlinePad,
                out ? r : Math.min(1.0F, r + 0.26F), out ? g : Math.min(1.0F, g + 0.24F), b, a);
        // +Y / -Y tall vertical cross-needle arms (slightly taller for iconic ✦ silhouette!)
        float v1 = l1 * 1.18F, v2 = l2 * 1.24F;
        toonBox(vc, m, -w1, -v1, -w1, w1, v1, w1, outlinePad, r, g, b, a);
        toonBox(vc, m, -w2, -v2, -w2, w2, v2, w2, outlinePad,
                out ? r : Math.min(1.0F, r + 0.16F), out ? g : Math.min(1.0F, g + 0.14F), b, a);
        // +X / -X horizontal cross-needle arms
        toonBox(vc, m, -l1, -w1, -w1, l1, w1, w1, outlinePad, r, g, b, a);
        toonBox(vc, m, -l2, -w2, -w2, l2, w2, w2, outlinePad,
                out ? r : Math.min(1.0F, r + 0.16F), out ? g : Math.min(1.0F, g + 0.14F), b, a);
        // +Z / -Z depth cross-needle arms (full 3D Minecraft voxel cross from every angle!)
        toonBox(vc, m, -w1, -w1, -l1, w1, w1, l1, outlinePad,
                out ? r : r * 0.90F, out ? g : g * 0.92F, b, a);
        toonBox(vc, m, -w2, -w2, -l2, w2, w2, l2, outlinePad, r, g, b, a);
    }

    /**
     * Camera-facing 4-pointed diamond astronomical star-flare quad (for {@link LunarSpellShaders#MODE_STAR_FLARE}).
     */
    public static void starFlareBillboard(VertexConsumer vc, Matrix4f mat,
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

        quad(vc, mat,
                ox - rx - ux, oy - ry - uy, oz - rz - uz, 0.0F, 1.0F,
                ox + rx - ux, oy + ry - uy, oz + rz - uz, 1.0F, 1.0F,
                ox + rx + ux, oy + ry + uy, oz + rz + uz, 1.0F, 0.0F,
                ox - rx + ux, oy - ry + uy, oz - rz + uz, 0.0F, 0.0F,
                r, g, b, a);
    }

    /** Razor-thin glowing Illusioner vector ring quad ({@link LunarSpellShaders#MODE_VECTOR_RING}) in XZ plane. */
    public static void vectorRingQuad(VertexConsumer vc, Matrix4f m, float radius,
                                      float r, float g, float b, float a) {
        if (a <= 0.01F || radius <= 0.02F) return;
        float s = radius / 0.91F;
        quad(vc, m,
                -s, 0.0F, -s, 0.0F, 0.0F,
                 s, 0.0F, -s, 1.0F, 0.0F,
                 s, 0.0F,  s, 1.0F, 1.0F,
                -s, 0.0F,  s, 0.0F, 1.0F,
                r, g, b, a);
    }

    /** Vertical quad in XY plane for {@link LunarSpellShaders#MODE_PLASMA_RIFT}. */
    public static void plasmaRiftQuad(VertexConsumer vc, Matrix4f m, float halfW, float halfH,
                                      float r, float g, float b, float a) {
        if (a <= 0.01F || halfW <= 0.02F || halfH <= 0.02F) return;
        quad(vc, m,
                -halfW, -halfH, 0.0F, 0.0F, 1.0F,
                 halfW, -halfH, 0.0F, 1.0F, 1.0F,
                 halfW,  halfH, 0.0F, 1.0F, 0.0F,
                -halfW,  halfH, 0.0F, 0.0F, 0.0F,
                r, g, b, a);
    }

    /** 3 intersecting silky laser-beam planes along +Z ({@link LunarSpellShaders#MODE_SILK_RIBBON}). */
    public static void laserBeamPlanes(VertexConsumer vc, Matrix4f axis,
                                       float z0, float z1, float r0, float r1,
                                       int planes, float spinRad, float v0, float v1,
                                       float r, float g, float b, float a) {
        if (a <= 0.01F || z1 <= z0) return;
        for (int i = 0; i < planes; i++) {
            float ang = spinRad + (i / (float) planes) * Mth.PI;
            float cx = Mth.cos(ang);
            float sy = Mth.sin(ang);
            quad(vc, axis,
                    -cx * r0, -sy * r0, z0, 0.0F, v0,
                     cx * r0,  sy * r0, z0, 1.0F, v0,
                     cx * r1,  sy * r1, z1, 1.0F, v1,
                    -cx * r1, -sy * r1, z1, 0.0F, v1,
                    r, g, b, a);
        }
    }

    public static void plasmaLightningArc(BufferBuilder buf, Matrix4f worldMat,
                                          Vec3 relStart, Vec3 relEnd, float halfWidth, int segments,
                                          float jitter, int seed, boolean withForks,
                                          float rHead, float gHead, float bHead,
                                          float rTail, float gTail, float bTail, float a) {
        plasmaLightningArcWithCam(buf, worldMat, Vec3.ZERO, relStart, relEnd, halfWidth, segments, jitter, seed,
                withForks, rHead, gHead, bHead, rTail, gTail, bTail, a);
    }

    public static void plasmaLightningArcWithCam(BufferBuilder buf, Matrix4f mat, Vec3 camInSpace,
                                                 Vec3 start, Vec3 end, float halfWidth, int segments,
                                                 float jitter, int seed, boolean withForks,
                                                 float rHead, float gHead, float bHead,
                                                 float rTail, float gTail, float bTail, float a) {
        if (a <= 0.01F || segments < 2) return;
        Vec3 dir = end.subtract(start);
        double len = dir.length();
        if (len < 0.08) return;
        Vec3 fwd = dir.scale(1.0 / len);
        Vec3 upRef = Math.abs(fwd.y) > 0.92 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = fwd.cross(upRef).normalize();
        Vec3 ortho = right.cross(fwd).normalize();

        Vec3[] pts = new Vec3[segments + 1];
        pts[0] = start;
        pts[segments] = end;
        for (int i = 1; i < segments; i++) {
            double f = i / (double) segments;
            double env = Math.sin(f * Math.PI);
            float jx = (hash(seed + i * 31) * 2.0F - 1.0F) * jitter * (float) env;
            float jz = (hash(seed + i * 67 + 13) * 2.0F - 1.0F) * jitter * (float) env;
            pts[i] = start.lerp(end, f).add(right.scale(jx)).add(ortho.scale(jz));
        }

        LunarRibbonTrails.emitGradientRibbonWithCam(buf, mat, camInSpace, pts, halfWidth, halfWidth * 0.72F,
                rHead, gHead, bHead,
                (rHead + rTail) * 0.5F, (gHead + gTail) * 0.5F, (bHead + bTail) * 0.5F,
                rTail, gTail, bTail,
                a, a * 0.92F);

        if (withForks) {
            for (int i = 2; i <= segments - 2; i += 3) {
                float sideSign = (hash(seed + i * 97) > 0.5F) ? 1.0F : -1.0F;
                float ozSign = hash(seed + i * 53) * 2.0F - 1.0F;
                Vec3 forkEnd = pts[i]
                        .add(fwd.scale(len * 0.24))
                        .add(right.scale(sideSign * (jitter * 1.35 + 0.95)))
                        .add(ortho.scale(ozSign * (jitter * 1.1 + 0.65)));
                Vec3 mid1 = pts[i].lerp(forkEnd, 0.38)
                        .add(right.scale(sideSign * 0.36)).add(ortho.scale(-ozSign * 0.28));
                Vec3 mid2 = pts[i].lerp(forkEnd, 0.72)
                        .add(right.scale(-sideSign * 0.22)).add(ortho.scale(ozSign * 0.32));
                Vec3[] fPts = new Vec3[]{pts[i], mid1, mid2, forkEnd};
                LunarRibbonTrails.emitGradientRibbonWithCam(buf, mat, camInSpace, fPts, halfWidth * 0.55F, halfWidth * 0.14F,
                        rHead, gHead, bHead, rTail, gTail, bTail, rTail * 0.7F, gTail * 0.85F, bTail,
                        a * 0.86F, 0.0F);
            }
        }
    }

    /**
     * Sleek dark-astral faceted octahedral crystal monolith (for {@link LunarSpellShaders#MODE_CRYSTAL_PRISM}).
     */
    public static void octaCrystal(VertexConsumer vc, Matrix4f m,
                                   float rx, float ry, float rz,
                                   float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        float[][] eq = {
                { rx, 0,  0},
                {  0, 0, rz},
                {-rx, 0,  0},
                {  0, 0,-rz}
        };
        for (int i = 0; i < 4; i++) {
            float[] p0 = eq[i];
            float[] p1 = eq[(i + 1) & 3];
            quad(vc, m,
                    p0[0], 0.0F, p0[2], 0.0F, 1.0F,
                    p1[0], 0.0F, p1[2], 1.0F, 1.0F,
                    0.0F,  ry,   0.0F,  0.55F, 0.0F,
                    0.0F,  ry,   0.0F,  0.45F, 0.0F,
                    r, g, b, a);
            quad(vc, m,
                    p1[0], 0.0F, p1[2], 1.0F, 0.0F,
                    p0[0], 0.0F, p0[2], 0.0F, 0.0F,
                    0.0F, -ry,   0.0F,  0.45F, 1.0F,
                    0.0F, -ry,   0.0F,  0.55F, 1.0F,
                    r * 0.82F, g * 0.86F, b, a);
        }
    }

    public static void facetedSpire(VertexConsumer vc, Matrix4f m,
                                    float baseR, float midR, float height, int sides, float twistRad,
                                    float r, float g, float b, float a) {
        voxelBlockSpire(vc, m, baseR, midR, height, sides, 0.0F, r, g, b, a);
    }

    /**
     * Restored sleek Illusioner 4-facet tapered crystalline diamond astral lance / cross-needle along +Z!
     */
    public static void voxelStarSword(VertexConsumer vc, Matrix4f axis, float scale,
                                      float r, float g, float b, float a) {
        if (a <= 0.01F) return;
        float s = scale;
        float w = 0.24F * s;
        float h = 0.075F * s;
        float zTail = -0.75F * s;
        float zMid = 0.35F * s;
        float zTip = 2.45F * s;

        quad(vc, axis, -w, 0, zMid, 0, 1,  0,  h, zMid, 1, 1, 0, 0, zTip, 0.55F, 0, 0, 0, zTip, 0.45F, 0, r, g, b, a);
        quad(vc, axis,  0,  h, zMid, 0, 1,  w, 0, zMid, 1, 1, 0, 0, zTip, 0.55F, 0, 0, 0, zTip, 0.45F, 0, r, g, b, a);
        quad(vc, axis,  w, 0, zMid, 0, 1,  0, -h, zMid, 1, 1, 0, 0, zTip, 0.55F, 0, 0, 0, zTip, 0.45F, 0, r * 0.85F, g * 0.85F, b, a);
        quad(vc, axis,  0, -h, zMid, 0, 1, -w, 0, zMid, 1, 1, 0, 0, zTip, 0.55F, 0, 0, 0, zTip, 0.45F, 0, r * 0.85F, g * 0.85F, b, a);

        quad(vc, axis,  0,  h, zMid, 1, 0, -w, 0, zMid, 0, 0, 0, 0, zTail, 0.45F, 1, 0, 0, zTail, 0.55F, 1, r * 0.72F, g * 0.78F, b, a);
        quad(vc, axis,  w, 0, zMid, 1, 0,  0,  h, zMid, 0, 0, 0, 0, zTail, 0.45F, 1, 0, 0, zTail, 0.55F, 1, r * 0.72F, g * 0.78F, b, a);
        quad(vc, axis,  0, -h, zMid, 1, 0,  w, 0, zMid, 0, 0, 0, 0, zTail, 0.45F, 1, 0, 0, zTail, 0.55F, 1, r * 0.64F, g * 0.72F, b, a);
        quad(vc, axis, -w, 0, zMid, 1, 0,  0, -h, zMid, 0, 0, 0, 0, zTail, 0.45F, 1, 0, 0, zTail, 0.55F, 1, r * 0.64F, g * 0.72F, b, a);

        float cw = 0.52F * s;
        box(vc, axis, -cw, -0.04F * s, 0.08F * s, cw, 0.04F * s, 0.22F * s, r, g, b, a);
    }

    public static void voxelRing(VertexConsumer vc, Matrix4f m,
                                 float innerR, float outerR, float halfThick, int segs, float yOff,
                                 float r, float g, float b, float a) {
        if (a <= 0.01F || outerR <= innerR) return;
        float yTop = yOff + halfThick;
        float yBot = yOff - halfThick;
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float ix0 = c0 * innerR, iz0 = s0 * innerR;
            float ix1 = c1 * innerR, iz1 = s1 * innerR;
            float ox0 = c0 * outerR, oz0 = s0 * outerR;
            float ox1 = c1 * outerR, oz1 = s1 * outerR;
            float u0 = (i / (float) segs) * 4.0F;
            float u1 = ((i + 1) / (float) segs) * 4.0F;

            quad(vc, m, ix0, yTop, iz0, 0, u0, ox0, yTop, oz0, 1, u0, ox1, yTop, oz1, 1, u1, ix1, yTop, iz1, 0, u1, r, g, b, a);
            quad(vc, m, ox0, yBot, oz0, 1, u0, ix0, yBot, iz0, 0, u0, ix1, yBot, iz1, 0, u1, ox1, yBot, oz1, 1, u1, r, g, b, a);
            quad(vc, m, ox0, yBot, oz0, 0, u0, ox1, yBot, oz1, 0, u1, ox1, yTop, oz1, 1, u1, ox0, yTop, oz0, 1, u0, r, g, b, a);
            quad(vc, m, ix1, yBot, iz1, 0, u1, ix0, yBot, iz0, 0, u0, ix0, yTop, iz0, 1, u0, ix1, yTop, iz1, 1, u1, r, g, b, a);
        }
    }

    public static void voxelSphere(VertexConsumer vc, Matrix4f m, float radius, int latBands, int lonSegs,
                                   float r, float g, float b, float a) {
        if (a <= 0.01F || radius <= 0.01F) return;
        for (int lat = 0; lat < latBands; lat++) {
            float v0 = lat / (float) latBands;
            float v1 = (lat + 1) / (float) latBands;
            float p0 = (v0 - 0.5F) * Mth.PI;
            float p1 = (v1 - 0.5F) * Mth.PI;
            float y0 = Mth.sin(p0) * radius, r0 = Mth.cos(p0) * radius;
            float y1 = Mth.sin(p1) * radius, r1 = Mth.cos(p1) * radius;
            for (int lon = 0; lon < lonSegs; lon++) {
                float u0 = lon / (float) lonSegs;
                float u1 = (lon + 1) / (float) lonSegs;
                float a0 = u0 * Mth.TWO_PI;
                float a1 = u1 * Mth.TWO_PI;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                quad(vc, m,
                        c0 * r0, y0, s0 * r0, u0, v0,
                        c1 * r0, y0, s1 * r0, u1, v0,
                        c1 * r1, y1, s1 * r1, u1, v1,
                        c0 * r1, y1, s0 * r1, u0, v1,
                        r, g, b, a);
            }
        }
    }

    public static void voxelBeamCylinder(VertexConsumer vc, Matrix4f axis,
                                         float z0, float z1, float r0, float r1,
                                         int sides, float spinRad, float v0, float v1,
                                         float r, float g, float b, float a) {
        if (a <= 0.01F || z1 <= z0) return;
        for (int i = 0; i < sides; i++) {
            float a0 = spinRad + (i / (float) sides) * Mth.TWO_PI;
            float a1 = spinRad + ((i + 1) / (float) sides) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float u0 = i / (float) sides;
            float u1 = (i + 1) / (float) sides;
            quad(vc, axis,
                    c0 * r0, s0 * r0, z0, u0, v0,
                    c1 * r0, s1 * r0, z0, u1, v0,
                    c1 * r1, s1 * r1, z1, u1, v1,
                    c0 * r1, s0 * r1, z1, u0, v1,
                    r, g, b, a);
        }
    }

    public static void helicalRibbon(VertexConsumer vc, Matrix4f axis,
                                     float z0, float z1, float orbitR0, float orbitR1,
                                     float ribbonHalfW, float turns, float phaseRad, int steps,
                                     float r, float g, float b, float a) {
        if (a <= 0.01F || z1 <= z0 || steps < 2) return;
        float len = z1 - z0;
        for (int i = 0; i < steps; i++) {
            float t0 = i / (float) steps;
            float t1 = (i + 1) / (float) steps;
            float za = z0 + len * t0;
            float zb = z0 + len * t1;
            float ra = Mth.lerp(t0, orbitR0, orbitR1);
            float rb = Mth.lerp(t1, orbitR0, orbitR1);
            float angA = phaseRad + t0 * turns * Mth.TWO_PI;
            float angB = phaseRad + t1 * turns * Mth.TWO_PI;

            float ca = Mth.cos(angA), sa = Mth.sin(angA);
            float cb = Mth.cos(angB), sb = Mth.sin(angB);
            float txA = -sa * ribbonHalfW, tyA = ca * ribbonHalfW;
            float txB = -sb * ribbonHalfW, tyB = cb * ribbonHalfW;

            float cxA = ca * ra, cyA = sa * ra;
            float cxB = cb * rb, cyB = sb * rb;

            quad(vc, axis,
                    cxA - txA, cyA - tyA, za, 0.0F, t0 * 4.0F,
                    cxA + txA, cyA + tyA, za, 1.0F, t0 * 4.0F,
                    cxB + txB, cyB + tyB, zb, 1.0F, t1 * 4.0F,
                    cxB - txB, cyB - tyB, zb, 0.0F, t1 * 4.0F,
                    r, g, b, a);
        }
    }

    public static void voxelCrescentBlade(VertexConsumer vc, Matrix4f m,
                                          float outerR, float maxBladeDepth, float maxHalfThick,
                                          float arcSpanRad, int segs,
                                          float r, float g, float b, float a) {
        if (a <= 0.01F || segs < 4) return;
        float halfArc = arcSpanRad * 0.5F;
        for (int i = 0; i < segs; i++) {
            float f0 = i / (float) segs;
            float f1 = (i + 1) / (float) segs;
            float a0 = Mth.lerp(f0, -halfArc, halfArc);
            float a1 = Mth.lerp(f1, -halfArc, halfArc);
            float p0 = Mth.sin(f0 * Mth.PI);
            float p1 = Mth.sin(f1 * Mth.PI);
            float d0 = maxBladeDepth * p0;
            float d1 = maxBladeDepth * p1;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            float ir0 = Math.max(0.05F, outerR - d0);
            float ir1 = Math.max(0.05F, outerR - d1);
            float aa0 = a * (0.15F + 0.85F * p0);
            float aa1 = a * (0.15F + 0.85F * p1);

            vtx(vc, m, s0 * ir0, 0.0F, c0 * ir0, 0.0F, f0 * 3.0F, r * 0.6F, g * 0.7F, b, aa0 * 0.35F);
            vtx(vc, m, s0 * outerR, 0.0F, c0 * outerR, 0.55F, f0 * 3.0F, r, g, b, aa0);
            vtx(vc, m, s1 * outerR, 0.0F, c1 * outerR, 0.55F, f1 * 3.0F, r, g, b, aa1);
            vtx(vc, m, s1 * ir1, 0.0F, c1 * ir1, 0.0F, f1 * 3.0F, r * 0.6F, g * 0.7F, b, aa1 * 0.35F);

            if (maxHalfThick > 0.01F) {
                float h0 = maxHalfThick * (0.35F + 0.65F * p0);
                float h1 = maxHalfThick * (0.35F + 0.65F * p1);
                vtx(vc, m, s0 * outerR, -h0, c0 * outerR, 0.0F, f0 * 3.0F, r, g, b, aa0 * 0.75F);
                vtx(vc, m, s0 * outerR,  h0, c0 * outerR, 1.0F, f0 * 3.0F, r, g, b, aa0 * 0.75F);
                vtx(vc, m, s1 * outerR,  h1, c1 * outerR, 1.0F, f1 * 3.0F, r, g, b, aa1 * 0.75F);
                vtx(vc, m, s1 * outerR, -h1, c1 * outerR, 0.0F, f1 * 3.0F, r, g, b, aa1 * 0.75F);
            }
        }
    }

    public static void tidalWaveWall(VertexConsumer vc, Matrix4f m,
                                     double cx, double cy, double cz,
                                     float radius, float height, float thickness, int segs,
                                     float r, float g, float b, float a) {
        if (a <= 0.01F || radius <= 0.2F || height <= 0.05F) return;
        float x = (float) cx, y = (float) cy, z = (float) cz;
        float rOuter = radius + thickness * 0.35F;
        float rCrest = radius;
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float v0 = (i / (float) segs) * 8.0F;
            float v1 = ((i + 1) / (float) segs) * 8.0F;

            quad(vc, m,
                    x + c0 * rOuter, y,          z + s0 * rOuter, 0.08F, v0,
                    x + c1 * rOuter, y,          z + s1 * rOuter, 0.08F, v1,
                    x + c1 * rCrest, y + height, z + s1 * rCrest, 0.50F, v1,
                    x + c0 * rCrest, y + height, z + s0 * rCrest, 0.50F, v0,
                    r, g, b, a);
            quad(vc, m,
                    x + c0 * rCrest, y + height, z + s0 * rCrest, 0.50F, v0,
                    x + c1 * rCrest, y + height, z + s1 * rCrest, 0.50F, v1,
                    x + c1 * (rCrest - thickness * 0.35F), y + height * 0.25F, z + s1 * (rCrest - thickness * 0.35F), 0.92F, v1,
                    x + c0 * (rCrest - thickness * 0.35F), y + height * 0.25F, z + s0 * (rCrest - thickness * 0.35F), 0.92F, v0,
                    r * 0.72F, g * 0.85F, b, a * 0.65F);
        }
    }

    public static void zigzagLightningBolt(VertexConsumer vc, Matrix4f worldMat,
                                           Vec3 start, Vec3 end, float radius, int segments,
                                           float jitter, int seed, boolean withForks,
                                           float r, float g, float b, float a) {
        if (vc instanceof BufferBuilder bb) {
            plasmaLightningArc(bb, worldMat, start, end, radius, segments, jitter, seed, withForks,
                    r, g, b, r * 0.65F, g * 0.85F, b, a);
        }
    }

    private static float hash(int n) {
        int x = (n ^ 61) ^ (n >>> 16);
        x = x + (x << 3);
        x = x ^ (x >>> 4);
        x = x * 0x27d4eb2d;
        x = x ^ (x >>> 15);
        return (x & 0xFFFF) / 65535.0F;
    }
}

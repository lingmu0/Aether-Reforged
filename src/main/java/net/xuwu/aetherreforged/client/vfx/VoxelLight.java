package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;

/** Untextured, outward-wound cuboids for POSITION_COLOR effects. */
public final class VoxelLight {
    private VoxelLight() {}

    public static void drawBox(VertexConsumer vc, Matrix4f m,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                float r, float g, float b, float a) {
        drawSection(vc, m, x0, y0, z0, x1, y1, z1, r, g, b, a, true, true);
    }

    // Translucent stacks need a cap at each end only. Interior faces would add a bright stripe at every join.
    static void drawSection(VertexConsumer vc, Matrix4f m,
                            float x0, float y0, float z0, float x1, float y1, float z1,
                            float r, float g, float b, float a, boolean bottom, boolean top) {
        if (top) {
            vc.vertex(m, x0, y1, z0).color(r, g, b, a).endVertex();
            vc.vertex(m, x0, y1, z1).color(r, g, b, a).endVertex();
            vc.vertex(m, x1, y1, z1).color(r, g, b, a).endVertex();
            vc.vertex(m, x1, y1, z0).color(r, g, b, a).endVertex();
        }
        if (bottom) {
            vc.vertex(m, x0, y0, z1).color(r, g, b, a).endVertex();
            vc.vertex(m, x0, y0, z0).color(r, g, b, a).endVertex();
            vc.vertex(m, x1, y0, z0).color(r, g, b, a).endVertex();
            vc.vertex(m, x1, y0, z1).color(r, g, b, a).endVertex();
        }

        vc.vertex(m, x1, y0, z0).color(r, g, b, a).endVertex();
        vc.vertex(m, x1, y1, z0).color(r, g, b, a).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, a).endVertex();
        vc.vertex(m, x1, y0, z1).color(r, g, b, a).endVertex();

        vc.vertex(m, x0, y0, z1).color(r, g, b, a).endVertex();
        vc.vertex(m, x0, y1, z1).color(r, g, b, a).endVertex();
        vc.vertex(m, x0, y1, z0).color(r, g, b, a).endVertex();
        vc.vertex(m, x0, y0, z0).color(r, g, b, a).endVertex();

        vc.vertex(m, x0, y0, z1).color(r, g, b, a).endVertex();
        vc.vertex(m, x1, y0, z1).color(r, g, b, a).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, a).endVertex();
        vc.vertex(m, x0, y1, z1).color(r, g, b, a).endVertex();

        vc.vertex(m, x1, y0, z0).color(r, g, b, a).endVertex();
        vc.vertex(m, x0, y0, z0).color(r, g, b, a).endVertex();
        vc.vertex(m, x0, y1, z0).color(r, g, b, a).endVertex();
        vc.vertex(m, x1, y1, z0).color(r, g, b, a).endVertex();
    }
}

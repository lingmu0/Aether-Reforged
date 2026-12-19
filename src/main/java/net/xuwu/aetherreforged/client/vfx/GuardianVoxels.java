package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Faceted light in the lunar POSITION_TEX_COLOR batch. All sizes are half extents in blocks. */
public final class GuardianVoxels {
    public static final int GOLD = 0xFFBE48;
    public static final int CYAN = 0x40E8FF;
    public static final int VIOLET = 0xB087FF;
    public static final int MOON = 0xF4FAFF;

    private final VertexConsumer vertices;
    private final Matrix4f base;
    private final Matrix4f local = new Matrix4f();

    public GuardianVoxels(VertexConsumer vertices, Matrix4f base) {
        this.vertices = vertices;
        this.base = base;
    }

    public void cube(Vec3 center, double half, int rgb, float alpha) {
        box(center, half, half, half, rgb, alpha);
    }

    public void box(Vec3 center, double hx, double hy, double hz, int rgb, float alpha) {
        block(base, center.x, center.y, center.z, hx, hy, hz, rgb, alpha);
    }

    // Yaw about the centre so each panel can face out along the perimeter of a shield or slash.
    void panel(Vec3 center, double yaw, double hx, double hy, double hz, int rgb, float alpha) {
        local.set(base).translate((float) center.x, (float) center.y, (float) center.z).rotateY((float) yaw);
        block(local, 0, 0, 0, hx, hy, hz, rgb, alpha);
    }

    public void beam(Vec3 start, Vec3 end, double halfWidth, int rgb, float alpha) {
        Vec3 dir = end.subtract(start);
        double len = dir.length();
        if (len < .001) return;
        aim(start, dir, len);
        block(local, 0, 0, len * .5, halfWidth, halfWidth, len * .5, rgb, alpha);
    }

    private void aim(Vec3 start, Vec3 dir, double length) {
        local.set(base).translate((float) start.x, (float) start.y, (float) start.z)
                .rotateTowards((float) dir.x, (float) dir.y, (float) dir.z, 0, 1, Math.abs(dir.y) > .98 * length ? 1 : 0);
    }

    /** Stand the stepped ring perpendicular to the beam, including pitched and vertical shots. */
    void lens(Vec3 center, Vec3 unitDirection, double radius, double halfDepth, int rgb, float alpha) {
        aim(center, unitDirection, 1);
        local.rotateX(Mth.HALF_PI);
        halo(local, Vec3.ZERO, radius, halfDepth, rgb, alpha);
    }

    public void star(Vec3 center, double radius, int rgb, float alpha) {
        double h = radius * .17;
        box(center, radius, h, h, rgb, alpha);
        box(center, h, h, radius, rgb, alpha);
        box(center, h, radius * 1.32, h, MOON, alpha);
        cube(center, radius * .33, MOON, alpha);
    }

    /** Same 17-pixel stair step as a Valkyrie Guard rune, with runs merged along each octant. */
    public void halo(Vec3 center, double radius, double halfHeight, int rgb, float alpha) {
        halo(base, center, radius, halfHeight, rgb, alpha);
    }

    private void halo(Matrix4f transform, Vec3 center, double radius, double halfHeight, int rgb, float alpha) {
        if (radius < .025 || alpha <= .004F) return;
        double pixel = radius / 8.5;
        for (int sign = -1; sign <= 1; sign += 2) {
            for (int i = -2; i <= 2; i++) {
                double offset = (i == 0 ? 0 : Math.copySign(Math.abs(i) == 1 ? 3.5 : 5, i)) * pixel;
                double side = sign * (8 - Math.abs(i)) * pixel;
                double run = (i == 0 ? 2.5 : Math.abs(i) == 1 ? 1 : .5) * pixel;
                block(transform, center.x + offset, center.y, center.z + side, run, halfHeight, pixel * .5, rgb, alpha);
                block(transform, center.x + side, center.y, center.z + offset, pixel * .5, halfHeight, run, rgb, alpha);
            }
        }
    }

    /** Deterministic shard paths so the mirrored and direct views agree, even during pause. */
    public void sparks(Vec3 origin, float progress, double radius, int count, int rgb) {
        if (progress < 0 || progress >= 1) return;
        for (int i = 0; i < count; i++) {
            double angle = i * 2.39996;
            double radial = (.18 + .82 * progress) * (.74 + .26 * Math.cos(i * 6.91)) * radius;
            double height = progress * (1 - progress) * (3.5 + 2.4 * Math.sin(i * 4.71));
            Vec3 point = origin.add(Math.sin(angle) * radial, height, Math.cos(angle) * radial);
            cube(point, .088 - .054 * progress, (i & 1) == 0 ? rgb : MOON, 1 - progress * progress);
        }
    }

    // Corner bits select the high X/Y/Z coordinate. Face order is top, bottom, +/-X, +/-Z.
    // Draw each face with fixed Minecraft-style shading independent of the camera and shader pack.
    private static final int[] CORNERS = {2,6,7,3, 4,0,1,5, 1,3,7,5, 4,6,2,0, 4,5,7,6, 1,0,2,3};
    private static final float[] LIGHT = {1, .62F, .77F, .77F, .91F, .91F};

    private void block(Matrix4f mat, double x, double y, double z, double w, double h, double d, int rgb, float alpha) {
        if (alpha <= .004F || w <= 0 || h <= 0 || d <= 0) return;
        float x0 = (float) (x - w), x1 = (float) (x + w);
        float y0 = (float) (y - h), y1 = (float) (y + h);
        float z0 = (float) (z - d), z1 = (float) (z + d);
        float r = (rgb >> 16 & 255) / 255F, g = (rgb >> 8 & 255) / 255F, b = (rgb & 255) / 255F;
        float a = Mth.clamp(alpha, 0, 1);
        for (int i = 0; i < CORNERS.length; i++) {
            int corner = CORNERS[i];
            float light = LIGHT[i >> 2];
            vertices.vertex(mat, (corner & 1) == 0 ? x0 : x1, (corner & 2) == 0 ? y0 : y1, (corner & 4) == 0 ? z0 : z1)
                    .uv((i & 2) >> 1, ((i + 1) & 2) >> 1)
                    .color(r * light, g * light, b * light, a).endVertex();
        }
    }
}

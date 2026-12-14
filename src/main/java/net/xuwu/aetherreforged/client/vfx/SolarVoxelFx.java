package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class SolarVoxelFx {
    private SolarVoxelFx() {}

    public static void ray(VertexConsumer out, Matrix4f m, Vec3 start, Vec3 end, float radius,
                    float r, float g, float b, float alpha) {
        Vec3 d = end.subtract(start);
        float len = (float) d.length();
        if (len < .01F) return;
        Matrix4f axis = new Matrix4f(m).translate((float) start.x, (float) start.y, (float) start.z)
                .rotateTowards((float) d.x, (float) d.y, (float) d.z, 0, 1, Math.abs(d.y) > .98 * len ? 1 : 0);
        float h = radius * .45F;
        VoxelLight.drawBox(out, axis, -radius, -radius, 0, radius, radius, len, r, g, b, alpha * .54F);
        VoxelLight.drawBox(out, axis, -h, -h, 0, h, h, len, 1, .91F, .45F, alpha);
        for (float z = .35F; z < len; z += 1.45F) {
            float w = radius * 1.22F;
            VoxelLight.drawBox(out, axis, -w, -w, z, w, w, z + .17F, 1, .53F, .12F, alpha * .36F);
        }
    }

    static void burst(VertexConsumer out, Matrix4f m, Vec3 center, float size, float r, float g, float b, float p) {
        Matrix4f local = new Matrix4f(m).translate((float) center.x, (float) center.y, (float) center.z);
        int count = size > 1 ? 20 : 9;
        for (int i = 0; i < count; i++) {
            float a = 2.4F * i;
            float d = size * (.7F + .1F * (i % 4)) * (2 - p) * p;
            float y = size * p * (1 - p) * (1 + i % 5);
            float x = Mth.cos(a) * d, z = Mth.sin(a) * d;
            float w = (.06F + size * .046F) * (1 - .75F * p);
            VoxelLight.drawBox(out, local, x-w, y-w, z-w, x+w, y+w, z+w, r, g, b, 1-p*p);
        }
    }

    public static void trail(VertexConsumer out, Matrix4f m, Vec3 velocity, float width, boolean ice) {
        Vec3 dir = velocity.normalize().reverse();
        for (int i = 1; i <= 5; i++) {
            float d = width * (1.9F + 1.24F * i);
            float x = (float) dir.x * d, y = (float) dir.y * d, z = (float) dir.z * d;
            float w = width * (1.1F - i * .15F);
            VoxelLight.drawBox(out, m, x-w, y-w, z-w, x+w, y+w, z+w,
                    ice ? .35F : 1, ice ? .85F : .58F, ice ? 1 : .09F, .91F - i * .13F);
        }
    }
}

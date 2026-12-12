package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.entity.sunspirit.LegendarySunSpiritEntity;
import net.xuwu.aetherreforged.entity.sunspirit.SolarArmillary;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumArenaLoader;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/** All geometry is relative to the interpolated heart of one Legendary Sun Spirit. */
final class SolarArmillaryRenderer {
    private static final ResourceLocation ATLAS = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "textures/entity/sun_armillary.png");

    // Warm and frozen tiles occupy matching rows in the two halves of the atlas.
    private static final Tile BAND = new Tile(0, 0, 16, 6);
    private static final Tile INLAY = new Tile(16, 0, 16, 6);
    private static final Tile RIM = new Tile(0, 6, 16, 4);
    private static final Tile CHANNEL = new Tile(16, 6, 16, 4);
    private static final Tile SEAL = new Tile(0, 10, 8, 6);
    private static final Tile BEZEL = new Tile(8, 10, 8, 6);
    private static final Tile FLAME = new Tile(32, 0, 16, 16);
    private static final Tile SLEEVE = new Tile(48, 0, 16, 8);
    private static final Tile STREAM = new Tile(48, 8, 16, 4);
    private static final Tile SPARK = new Tile(48, 12, 4, 4);

    private static final List<Face> NODE = band(8, 0.62, 0.085, 0.09);
    private static final List<Face> EMBER = box(0.5, 0.5, 0.5, SPARK, SPARK);
    private static final Face PLUME = new Face(FLAME, new Vec3(-0.5, 1, 0), new Vec3(0.5, 1, 0),
            new Vec3(0.5, 0, 0), new Vec3(-0.5, 0, 0));
    private static final Ring[] RINGS = new Ring[SolarArmillary.RING_COUNT];

    static {
        int[] seals = {4, 6, 8, 12};
        for (int i = 0; i < RINGS.length; i++) {
            double radius = SolarArmillary.radius(i);
            int sectors = i == 0 ? 20 : i == 3 ? 36 : 4 * seals[i];
            RINGS[i] = new Ring(band(sectors, radius, 0.115 + 0.013 * i, 0.095 + 0.01 * i),
                    box(0.21 + 0.014 * i, 0.215, 0.16, SEAL, BEZEL), seals[i]);
        }
    }

    private SolarArmillaryRenderer() {}

    static void render(LegendarySunSpiritEntity boss, float partial, PoseStack poses, MultiBufferSource buffers) {
        SolarArmillary motion = boss.armillary();
        float charge = motion.charge(partial);
        float time = boss.tickCount + partial;
        boolean frozen = boss.isFrozenVulnerable();
        RenderType radiant = RenderType.entityTranslucentEmissive(ATLAS, false);
        if (charge > 0.25F) {
            float opacity = (charge - 0.25F) / 0.75F;
            VertexConsumer metal = buffers.getBuffer(opacity < 1 ? radiant : RenderType.entityCutoutNoCull(ATLAS));
            float focus = motion.laserAlignBlend(partial);
            float opening = SolarFracture.focus(3, boss.focusAge(partial));
            float yaw = boss.ringYaw(partial);
            float pitch = boss.ringPitch(partial);
            for (int i = 0; i < RINGS.length; i++) {
                poses.pushPose();
                poses.mulPose(SolarArmillary.orientation(i, motion.orbitTime(partial), motion.spinTime(partial),
                        focus, yaw, pitch));
                RINGS[i].draw(metal, poses, SolarArmillary.radius(i) * opening, frozen, opacity);
                poses.popPose();
            }
        }
        VertexConsumer light = buffers.getBuffer(radiant);
        drawCorona(light, poses, time, charge, frozen, boss.isBossFight());
        if (boss.isAwakened() && !frozen && charge > 0 && SolarSanctumManager.isInSolarSanctum(boss.level())) {
            BlockPos origin = boss.getVisualArenaOrigin().orElse(null);
            if (origin == null) return;
            Vec3 eye = SolarSanctumArenaLoader.eyeAnchor(origin.getX(), origin.getZ())
                    .subtract(boss.getPosition(partial)).add(0, -1.8, 0);
            drawConduit(light, poses, eye, time, charge, motion.laserAlignBlend(partial), 0);
        }
    }

    private static void drawCorona(VertexConsumer light, PoseStack poses, float time, float charge,
                                   boolean frozen, boolean fighting) {
        // Crossed pixel flames and ascending cinders reverse into falling shards on a shield break.
        int count = fighting ? 12 : 4;
        for (int i = 0; i < count; i++) {
            float intensity = (i & 1) == 0 ? 1 : charge;
            if (intensity <= 0) continue;
            float age = Mth.frac(time * (frozen ? 0.024F : 0.044F) + i * 0.618F);
            float angle = i * Mth.TWO_PI / count + time * (frozen ? -0.012F : 0.033F);
            float radius = 1.33F + 0.32F * charge + 0.4F * age;
            float size = (0.69F + charge * 0.36F) * (fighting ? 1 : 0.55F);
            float alpha = Mth.sin(age * Mth.PI) * intensity;
            poses.pushPose();
            poses.mulPose(Axis.YP.rotation(angle));
            poses.translate(0, (frozen ? 1.8F - age * 3.5F : 0.36F + age * 1.35F), radius);
            poses.scale(size, size * (0.77F + age * 0.82F), size);
            PLUME.draw(light, poses.last(), frozen, alpha);
            poses.mulPose(Axis.YP.rotationDegrees(90));
            PLUME.draw(light, poses.last(), frozen, alpha);
            poses.translate(0.16, frozen ? -0.45 : 1.16, 0.16);
            poses.mulPose(Axis.ZP.rotation(time * 0.08F + i));
            poses.scale(0.115F, 0.125F, 0.115F);
            drawFaces(EMBER, light, poses, frozen, alpha);
            poses.popPose();
        }
    }

    static void finale(LegendarySunSpiritEntity boss, float partial, PoseStack poses, MultiBufferSource buffers, float age) {
        BlockPos origin = boss.getVisualArenaOrigin().orElse(null);
        Vec3 eye = null;
        if (origin != null && SolarSanctumManager.isInSolarSanctum(boss.level())) {
            eye = SolarSanctumArenaLoader.eyeAnchor(origin.getX(), origin.getZ())
                    .subtract(boss.getPosition(partial)).add(0, -LegendarySunSpiritEntity.APERTURE_Y, 0);
        }
        if (age < 86) {
            VertexConsumer light = buffers.getBuffer(RenderType.entityTranslucentEmissive(ATLAS, false));
            float fade = Mth.clamp((86 - age) / 9, 0, 1);
            for (int i = 0; i < RINGS.length; i++) {
                poses.pushPose();
                SolarArmillary motion = boss.armillary();
                poses.mulPose(SolarArmillary.orientation(i, motion.orbitTime(partial), motion.spinTime(partial),
                        0, boss.ringYaw(partial), boss.ringPitch(partial)));
                RINGS[i].draw(light, poses, SolarArmillary.radius(i) * fade, age >= 3 * i, fade);
                poses.popPose();
            }
            if (eye != null) {
                float ice = Mth.clamp((age - LegendarySunSpiritEntity.FREEZE_TICK)
                        / (LegendarySunSpiritEntity.EYE_TICK - LegendarySunSpiritEntity.FREEZE_TICK), 0, 1);
                drawConduit(light, poses, eye, -age, fade, 1, ice);
            }
        }
        if (eye != null && age <= LegendarySunSpiritEntity.ICE_COVER_TICK + 1) {
            SolarFracture.front(poses, buffers, eye, boss.frostRadius());
        }
        SolarFracture.render(poses, buffers, eye, age);
    }

    private static void drawConduit(VertexConsumer light, PoseStack poses, Vec3 eye, float time, float charge,
                                    float focus, float ice) {
        if (eye.lengthSqr() < 1) return;
        Vec3 right = new Vec3(eye.z, 0, -eye.x).normalize();
        if (right.lengthSqr() < 0.01) right = new Vec3(1, 0, 0);
        double reach = ice > 0 ? 1 : Math.min(1, charge * 1.25);
        float surge = 1 + 0.42F * Mth.sin(charge * Mth.PI) + 0.19F * focus;
        Vec3[] outer = null;
        Vec3[] inner = null;
        final int steps = 40;
        for (int i = 0; i <= steps; i++) {
            double t = Math.min(i / (double) steps, reach);
            Vec3 center = SolarArmillary.conduitPoint(eye, Vec3.ZERO, t);
            Vec3 up = tangent(eye, t).cross(right).normalize();
            float wave = 0.5F + 0.5F * Mth.cos((float) (t * 7 - time * 0.095) * Mth.TWO_PI);
            Vec3[] shell = section(center, right, up, surge * (0.31 + 0.085 * wave));
            Vec3[] core = section(center, right, up, surge * (0.095 + 0.045 * wave));
            if (i > 0) {
                // Neighbouring segments share their end cross-section even at the bottom of the sag.
                boolean frozen = ice > 0 && t >= 1 - ice;
                connect(light, poses.last(), inner, core, STREAM, charge * (0.76F + 0.23F * wave), frozen);
                connect(light, poses.last(), outer, shell, SLEEVE, charge * (frozen ? 0.8F : 0.19F + 0.14F * wave), frozen);
            }
            inner = core;
            outer = shell;
            if (t >= reach) break;
        }
        for (int i = 0; i < 7; i++) {
            double t = (i + Mth.frac(time * 0.095F)) / 7.0;
            if (t > reach) continue;
            Vec3 center = SolarArmillary.conduitPoint(eye, Vec3.ZERO, t);
            Vec3 axis = tangent(eye, t);
            poses.pushPose();
            poses.translate(center.x, center.y, center.z);
            poses.mulPose(new Quaternionf().rotationTo(0, 0, 1, (float) axis.x, (float) axis.y, (float) axis.z));
            poses.mulPose(Axis.ZP.rotation(time * 0.055F));
            poses.scale(surge, surge, surge);
            float alpha = charge * Math.min(0.89F, (float) (Math.min(t, reach - t) * 25));
            drawFaces(NODE, light, poses, ice > 0 && t >= 1 - ice, alpha);
            poses.popPose();
        }
    }

    private static Vec3 tangent(Vec3 eye, double t) {
        return SolarArmillary.conduitPoint(eye, Vec3.ZERO, t + 0.01)
                .subtract(SolarArmillary.conduitPoint(eye, Vec3.ZERO, t - 0.01)).normalize();
    }

    private static Vec3[] section(Vec3 center, Vec3 right, Vec3 up, double size) {
        Vec3 a = right.add(up).scale(size);
        Vec3 b = up.subtract(right).scale(size);
        return new Vec3[]{center.add(a), center.add(b), center.subtract(a), center.subtract(b)};
    }

    private static void connect(VertexConsumer out, PoseStack.Pose pose, Vec3[] start, Vec3[] end, Tile tile, float alpha, boolean frozen) {
        for (int i = 0; i < 4; i++) {
            int next = (i + 1) % 4;
            new Face(tile, start[next], end[next], end[i], start[i]).draw(out, pose, frozen, alpha);
        }
    }

    private record Ring(List<Face> band, List<Face> seal, int count) {
        void draw(VertexConsumer out, PoseStack poses, float radius, boolean frozen, float opacity) {
            drawFaces(band, out, poses, frozen, opacity);
            for (int i = 0; i < count; i++) {
                poses.pushPose();
                poses.mulPose(Axis.ZP.rotation(i * Mth.TWO_PI / count));
                poses.translate(radius, 0, 0);
                drawFaces(seal, out, poses, frozen, opacity);
                poses.popPose();
            }
        }
    }

    /** A continuous solid polygonal hoop with carved faces, a dark spine and a luminous inner rim. */
    private static List<Face> band(int segments, double radius, double halfWidth, double halfDepth) {
        List<Face> faces = new ArrayList<>(segments * 4);
        Vec3[] previous = null;
        for (int i = 0; i <= segments; i++) {
            double angle = Math.PI * 2 * i / segments;
            Vec3 axis = new Vec3(Math.cos(angle), Math.sin(angle), 0);
            Vec3 in = axis.scale(radius - halfWidth);
            Vec3 out = axis.scale(radius + halfWidth);
            Vec3[] next = {out.add(0, 0, halfDepth), in.add(0, 0, halfDepth),
                    in.add(0, 0, -halfDepth), out.add(0, 0, -halfDepth)};
            if (previous != null) {
                Tile carving = (i & 1) == 0 ? INLAY : BAND;
                faces.add(new Face(carving, previous[0], next[0], next[1], previous[1]));
                faces.add(new Face(CHANNEL, previous[1], next[1], next[2], previous[2]));
                faces.add(new Face(carving, previous[2], next[2], next[3], previous[3]));
                faces.add(new Face(RIM, previous[3], next[3], next[0], previous[0]));
            }
            previous = next;
        }
        return List.copyOf(faces);
    }

    private static List<Face> box(double x, double y, double z, Tile top, Tile side) {
        Vec3 a = new Vec3(-x, -y, -z), b = new Vec3(x, -y, -z), c = new Vec3(x, y, -z), d = new Vec3(-x, y, -z);
        Vec3 e = new Vec3(-x, -y, z), f = new Vec3(x, -y, z), g = new Vec3(x, y, z), h = new Vec3(-x, y, z);
        return List.of(new Face(top, d, c, b, a), new Face(top, e, f, g, h),
                new Face(side, a, e, h, d), new Face(side, f, b, c, g),
                new Face(side, a, b, f, e), new Face(side, h, g, c, d));
    }

    private static void drawFaces(List<Face> faces, VertexConsumer out, PoseStack poses, boolean ice, float alpha) {
        for (Face face : faces) face.draw(out, poses.last(), ice, alpha);
    }

    private record Tile(int x, int y, int width, int height) {}

    private record Face(Tile tile, Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 normal) {
        Face(Tile tile, Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
            this(tile, a, b, c, d, b.subtract(a).cross(d.subtract(a)).normalize());
        }

        void draw(VertexConsumer out, PoseStack.Pose pose, boolean ice, float alpha) {
            float u0 = (tile.x + 0.01F) / 64, u1 = (tile.x + tile.width - 0.01F) / 64;
            int row = tile.y + (ice ? 16 : 0);
            float v0 = (row + 0.01F) / 32, v1 = (row + tile.height - 0.01F) / 32;
            int color = (int) (255 * alpha) << 24 | 0xFFFFFF;
            vertex(out, pose, a, u0, v0, color);
            vertex(out, pose, b, u1, v0, color);
            vertex(out, pose, c, u1, v1, color);
            vertex(out, pose, d, u0, v1, color);
        }

        private void vertex(VertexConsumer out, PoseStack.Pose pose, Vec3 point, float u, float v, int color) {
            out.addVertex(pose, (float) point.x, (float) point.y, (float) point.z).setColor(color).setUv(u, v)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                    .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
        }
    }
}

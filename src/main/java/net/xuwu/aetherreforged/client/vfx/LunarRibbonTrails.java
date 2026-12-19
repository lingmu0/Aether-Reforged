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

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Illusioner-style Live 3D Curved Color-Gradient Motion Ribbon Engine.
 * <p>
 * Tracks smooth world-space position histories for projectiles, sweeping blades, falling moons,
 * and astral vortices, rendering silky camera-facing tapered plasma ribbons that transition
 * seamlessly from white-hot neon magenta/violet heads through electric cyan to vanishing needle tails.
 */
public final class LunarRibbonTrails {
    private static final int MAX_TRACKS = 220;
    private static final int MAX_SAMPLES = 30;
    private static final Map<Long, RibbonTrack> TRACKS = new HashMap<>(128);
    private static double clockSec = 0.0;

    private LunarRibbonTrails() {}

    /**
     * Records or updates a live trailing ribbon anchored to a moving world position.
     * Supports arbitrary 3-stop head -> mid -> tail color transitions.
     */
    public static void updateTrack(long key, Vec3 worldPos, float headWidth, float maxAgeSec,
                                   float rHead, float gHead, float bHead,
                                   float rMid, float gMid, float bMid,
                                   float rTail, float gTail, float bTail,
                                   float alpha) {
        RibbonTrack track = TRACKS.get(key);
        if (track == null) {
            if (TRACKS.size() >= MAX_TRACKS) {
                evictOldest();
            }
            track = new RibbonTrack(headWidth, maxAgeSec,
                    rHead, gHead, bHead, rMid, gMid, bMid, rTail, gTail, bTail, alpha);
            TRACKS.put(key, track);
        } else {
            track.headWidth = headWidth;
            track.maxAgeSec = maxAgeSec;
            track.rHead = rHead; track.gHead = gHead; track.bHead = bHead;
            track.rMid = rMid;   track.gMid = gMid;   track.bMid = bMid;
            track.rTail = rTail; track.gTail = gTail; track.bTail = bTail;
            track.alpha = alpha;
        }
        track.liveHead = worldPos;
        track.lastTouchSec = clockSec;

        Sample latest = track.samples.peekFirst();
        if (latest == null) {
            track.samples.addFirst(new Sample(worldPos, clockSec));
        } else {
            double distSq = latest.pos.distanceToSqr(worldPos);
            if (distSq > 64.0) {
                // Teleport discontinuity -> restart cleanly without ugly arena-spanning streaks
                track.samples.clear();
                track.samples.addFirst(new Sample(worldPos, clockSec));
            } else if (distSq >= 0.035 || (clockSec - latest.timeSec) >= 0.035) {
                track.samples.addFirst(new Sample(worldPos, clockSec));
                while (track.samples.size() > MAX_SAMPLES) {
                    track.samples.removeLast();
                }
            }
        }
    }

    /** Convenience helper: Electric Cyan -> Royal Cobalt (Phase 1) or Neon Magenta -> Electric Cyan (Phase 2). */
    public static void updateAstralTrail(long key, Vec3 worldPos, float headWidth, float maxAgeSec,
                                         boolean phase2, float alpha) {
        if (phase2) {
            // Iconic Illusioner gradient: Hot Magenta-White -> Electric Violet -> Luminous Cyan tail!
            updateTrack(key, worldPos, headWidth, maxAgeSec,
                    1.00F, 0.50F, 1.00F,
                    0.74F, 0.24F, 1.00F,
                    0.18F, 0.80F, 1.00F,
                    alpha);
        } else {
            // Astral Ice-Cyan -> Electric Aqua -> Deep Royal Cobalt tail!
            updateTrack(key, worldPos, headWidth, maxAgeSec,
                    0.86F, 0.98F, 1.00F,
                    0.24F, 0.88F, 1.00F,
                    0.20F, 0.42F, 1.00F,
                    alpha);
        }
    }

    public static void clientTick() {
        if (Minecraft.getInstance().isPaused()) return;
        clockSec += 0.05;
        Iterator<Map.Entry<Long, RibbonTrack>> it = TRACKS.entrySet().iterator();
        while (it.hasNext()) {
            RibbonTrack track = it.next().getValue();
            while (!track.samples.isEmpty()) {
                Sample tail = track.samples.peekLast();
                if (clockSec - tail.timeSec > track.maxAgeSec + 0.08) {
                    track.samples.removeLast();
                } else {
                    break;
                }
            }
            if (track.samples.isEmpty() || (clockSec - track.lastTouchSec) > track.maxAgeSec + 0.12) {
                it.remove();
            }
        }
    }

    public static void clearAll() {
        TRACKS.clear();
        clockSec = 0.0;
    }

    public static void render(PoseStack ps, Camera camera, float partialTick, float timeSec) {
        if (TRACKS.isEmpty()) return;
        double nowSec = clockSec + partialTick * 0.05;
        Vec3 cam = camera.getPosition();
        Matrix4f base = ps.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);

        try {
            LunarSpellShaders.bind(LunarSpellShaders.MODE_SILK_RIBBON, timeSec, 0.86F);
            Tesselator tess = Tesselator.getInstance();
            BufferBuilder buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            boolean drewAny = false;

            for (RibbonTrack track : TRACKS.values()) {
                if (track.samples.size() < 2) continue;
                int count = track.samples.size();
                boolean attachLiveHead = (nowSec - track.lastTouchSec) < 0.12;
                Vec3[] pts = new Vec3[attachLiveHead ? count + 1 : count];
                float[] fracs = new float[pts.length];
                int idx = 0;
                if (attachLiveHead) {
                    pts[0] = track.liveHead;
                    fracs[0] = 0.0F;
                    idx = 1;
                }
                for (Sample s : track.samples) {
                    pts[idx] = s.pos;
                    fracs[idx] = Mth.clamp((float) ((nowSec - s.timeSec) / track.maxAgeSec), 0.0F, 1.0F);
                    idx++;
                }
                emitGradientRibbonWorld(buf, base, cam, pts, fracs, track.headWidth,
                        track.rHead, track.gHead, track.bHead,
                        track.rMid, track.gMid, track.bMid,
                        track.rTail, track.gTail, track.bTail,
                        track.alpha);
                drewAny = true;
            }

            if (drewAny) {
                MeshData mesh = buf.build();
                if (mesh != null) {
                    BufferUploader.drawWithShader(mesh);
                }
            }
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    /**
     * Emits a camera-facing silky 3-stop gradient ribbon along world-space points (rel-camera offset applied here).
     */
    public static void emitGradientRibbonWorld(BufferBuilder buf, Matrix4f worldMat, Vec3 cam,
                                               Vec3[] worldPts, float[] fracs, float headWidth,
                                               float r0, float g0, float b0,
                                               float r1, float g1, float b1,
                                               float r2, float g2, float b2,
                                               float alpha) {
        int n = worldPts.length;
        if (n < 2 || alpha <= 0.01F) return;

        Vec3[] side = new Vec3[n];
        for (int i = 0; i < n; i++) {
            Vec3 p = worldPts[i];
            Vec3 tan;
            if (i == 0) {
                tan = worldPts[1].subtract(p);
            } else if (i == n - 1) {
                tan = p.subtract(worldPts[n - 2]);
            } else {
                tan = worldPts[i + 1].subtract(worldPts[i - 1]);
            }
            if (tan.lengthSqr() < 1.0e-7) {
                tan = new Vec3(0, 1, 0);
            } else {
                tan = tan.normalize();
            }
            Vec3 toCam = cam.subtract(p);
            if (toCam.lengthSqr() < 1.0e-6) {
                toCam = new Vec3(0, 1, 0);
            } else {
                toCam = toCam.normalize();
            }
            Vec3 s = tan.cross(toCam);
            if (s.lengthSqr() < 1.0e-6) {
                s = tan.cross(Math.abs(tan.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0));
            }
            side[i] = s.normalize();
        }

        for (int i = 0; i < n - 1; i++) {
            float fa = fracs[i];
            float fb = fracs[i + 1];
            if (fa >= 0.995F && fb >= 0.995F) continue;

            float wa = headWidth * (float) Math.pow(Math.max(0.0F, 1.0F - fa), 0.78);
            float wb = headWidth * (float) Math.pow(Math.max(0.0F, 1.0F - fb), 0.78);
            float aa = alpha * (float) Math.pow(Math.max(0.0F, 1.0F - fa), 1.25);
            float ab = alpha * (float) Math.pow(Math.max(0.0F, 1.0F - fb), 1.25);
            if (aa <= 0.01F && ab <= 0.01F) continue;

            float ra = grad(fa, r0, r1, r2), ga = grad(fa, g0, g1, g2), ba = grad(fa, b0, b1, b2);
            float rb = grad(fb, r0, r1, r2), gb = grad(fb, g0, g1, g2), bb = grad(fb, b0, b1, b2);

            Vec3 pa = worldPts[i].subtract(cam);
            Vec3 pb = worldPts[i + 1].subtract(cam);
            Vec3 sa = side[i].scale(wa);
            Vec3 sb = side[i + 1].scale(wb);

            float va = fa * 3.0F;
            float vb = fb * 3.0F;

            buf.addVertex(worldMat, (float) (pa.x - sa.x), (float) (pa.y - sa.y), (float) (pa.z - sa.z))
                    .setUv(0.0F, va).setColor(ra, ga, ba, aa);
            buf.addVertex(worldMat, (float) (pa.x + sa.x), (float) (pa.y + sa.y), (float) (pa.z + sa.z))
                    .setUv(1.0F, va).setColor(ra, ga, ba, aa);
            buf.addVertex(worldMat, (float) (pb.x + sb.x), (float) (pb.y + sb.y), (float) (pb.z + sb.z))
                    .setUv(1.0F, vb).setColor(rb, gb, bb, ab);
            buf.addVertex(worldMat, (float) (pb.x - sb.x), (float) (pb.y - sb.y), (float) (pb.z - sb.z))
                    .setUv(0.0F, vb).setColor(rb, gb, bb, ab);
        }
    }

    /**
     * Emits a camera-facing silky 3-stop gradient ribbon in local/camera-relative coordinates
     * (used inside EntityRenderers for boss energy tendrils and inside CataclysmLunarVfx for arcs &amp; swirls!).
     */
    public static void emitGradientRibbonRel(BufferBuilder buf, Matrix4f mat, Vec3[] relPts,
                                             float headWidth, float tailWidth,
                                             float r0, float g0, float b0,
                                             float r1, float g1, float b1,
                                             float r2, float g2, float b2,
                                             float alphaHead, float alphaTail) {
        emitGradientRibbonWithCam(buf, mat, Vec3.ZERO, relPts, headWidth, tailWidth,
                r0, g0, b0, r1, g1, b1, r2, g2, b2, alphaHead, alphaTail);
    }

    /**
     * Emits a camera-facing silky 3-stop gradient ribbon in any coordinate space given {@code camInSpace}
     * (pass {@link Vec3#ZERO} for camera-relative space, or {@code cameraPos - entityPos} inside EntityRenderers!).
     */
    public static void emitGradientRibbonWithCam(BufferBuilder buf, Matrix4f mat, Vec3 camInSpace, Vec3[] pts,
                                                 float headWidth, float tailWidth,
                                                 float r0, float g0, float b0,
                                                 float r1, float g1, float b1,
                                                 float r2, float g2, float b2,
                                                 float alphaHead, float alphaTail) {
        int n = pts.length;
        if (n < 2) return;
        Vec3[] side = new Vec3[n];
        for (int i = 0; i < n; i++) {
            Vec3 p = pts[i];
            Vec3 tan = (i == 0) ? pts[1].subtract(p)
                    : (i == n - 1 ? p.subtract(pts[n - 2]) : pts[i + 1].subtract(pts[i - 1]));
            if (tan.lengthSqr() < 1.0e-7) tan = new Vec3(0, 1, 0);
            else tan = tan.normalize();

            Vec3 toCam = camInSpace.subtract(p);
            if (toCam.lengthSqr() < 1.0e-6) toCam = new Vec3(0, 0, 1);
            else toCam = toCam.normalize();

            Vec3 s = tan.cross(toCam);
            if (s.lengthSqr() < 1.0e-6) {
                s = tan.cross(Math.abs(tan.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0));
            }
            side[i] = s.normalize();
        }

        for (int i = 0; i < n - 1; i++) {
            float fa = i / (float) (n - 1);
            float fb = (i + 1) / (float) (n - 1);
            float wa = Mth.lerp(fa, headWidth, tailWidth);
            float wb = Mth.lerp(fb, headWidth, tailWidth);
            float aa = Mth.lerp(fa, alphaHead, alphaTail);
            float ab = Mth.lerp(fb, alphaHead, alphaTail);
            if (aa <= 0.01F && ab <= 0.01F) continue;

            float ra = grad(fa, r0, r1, r2), ga = grad(fa, g0, g1, g2), ba = grad(fa, b0, b1, b2);
            float rb = grad(fb, r0, r1, r2), gb = grad(fb, g0, g1, g2), bb = grad(fb, b0, b1, b2);

            Vec3 pa = pts[i];
            Vec3 pb = pts[i + 1];
            Vec3 sa = side[i].scale(wa);
            Vec3 sb = side[i + 1].scale(wb);

            buf.addVertex(mat, (float) (pa.x - sa.x), (float) (pa.y - sa.y), (float) (pa.z - sa.z))
                    .setUv(0.0F, fa * 3.0F).setColor(ra, ga, ba, aa);
            buf.addVertex(mat, (float) (pa.x + sa.x), (float) (pa.y + sa.y), (float) (pa.z + sa.z))
                    .setUv(1.0F, fa * 3.0F).setColor(ra, ga, ba, aa);
            buf.addVertex(mat, (float) (pb.x + sb.x), (float) (pb.y + sb.y), (float) (pb.z + sb.z))
                    .setUv(1.0F, fb * 3.0F).setColor(rb, gb, bb, ab);
            buf.addVertex(mat, (float) (pb.x - sb.x), (float) (pb.y - sb.y), (float) (pb.z - sb.z))
                    .setUv(0.0F, fb * 3.0F).setColor(rb, gb, bb, ab);
        }
    }

    private static float grad(float f, float c0, float c1, float c2) {
        if (f < 0.38F) {
            return Mth.lerp(f / 0.38F, c0, c1);
        }
        return Mth.lerp((f - 0.38F) / 0.62F, c1, c2);
    }

    private static void evictOldest() {
        Long oldestKey = null;
        double oldestTime = Double.MAX_VALUE;
        for (Map.Entry<Long, RibbonTrack> e : TRACKS.entrySet()) {
            if (e.getValue().lastTouchSec < oldestTime) {
                oldestTime = e.getValue().lastTouchSec;
                oldestKey = e.getKey();
            }
        }
        if (oldestKey != null) {
            TRACKS.remove(oldestKey);
        }
    }

    private record Sample(Vec3 pos, double timeSec) {}

    private static final class RibbonTrack {
        final Deque<Sample> samples = new ArrayDeque<>(MAX_SAMPLES);
        Vec3 liveHead = Vec3.ZERO;
        double lastTouchSec = 0.0;
        float headWidth;
        float maxAgeSec;
        float rHead, gHead, bHead;
        float rMid, gMid, bMid;
        float rTail, gTail, bTail;
        float alpha;

        RibbonTrack(float headWidth, float maxAgeSec,
                    float rHead, float gHead, float bHead,
                    float rMid, float gMid, float bMid,
                    float rTail, float gTail, float bTail,
                    float alpha) {
            this.headWidth = headWidth;
            this.maxAgeSec = maxAgeSec;
            this.rHead = rHead; this.gHead = gHead; this.bHead = bHead;
            this.rMid = rMid;   this.gMid = gMid;   this.bMid = bMid;
            this.rTail = rTail; this.gTail = gTail; this.bTail = bTail;
            this.alpha = alpha;
        }
    }
}

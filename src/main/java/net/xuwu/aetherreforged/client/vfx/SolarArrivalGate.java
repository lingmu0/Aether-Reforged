package net.xuwu.aetherreforged.client.vfx;

/** A camera-only ready signal can precede the landing mesh by many frames. */
final class SolarArrivalGate {
    private int lastDrawn;
    private long stableSince;
    private int frames;

    // Reject clear-only frames and stray fragments. This counts depth-passing
    // terrain samples, excluding the sky, hand, HUD and display entities.
    static boolean hasTerrain(int samples, int width, int height) {
        return width > 0 && height > 0 && samples > 0 && (long) samples * 4 >= (long) width * height;
    }

    void reset() {
        frames = 0;
        lastDrawn = 0;
    }

    enum Coverage { MISSING, OCCLUDED, COMPLETE }

    // No deadline may release a missing landing or a pending chunk. Embeddium
    // can omit occluded sections permanently. Only accept those omissions after
    // a stable draw count and an idle builder, with the actual data already lit.
    boolean advance(long now, boolean landing, Coverage coverage, boolean idle, int drawn) {
        if (!landing || coverage == Coverage.MISSING || !idle || drawn <= 0) {
            reset();
            return false;
        }
        if (coverage == Coverage.OCCLUDED && drawn != lastDrawn) frames = 0;
        lastDrawn = drawn;
        if (frames++ == 0) stableSince = now;
        long stableFor = coverage == Coverage.COMPLETE ? 100_000_000L : 400_000_000L;
        return frames >= 3 && now - stableSince >= stableFor;
    }
}

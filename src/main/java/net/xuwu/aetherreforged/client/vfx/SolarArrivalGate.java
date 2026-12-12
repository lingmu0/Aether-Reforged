package net.xuwu.aetherreforged.client.vfx;

/** A camera-only ready signal can precede the landing mesh by many frames. */
final class SolarArrivalGate {
    private long started;
    private long stableSince;
    private int frames;
    private boolean active;

    void reset() {
        active = false;
        frames = 0;
    }

    boolean advance(long now, boolean visibleReady, boolean landingReady, boolean cameraReady) {
        if (!active) {
            active = true;
            started = now;
        }
        // Culled outer walls may never be built. Give the shaft and floor a
        // separate, longer deadline. Never expose an uncompiled camera section.
        long age = now - started;
        if (!cameraReady || (!landingReady && age < 6_000_000_000L)
                || (!visibleReady && age < 3_000_000_000L)) {
            frames = 0;
            return false;
        }
        if (frames++ == 0) stableSince = now;
        return frames >= 3 && now - stableSince >= 100_000_000L;
    }
}

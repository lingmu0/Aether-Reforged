package net.xuwu.aetherreforged.client.vfx;

public final class SolarArrivalGateTest {
    private SolarArrivalGateTest() {}

    public static void verify() {
        check(!SolarArrivalGate.hasTerrain(0, 2560, 1344), "clear color only");
        check(!SolarArrivalGate.hasTerrain(2000, 2560, 1344), "stray fragments");
        check(!SolarArrivalGate.hasTerrain(1000, 0, 0), "minimized");
        check(SolarArrivalGate.hasTerrain(2_000_000, 2560, 1344), "visible shaft");
        var gate = new SolarArrivalGate();
        var complete = SolarArrivalGate.Coverage.COMPLETE;
        var missing = SolarArrivalGate.Coverage.MISSING;
        var occluded = SolarArrivalGate.Coverage.OCCLUDED;
        for (int fps : new int[]{20, 60, 240}) {
            gate.reset();
            for (int frame = 0; frame < fps * 12; frame++) {
                long now = frame * 1_000_000_000L / fps;
                check(!gate.advance(now, frame >= 7 * fps, missing, true, 20), "slow transport");
            }
            long start = 12_000_000_000L;
            check(!gate.advance(start, false, complete, true, 100), "no landing");
            check(!gate.advance(start, true, complete, false, 100), "compiling");
            check(!gate.advance(start, true, complete, true, 0), "empty draw list");
            check(!gate.advance(start, true, complete, true, 100), "first frame");
            check(!gate.advance(start + 50_000_000L, true, missing, true, 100), "lost coverage");
            for (int frame = 0; frame <= fps / 10; frame++) {
                boolean released = gate.advance(start + 100_000_000L + frame * 1_000_000_000L / fps,
                        true, complete, true, 100 + frame);
                check(released == (frame == fps / 10), "stable terrain at " + fps);
            }
        }
        gate.reset();
        for (int i = 0; i < 50; i++) {
            check(!gate.advance(i * 100_000_000L, true, occluded, true, i + 1), "changing draw list");
        }
        check(!gate.advance(5_000_000_000L, true, occluded, true, 50), "occluded frame two");
        check(gate.advance(5_300_000_000L, true, occluded, true, 50), "stable occlusion");
    }

    private static void check(boolean valid, String phase) {
        if (!valid) throw new AssertionError("Solar transfer: " + phase);
    }
}

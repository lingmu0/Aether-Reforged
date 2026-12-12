package net.xuwu.aetherreforged.client.vfx;

public final class SolarArrivalGateTest {
    private SolarArrivalGateTest() {}

    public static void verify() {
        var gate = new SolarArrivalGate();
        for (int fps : new int[]{20, 60, 240}) {
            gate.reset();
            for (int frame = 0; frame < fps; frame++) {
                check(!gate.advance(frame * 1_000_000_000L / fps, false, false, true), "camera only");
            }
            check(!gate.advance(1_000_000_000L, true, true, true), "first landing frame");
            check(!gate.advance(1_050_000_000L, false, false, true), "mesh invalidation");
            int released = -1;
            for (int frame = 0; frame < fps; frame++) {
                if (gate.advance(1_100_000_000L + frame * 1_000_000_000L / fps, true, true, true)) {
                    released = frame;
                    break;
                }
            }
            check(released == fps / 10, "release time at " + fps + " fps");
        }
        gate.reset();
        check(!gate.advance(0, false, false, false), "cold entry");
        check(!gate.advance(4_000_000_000L, false, false, false), "uncompiled camera");
        check(!gate.advance(4_010_000_000L, false, false, true), "missing shaft");
        check(!gate.advance(4_050_000_000L, false, true, true), "low render distance");
        check(!gate.advance(4_100_000_000L, false, true, true), "second frame");
        check(gate.advance(4_150_000_000L, false, true, true), "culled landing recovery");
        gate.reset();
        check(!gate.advance(5_000_000_000L, true, true, true), "consecutive transfers");
        check(!gate.advance(10_990_000_000L, false, false, true), "slow core");
        check(!gate.advance(11_000_000_000L, false, false, true), "recovery start");
        check(!gate.advance(11_050_000_000L, false, false, true), "recovery second frame");
        check(gate.advance(11_100_000_000L, false, false, true), "recovery after timeout");
    }

    private static void check(boolean valid, String phase) {
        if (!valid) throw new AssertionError("Solar transfer: " + phase);
    }
}

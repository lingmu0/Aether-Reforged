package net.xuwu.aetherreforged.combat;

/** Per encounter, shared by non-player damage sources. Lazy decay uses game ticks. */
public final class BossDamageBudget {
    private double spent;
    private long lastTick;

    public void reset() { spent = 0; }

    public static float distanceFactor(double distance, double radius) {
        return (float) Math.max(0, Math.min(1, 3 - 2 * distance / radius));
    }

    public float limit(long tick, float amount, double capacity, double perSecond) {
        spent = Math.max(0, spent - Math.max(0L, tick - lastTick) * perSecond / 20);
        lastTick = tick;
        double available = Math.max(0, capacity - spent);
        if (available == 0) return Math.min(amount, 0.1F);
        double accepted = Math.min(amount, available);
        spent += accepted;
        return (float) accepted;
    }
}

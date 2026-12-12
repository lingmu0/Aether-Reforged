package net.xuwu.aetherreforged.entity.sunspirit;

/** Per encounter, shared across all constructs. Telegraphs and hit logic run independently. */
final class SolarParticleBudget {
    private long lastTick = Long.MIN_VALUE;
    private int remaining;
    private int batches;

    int claim(long tick, int requested) {
        if (tick != lastTick) {
            lastTick = tick;
            remaining = 72;
            batches = 16;
        }
        if (batches == 0 || remaining == 0 || requested <= 0) return 0;
        int count = Math.min(remaining, requested <= 3 ? requested : Math.min(16, (requested + 1) / 2));
        remaining -= count;
        batches--;
        return count;
    }
}

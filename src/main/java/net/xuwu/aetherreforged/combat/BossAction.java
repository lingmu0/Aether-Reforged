package net.xuwu.aetherreforged.combat;

/**
 * Immutable definition of a single phased boss skill/action.
 */
public record BossAction(
        String id,
        String animationName,
        int windupTicks,
        int activeTicks,
        int recoveryTicks,
        int cooldownTicks,
        double minRange,
        double maxRange,
        int minPhase,
        boolean interruptible,
        int weight
) {
    public int totalTicks() {
        return windupTicks + activeTicks + recoveryTicks;
    }

    public ActionStage stageAt(int tick) {
        if (tick < 0 || tick >= totalTicks()) {
            return ActionStage.IDLE;
        }
        if (tick < windupTicks) {
            return ActionStage.WINDUP;
        }
        if (tick < windupTicks + activeTicks) {
            return ActionStage.ACTIVE;
        }
        return ActionStage.RECOVERY;
    }

    public int localStageTick(int tick) {
        if (tick < windupTicks) {
            return tick;
        }
        if (tick < windupTicks + activeTicks) {
            return tick - windupTicks;
        }
        return tick - windupTicks - activeTicks;
    }

    public enum ActionStage {
        IDLE(0),
        WINDUP(1),
        ACTIVE(2),
        RECOVERY(3),
        STAGGERED(4),
        TRANSITION(5);

        private final int wireId;

        ActionStage(int wireId) {
            this.wireId = wireId;
        }

        public int wireId() {
            return wireId;
        }

        public static ActionStage fromWireId(int id) {
            for (ActionStage stage : values()) {
                if (stage.wireId == id) {
                    return stage;
                }
            }
            return IDLE;
        }
    }
}

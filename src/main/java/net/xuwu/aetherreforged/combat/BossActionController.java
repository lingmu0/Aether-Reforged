package net.xuwu.aetherreforged.combat;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Tick-driven phased boss combat state machine.
 * Pure Java so it can be thoroughly unit tested outside Minecraft.
 */
public final class BossActionController {
    private final List<BossAction> actions = new ArrayList<>();
    private final Map<String, Integer> cooldowns = new HashMap<>();

    @Nullable
    private BossAction currentAction;
    private int actionTick;
    private int globalCooldown;
    private int staggerTicks;
    private int transitionTicks;
    @Nullable
    private String lastCompletedActionId;

    public void register(BossAction action) {
        actions.add(action);
    }

    public void reset() {
        currentAction = null;
        actionTick = 0;
        globalCooldown = 15;
        staggerTicks = 0;
        transitionTicks = 0;
        lastCompletedActionId = null;
        cooldowns.clear();
    }

    public boolean isBusy() {
        return currentAction != null || staggerTicks > 0 || transitionTicks > 0;
    }

    public boolean isStaggered() {
        return staggerTicks > 0;
    }

    public boolean isInTransition() {
        return transitionTicks > 0;
    }

    public int getStaggerTicks() {
        return staggerTicks;
    }

    public int getTransitionTicks() {
        return transitionTicks;
    }

    @Nullable
    public BossAction getCurrentAction() {
        return currentAction;
    }

    public int getActionTick() {
        return actionTick;
    }

    public BossAction.ActionStage getCurrentStage() {
        if (transitionTicks > 0) {
            return BossAction.ActionStage.TRANSITION;
        }
        if (staggerTicks > 0) {
            return BossAction.ActionStage.STAGGERED;
        }
        if (currentAction == null) {
            return BossAction.ActionStage.IDLE;
        }
        return currentAction.stageAt(actionTick);
    }

    public void startTransition(int durationTicks) {
        currentAction = null;
        actionTick = 0;
        staggerTicks = 0;
        transitionTicks = Math.max(1, durationTicks);
        globalCooldown = 12;
    }

    public boolean triggerStagger(int durationTicks, boolean forceInterrupt) {
        if (transitionTicks > 0) {
            return false;
        }
        if (currentAction != null && !currentAction.interruptible() && !forceInterrupt) {
            return false;
        }
        currentAction = null;
        actionTick = 0;
        staggerTicks = Math.max(staggerTicks, durationTicks);
        globalCooldown = 16;
        return true;
    }

    public void startAction(BossAction action) {
        this.currentAction = action;
        this.actionTick = 0;
    }

    public void cancelCurrentAction(int extraCooldown) {
        if (this.currentAction != null) {
            cooldowns.put(this.currentAction.id(), Math.max(extraCooldown, this.currentAction.cooldownTicks()));
            this.lastCompletedActionId = this.currentAction.id();
        }
        this.currentAction = null;
        this.actionTick = 0;
        this.globalCooldown = Math.max(this.globalCooldown, 12);
    }

    public void putCooldown(String actionId, int ticks) {
        cooldowns.put(actionId, Math.max(0, ticks));
    }

    public int getCooldown(String actionId) {
        return cooldowns.getOrDefault(actionId, 0);
    }

    public void setGlobalCooldown(int ticks) {
        this.globalCooldown = Math.max(0, ticks);
    }

    @Nullable
    public BossAction selectNextAction(int phase, double distanceToTarget, Random random) {
        if (isBusy() || globalCooldown > 0) {
            return null;
        }
        List<BossAction> candidates = new ArrayList<>();
        int totalWeight = 0;
        for (BossAction action : actions) {
            if (phase < action.minPhase()) {
                continue;
            }
            if (distanceToTarget < action.minRange() || distanceToTarget > action.maxRange()) {
                continue;
            }
            if (getCooldown(action.id()) > 0) {
                continue;
            }
            int weight = action.weight();
            if (action.id().equals(lastCompletedActionId) && actions.size() > 1) {
                weight = Math.max(1, weight / 3);
            }
            candidates.add(action);
            totalWeight += weight;
        }
        if (candidates.isEmpty() || totalWeight <= 0) {
            return null;
        }
        int roll = random.nextInt(totalWeight);
        int cursor = 0;
        for (BossAction action : candidates) {
            int weight = action.weight();
            if (action.id().equals(lastCompletedActionId) && actions.size() > 1) {
                weight = Math.max(1, weight / 3);
            }
            cursor += weight;
            if (roll < cursor) {
                return action;
            }
        }
        return candidates.get(candidates.size() - 1);
    }

    public interface ActionCallbacks {
        default void onTransitionTick(int remainingTicks) {}
        default void onTransitionComplete() {}
        default void onStaggerTick(int remainingTicks) {}
        default void onStaggerComplete() {}
        default void onActionWindup(BossAction action, int stageTick) {}
        default void onActionActive(BossAction action, int stageTick) {}
        default void onActionRecovery(BossAction action, int stageTick) {}
        default void onActionComplete(BossAction action) {}
    }

    public void tick(ActionCallbacks callbacks) {
        if (globalCooldown > 0) {
            globalCooldown--;
        }
        if (!cooldowns.isEmpty()) {
            cooldowns.replaceAll((k, v) -> Math.max(0, v - 1));
        }

        if (transitionTicks > 0) {
            transitionTicks--;
            callbacks.onTransitionTick(transitionTicks);
            if (transitionTicks == 0) {
                callbacks.onTransitionComplete();
            }
            return;
        }

        if (staggerTicks > 0) {
            staggerTicks--;
            callbacks.onStaggerTick(staggerTicks);
            if (staggerTicks == 0) {
                callbacks.onStaggerComplete();
            }
            return;
        }

        if (currentAction == null) {
            return;
        }

        BossAction action = currentAction;
        BossAction.ActionStage stage = action.stageAt(actionTick);
        int localTick = action.localStageTick(actionTick);

        switch (stage) {
            case WINDUP -> callbacks.onActionWindup(action, localTick);
            case ACTIVE -> callbacks.onActionActive(action, localTick);
            case RECOVERY -> callbacks.onActionRecovery(action, localTick);
            default -> {}
        }

        actionTick++;
        if (actionTick >= action.totalTicks()) {
            currentAction = null;
            actionTick = 0;
            lastCompletedActionId = action.id();
            cooldowns.put(action.id(), action.cooldownTicks());
            globalCooldown = 10;
            callbacks.onActionComplete(action);
        }
    }
}

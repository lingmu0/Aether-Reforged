package net.xuwu.aetherreforged.worldgen.sanctum;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;
import net.xuwu.aetherreforged.AetherReforged;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

/** Chunk Sending 2.8 stores a player's unsent packets by X/Z only, across level changes. */
public final class SolarChunkSending {
    private SolarChunkSending() {}

    private static final class Hooks {
        private static final Field PENDING = findQueue();
    }

    private static Field findQueue() {
        if (!ModList.get().isLoaded("chunksending")) return null;
        try {
            Field field = ServerPlayer.class.getDeclaredField("chunksToSend");
            if (field.getType() == Map.class && field.trySetAccessible()) return field;
        } catch (ReflectiveOperationException | SecurityException ignored) {
            // A newer version may use a different data structure. Do not touch it.
        }
        AetherReforged.LOGGER.warn("Dimension transfer: unrecognized Chunk Sending queue");
        return null;
    }

    public static void changeLevel(ServerPlayer player, Runnable teleport) {
        if (Hooks.PENDING != null) {
            try {
                if (Hooks.PENDING.get(player) instanceof Map<?, ?> queue && !queue.isEmpty()) {
                    ServerLevel source = player.serverLevel();
                    int count = separate(queue, teleport, () -> player.serverLevel() == source);
                    if (count > 0) AetherReforged.LOGGER.info("Dimension transfer: discarded {} old-dimension chunk batches", count);
                    return;
                }
            } catch (IllegalAccessException ex) {
                AetherReforged.LOGGER.warn("Dimension transfer: unable to separate queued chunks", ex);
            }
        }
        teleport.run();
    }

    static <K, V> int separate(Map<K, V> queue, Runnable teleport, java.util.function.BooleanSupplier cancelled) {
        var previous = new HashMap<>(queue);
        queue.clear();
        try {
            teleport.run();
        } finally {
            if (cancelled.getAsBoolean()) previous.forEach(queue::putIfAbsent);
        }
        return cancelled.getAsBoolean() ? 0 : previous.size();
    }
}

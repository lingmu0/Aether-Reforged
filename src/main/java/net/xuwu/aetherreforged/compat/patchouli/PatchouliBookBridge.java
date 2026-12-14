package net.xuwu.aetherreforged.compat.patchouli;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import vazkii.patchouli.api.PatchouliAPI;

/**
 * Isolated optional bridge to PatchouliAPI. Must only be classloaded when Patchouli is loaded.
 */
final class PatchouliBookBridge {
    private PatchouliBookBridge() {}

    static boolean open(ServerPlayer player, ResourceLocation bookId) {
        if (PatchouliAPI.get().isStub()) {
            return false;
        }
        PatchouliAPI.get().openBookGUI(player, bookId);
        return true;
    }
}

package net.xuwu.aetherreforged.compat.patchouli;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.xuwu.aetherreforged.AetherReforged;

/**
 * Optional Patchouli integration for The Aether's Book of Lore ({@code aether:book_of_lore}).
 * When Patchouli is installed, right-clicking the Book of Lore opens {@code aether_reforged:book_of_lore};
 * otherwise Aether's vanilla Book of Lore UI opens normally with zero hard dependency on Patchouli.
 */
public final class AetherGuideBook {
    public static final ResourceLocation BOOK_ID =
            ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "book_of_lore");

    private AetherGuideBook() {}

    public static boolean isPatchouliLoaded() {
        return ModList.get().isLoaded("patchouli");
    }

    public static boolean tryOpen(ServerPlayer player) {
        if (!isPatchouliLoaded()) {
            return false;
        }
        return PatchouliBookBridge.open(player, BOOK_ID);
    }
}

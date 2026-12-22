package net.xuwu.aetherreforged.compat;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.xuwu.aetherreforged.AetherReforged;

/** Resolve once before registering equipment hooks, renderers and slot definitions. */
public enum AccessoryMode {
    ACCESSORIES, CURIOS, MISSING_CURIOS;

    private static volatile AccessoryMode active = ACCESSORIES;

    public static AccessoryMode resolve(boolean requested, boolean installed) {
        if (!requested) return ACCESSORIES;
        return installed ? CURIOS : MISSING_CURIOS;
    }

    public static void init(ModContainer container, IEventBus bus) {
        var builder = new ModConfigSpec.Builder();
        var useCurios = builder.comment(
                "Use Curios for Aether accessories when installed. Disable to keep Accessories.",
                "Match client and server settings. Unequip accessories before switching and restart.",
                "启用后优先使用 Curios。关闭或未安装 Curios 时使用天境自带的 Accessories。",
                "请保持客户端与服务端设置一致，切换前先取下饰品，修改后重启。")
                .gameRestart().define("useCurios", true);
        container.registerConfig(ModConfig.Type.STARTUP, builder.build(), "aether_reforged-startup.toml");
        active = resolve(useCurios.get(), ModList.get().isLoaded("curios"));
        if (missingCurios()) {
            AetherReforged.LOGGER.warn("useCurios is enabled but Curios is missing. Using Aether's Accessories slots.");
        }
        if (enabled()) bus.addListener(AccessoryMode::addPack);
    }

    public static boolean enabled() {
        return active == CURIOS;
    }

    public static boolean missingCurios() {
        return active == MISSING_CURIOS;
    }

    private static void addPack(AddPackFindersEvent event) {
        event.addPackFinders(ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "curios_bridge"),
                PackType.SERVER_DATA, Component.literal("Aether Reforged Curios"),
                PackSource.BUILT_IN, true, Pack.Position.BOTTOM);
    }
}

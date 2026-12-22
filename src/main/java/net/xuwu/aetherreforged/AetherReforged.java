package net.xuwu.aetherreforged;

import com.mojang.logging.LogUtils;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.xuwu.aetherreforged.compat.AccessoryMode;
import net.xuwu.aetherreforged.client.ClientEvents;
import net.xuwu.aetherreforged.core.AetherReforgedConfig;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.network.ModNetworking;
import net.xuwu.aetherreforged.worldgen.arena.ArenaProtectionEvents;
import net.xuwu.aetherreforged.worldgen.lunar.DaylightDomeManager;
import net.xuwu.aetherreforged.worldgen.lunar.LunarExpanseManager;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager;
import org.slf4j.Logger;

@Mod(AetherReforged.MOD_ID)
public final class AetherReforged {
    public static final String MOD_ID = "aether_reforged";
    public static final Logger LOGGER = LogUtils.getLogger();

    public AetherReforged(IEventBus modEventBus, ModContainer modContainer) {
        LOGGER.info("Initializing Aether: Reforged ({})", MOD_ID);

        modContainer.registerConfig(ModConfig.Type.COMMON, AetherReforgedConfig.COMMON_SPEC);
        net.xuwu.aetherreforged.core.DungeonOptions.init(modEventBus);
        ModRegistries.registerAll(modEventBus);
        modEventBus.addListener(ModRegistries::registerAttributes);
        modEventBus.addListener(ModNetworking::registerPayloads);
        AccessoryMode.init(modContainer, modEventBus);
        if (AccessoryMode.enabled()) {
            modEventBus.addListener(net.xuwu.aetherreforged.compat.curios.AetherCuriosBridge::onCommonSetup);
        }

        NeoForge.EVENT_BUS.addListener(net.xuwu.aetherreforged.item.RematchTokenItem::addChestLoot);
        NeoForge.EVENT_BUS.register(net.xuwu.aetherreforged.combat.BossCombatEvents.class);
        NeoForge.EVENT_BUS.register(net.xuwu.aetherreforged.combat.AetherGearEvents.class);
        NeoForge.EVENT_BUS.register(ArenaProtectionEvents.class);
        NeoForge.EVENT_BUS.register(net.xuwu.aetherreforged.combat.DawnwingDash.class);
        NeoForge.EVENT_BUS.register(SolarSanctumManager.class);
        NeoForge.EVENT_BUS.register(LunarExpanseManager.class);
        NeoForge.EVENT_BUS.register(DaylightDomeManager.class);
        NeoForge.EVENT_BUS.register(net.xuwu.aetherreforged.worldgen.lunar.StarTrials.class);

        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientEvents.init(modEventBus);
        }
    }
}

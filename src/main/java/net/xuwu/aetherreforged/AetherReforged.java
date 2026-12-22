package net.xuwu.aetherreforged;

import com.mojang.logging.LogUtils;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.common.MinecraftForge;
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

    public AetherReforged() {
        IEventBus modEventBus = net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus();
        LOGGER.info("Initializing Aether: Reforged ({})", MOD_ID);

        net.minecraftforge.fml.ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, AetherReforgedConfig.COMMON_SPEC);
        net.xuwu.aetherreforged.core.DungeonOptions.init(modEventBus);
        ModRegistries.registerAll(modEventBus);
        modEventBus.addListener(ModRegistries::registerAttributes);
        ModNetworking.registerPayloads();

        MinecraftForge.EVENT_BUS.addListener(net.xuwu.aetherreforged.item.RematchTokenItem::addChestLoot);
        MinecraftForge.EVENT_BUS.register(net.xuwu.aetherreforged.combat.BossCombatEvents.class);
        MinecraftForge.EVENT_BUS.register(net.xuwu.aetherreforged.combat.AetherGearEvents.class);
        MinecraftForge.EVENT_BUS.register(ArenaProtectionEvents.class);
        MinecraftForge.EVENT_BUS.register(net.xuwu.aetherreforged.combat.DawnwingDash.class);
        MinecraftForge.EVENT_BUS.register(SolarSanctumManager.class);
        MinecraftForge.EVENT_BUS.register(LunarExpanseManager.class);
        MinecraftForge.EVENT_BUS.register(DaylightDomeManager.class);
        MinecraftForge.EVENT_BUS.register(net.xuwu.aetherreforged.worldgen.lunar.StarTrials.class);

        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientEvents.init(modEventBus);
        }
    }
}

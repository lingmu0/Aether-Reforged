package net.xuwu.aetherreforged.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.xuwu.aetherreforged.client.compat.AetherTooltipHandler;
import net.xuwu.aetherreforged.client.hud.ReforgedBossHud;
import net.xuwu.aetherreforged.client.renderer.AstralLunarisRenderer;
import net.xuwu.aetherreforged.client.renderer.AstralPrismRenderer;
import net.xuwu.aetherreforged.client.renderer.AstralRiftBlockEntityRenderer;
import net.xuwu.aetherreforged.client.renderer.DaylightBarrierBlockEntityRenderer;
import net.xuwu.aetherreforged.client.renderer.LegendarySunSpiritRenderer;
import net.xuwu.aetherreforged.client.renderer.LittleSliderRenderer;
import net.xuwu.aetherreforged.client.renderer.LunarEffectRenderers;
import net.xuwu.aetherreforged.client.renderer.ReforgedProjectileRenderers;
import net.xuwu.aetherreforged.client.renderer.RemasteredSliderRenderer;
import net.xuwu.aetherreforged.client.renderer.RemasteredSunSpiritRenderer;
import net.xuwu.aetherreforged.client.renderer.RemasteredValkyrieQueenRenderer;
import net.xuwu.aetherreforged.client.renderer.SliderConstructRenderer;
import net.xuwu.aetherreforged.client.renderer.SliderModels;
import net.xuwu.aetherreforged.client.renderer.SliderWallMuralRenderer;
import net.xuwu.aetherreforged.client.renderer.StarGuardianRenderer;
import net.xuwu.aetherreforged.client.renderer.SunConstructRenderer;
import net.xuwu.aetherreforged.client.renderer.SunCrystalRenderer;
import net.xuwu.aetherreforged.client.renderer.SunModels;
import net.xuwu.aetherreforged.client.renderer.ValkyrieBoomerangLanceRenderer;
import net.xuwu.aetherreforged.client.renderer.ValkyrieGuardRenderer;
import net.xuwu.aetherreforged.client.renderer.ValkyrieSeraphCloneRenderer;
import net.xuwu.aetherreforged.client.vfx.AstralRiftTransition;
import net.xuwu.aetherreforged.client.vfx.LunarFinale;
import net.xuwu.aetherreforged.client.vfx.BlockShockwaveRenderer;
import net.xuwu.aetherreforged.client.vfx.CataclysmLunarVfx;
import net.xuwu.aetherreforged.client.vfx.DaylightDomeRenderer;
import net.xuwu.aetherreforged.client.vfx.ExcaliburImpactFrame;
import net.xuwu.aetherreforged.client.vfx.LunarArenaBarrierRenderer;
import net.xuwu.aetherreforged.client.vfx.LunarExpanseSkyEffects;
import net.xuwu.aetherreforged.client.vfx.LunarMirrorWaterRenderer;
import net.xuwu.aetherreforged.client.vfx.LunarShaderCompat;
import net.xuwu.aetherreforged.client.vfx.LunarSpellShaders;
import net.xuwu.aetherreforged.client.vfx.SeamlessSolarTransferScreen;
import net.xuwu.aetherreforged.client.vfx.SolarPortalRenderer;
import net.xuwu.aetherreforged.client.vfx.TelegraphRenderer;
import net.xuwu.aetherreforged.client.vfx.ValkyrieVfxRenderer;
import net.xuwu.aetherreforged.core.ModRegistries;
import net.xuwu.aetherreforged.entity.valkyrie.RemasteredValkyrieQueenEntity;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieSeraphCloneEntity;

import java.util.ArrayList;
import java.util.List;

public final class ClientEvents {
    private static final List<Entity> EFFECT_CASTERS = new ArrayList<>();
    private ClientEvents() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(ClientEvents::registerRenderers);
        modBus.addListener(DashClient::register);
        MinecraftForge.EVENT_BUS.addListener(DashClient::input);
        MinecraftForge.EVENT_BUS.addListener(DashClient::hud);
        MinecraftForge.EVENT_BUS.addListener(DashClient::renderEchoes);
        modBus.addListener(ClientEvents::registerDimensionEffects);
        modBus.addListener(SolarPortalRenderer::registerShader);
        modBus.addListener(ValkyrieVfxRenderer::registerBladeShader);
        modBus.addListener(LunarMirrorWaterRenderer::registerShader);
        modBus.addListener(LunarSpellShaders::registerShaders);
        modBus.addListener(LunarArenaBarrierRenderer::registerShader);
        modBus.addListener(DaylightDomeRenderer::registerShader);
        modBus.addListener(SliderModels::registerAdditionalModels);
        modBus.addListener(SunModels::registerAdditionalModels);
        modBus.addListener(ClientEvents::registerReloadListeners);

        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, ClientEvents::onEntityJoin);
        MinecraftForge.EVENT_BUS.addListener(ClientEvents::onEntityLeave);
        MinecraftForge.EVENT_BUS.addListener(ClientEvents::onUnload);
        MinecraftForge.EVENT_BUS.addListener(ClientEvents::onClientTick);
        MinecraftForge.EVENT_BUS.addListener(SolarPortalRenderer::onTickPre);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, SeamlessSolarTransferScreen::onScreenOpening);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LunarShaderCompat::onRenderLevelStage);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, LunarMirrorWaterRenderer::onRenderLevelStage);
        MinecraftForge.EVENT_BUS.addListener(TelegraphRenderer::onRenderLevelStage);
        MinecraftForge.EVENT_BUS.addListener(BlockShockwaveRenderer::onRenderLevelStage);
        MinecraftForge.EVENT_BUS.addListener(ValkyrieVfxRenderer::onRenderLevelStage);
        MinecraftForge.EVENT_BUS.addListener(ExcaliburImpactFrame::onRenderLevelStage);
        MinecraftForge.EVENT_BUS.addListener(SolarPortalRenderer::onRenderLevelStage);
        MinecraftForge.EVENT_BUS.addListener(DaylightDomeRenderer::onRenderLevelStage);
        MinecraftForge.EVENT_BUS.addListener(CataclysmLunarVfx::onRenderLevelStage);
        MinecraftForge.EVENT_BUS.addListener(LunarArenaBarrierRenderer::onRenderLevelStage);
        MinecraftForge.EVENT_BUS.addListener(AstralRiftBlockEntityRenderer::onRenderLevelStage);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, LunarFinale::render);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LunarShaderCompat::onRenderFramePre);
        MinecraftForge.EVENT_BUS.addListener(SolarPortalRenderer::onFramePre);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, AstralRiftTransition::onRenderFramePre);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, SolarPortalRenderer::onFramePost);
        MinecraftForge.EVENT_BUS.addListener(TelegraphRenderer::onCameraAngles);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, AstralRiftTransition::onCameraAngles);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, AstralRiftTransition::onMovementInput);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, AstralRiftTransition::onInteractionTriggered);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, AstralRiftTransition::onMouseScroll);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, ReforgedBossHud::onRenderBossBar);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, AstralRiftTransition::onRenderGuiPost);
        MinecraftForge.EVENT_BUS.addListener(AetherTooltipHandler::onItemTooltip);
        MinecraftForge.EVENT_BUS.addListener(ClientEvents::onLoggingOut);
    }

    private static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) resources -> SolarPortalRenderer.invalidatePreview());
    }

    private static void registerDimensionEffects(RegisterDimensionSpecialEffectsEvent event) {
        event.register(LunarExpanseSkyEffects.EFFECTS_ID, new LunarExpanseSkyEffects());
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModRegistries.REMASTERED_SLIDER.get(), RemasteredSliderRenderer::new);
        event.registerEntityRenderer(ModRegistries.LITTLE_SLIDER.get(), LittleSliderRenderer::new);
        event.registerEntityRenderer(ModRegistries.SLIDER_CONSTRUCT.get(), SliderConstructRenderer::new);
        event.registerEntityRenderer(ModRegistries.SLIDER_WALL_MURAL.get(), SliderWallMuralRenderer::new);
        event.registerEntityRenderer(ModRegistries.REMASTERED_VALKYRIE_QUEEN.get(), RemasteredValkyrieQueenRenderer::new);
        event.registerEntityRenderer(ModRegistries.VALKYRIE_GUARD.get(), ValkyrieGuardRenderer::new);
        event.registerEntityRenderer(ModRegistries.REMASTERED_SUN_SPIRIT.get(), RemasteredSunSpiritRenderer::new);
        event.registerEntityRenderer(ModRegistries.LEGENDARY_SUN_SPIRIT.get(), LegendarySunSpiritRenderer::new);
        event.registerEntityRenderer(ModRegistries.SUN_CONSTRUCT.get(), SunConstructRenderer::new);

        event.registerEntityRenderer(ModRegistries.SLIDER_STONE_PLATE.get(), ReforgedProjectileRenderers.SliderPlateRenderer::new);
        event.registerEntityRenderer(ModRegistries.VALKYRIE_THUNDER_ORB.get(),
                ctx -> new ReforgedProjectileRenderers.GlowingOrbRenderer<>(ctx, 0.21F, 1.0F, 0.88F, 0.28F, 1.0F, 0.98F, 0.78F));
        event.registerEntityRenderer(ModRegistries.VALKYRIE_HEAVEN_SPEAR.get(), ReforgedProjectileRenderers.HeavenSpearRenderer::new);
        event.registerEntityRenderer(ModRegistries.VALKYRIE_FEATHER_BLADE.get(), ReforgedProjectileRenderers.FeatherBladeRenderer::new);
        event.registerEntityRenderer(ModRegistries.VALKYRIE_BOOMERANG_LANCE.get(), ValkyrieBoomerangLanceRenderer::new);
        event.registerEntityRenderer(ModRegistries.VALKYRIE_SERAPH_CLONE.get(), ValkyrieSeraphCloneRenderer::new);
        event.registerEntityRenderer(ModRegistries.SUN_FROST_ORB.get(), ctx -> new SunCrystalRenderer<>(ctx, true));
        event.registerEntityRenderer(ModRegistries.SUN_SOLAR_FIREBALL.get(), ctx -> new SunCrystalRenderer<>(ctx, false));
        event.registerEntityRenderer(ModRegistries.SUN_METEOR.get(), ReforgedProjectileRenderers.SunMeteorRenderer::new);
        event.registerEntityRenderer(ModRegistries.FROST_SUNDIAL_CRYSTAL.get(),
                net.minecraft.client.renderer.entity.NoopRenderer::new);

        event.registerEntityRenderer(ModRegistries.STAR_GUARDIAN.get(), StarGuardianRenderer::new);
        event.registerEntityRenderer(ModRegistries.STAR_SENTINEL.get(), StarGuardianRenderer::new);
        event.registerEntityRenderer(ModRegistries.MIRROR_MAGE.get(), StarGuardianRenderer::new);
        event.registerEntityRenderer(ModRegistries.STAR_BLADE.get(), StarGuardianRenderer::new);
        event.registerEntityRenderer(ModRegistries.ASTRAL_LUNARIS.get(), AstralLunarisRenderer::new);
        event.registerEntityRenderer(ModRegistries.ASTRAL_PRISM.get(), AstralPrismRenderer::new);
        event.registerEntityRenderer(ModRegistries.LUNAR_ORB.get(), LunarEffectRenderers.OrbRenderer::new);
        event.registerEntityRenderer(ModRegistries.LUNAR_MIRAGE.get(), LunarEffectRenderers.MirageRenderer::new);
        event.registerEntityRenderer(ModRegistries.ASTRAL_METEOR.get(), LunarEffectRenderers.MeteorRenderer::new);
        event.registerEntityRenderer(ModRegistries.LUNAR_CRESCENT_WAVE.get(), LunarEffectRenderers.CrescentWaveRenderer::new);

        event.registerBlockEntityRenderer(ModRegistries.DAYLIGHT_BARRIER_BE.get(), DaylightBarrierBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(ModRegistries.ASTRAL_RIFT_BE.get(), AstralRiftBlockEntityRenderer::new);
    }

    private static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ClientLevel)) return;
        Entity e = event.getEntity();
        LunarRenderEntities.join(e);
        if ((e instanceof RemasteredValkyrieQueenEntity || e instanceof ValkyrieSeraphCloneEntity)
                && !EFFECT_CASTERS.contains(e)) EFFECT_CASTERS.add(e);
    }

    private static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ClientLevel)) return;
        LunarRenderEntities.leave(event.getEntity());
        EFFECT_CASTERS.remove(event.getEntity());
    }

    private static void onUnload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ClientLevel old)) return;
        LunarRenderEntities.unload(old);
        DashClient.clear();
        EFFECT_CASTERS.removeIf(e -> e.level() == old);
        // Portal previews have their own dimension handoff and must survive this transition.
        AstralRiftBlockEntityRenderer.clearQueue();
        clearCombatEffects();
    }

    public static boolean inGuardGauntlet() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.isAlive() || mc.player.isSpectator()) return false;
        for (Entity e : EFFECT_CASTERS) {
            if (e.level() == mc.level && e instanceof RemasteredValkyrieQueenEntity queen
                    && queen.hearsGuardMusic(mc.player)) return true;
        }
        return false;
    }

    private static void onClientTick(ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && !mc.isPaused()) {
            DashClient.tick(mc);
            for (Entity entity : EFFECT_CASTERS) {
                if (entity.level() != mc.level || entity.isRemoved()) continue;
                if (entity instanceof RemasteredValkyrieQueenEntity queen) {
                    ValkyrieVfxRenderer.tickEntityEffects(queen);
                } else if (entity instanceof ValkyrieSeraphCloneEntity clone) {
                    ValkyrieVfxRenderer.tickEntityEffects(clone);
                }
            }
        }
        TelegraphRenderer.clientTick();
        BlockShockwaveRenderer.clientTick();
        ValkyrieVfxRenderer.clientTick();
        ExcaliburImpactFrame.clientTick();
        SolarPortalRenderer.clientTick();
        AstralRiftTransition.clientTick();
        CataclysmLunarVfx.clientTick();
        LunarMirrorWaterRenderer.clientTick();
        LunarArenaBarrierRenderer.clientTick();
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        LunarRenderEntities.clear();
        DashClient.clear();
        EFFECT_CASTERS.clear();
        ReforgedBossHud.clearAll();
        clearCombatEffects();
        SolarPortalRenderer.clearAll();
        AstralRiftTransition.clearAll();
        AstralRiftBlockEntityRenderer.clearQueue();
        LunarMirrorWaterRenderer.clearAll();
        LunarArenaBarrierRenderer.clearAll();
        LunarExpanseSkyEffects.clearState();
        LunarShaderCompat.clearAll();
        LunarSpellShaders.releaseBuffers();
    }

    private static void clearCombatEffects() {
        LunarFinale.clear();
        TelegraphRenderer.clearAll();
        BlockShockwaveRenderer.clearAll();
        ValkyrieVfxRenderer.clearAll();
        ExcaliburImpactFrame.clearAll();
        CataclysmLunarVfx.clearAll();
        LunarMirrorWaterRenderer.clearAll();
        LunarArenaBarrierRenderer.clearAll();
        LunarExpanseSkyEffects.clearState();
        LunarShaderCompat.clearAll();
    }
}

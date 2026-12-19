package net.xuwu.aetherreforged.client.vfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.xuwu.aetherreforged.worldgen.sanctum.SolarSanctumManager;

/** Keeps the vanilla loading background and Aether travel overlays out of the pit transfer. */
public final class SeamlessSolarTransferScreen extends Screen {
    private final ReceivingLevelScreen vanillaScreen;

    private SeamlessSolarTransferScreen(ReceivingLevelScreen vanillaScreen) {
        super(Component.empty());
        this.vanillaScreen = vanillaScreen;
    }

    public static boolean enteringSanctum(Minecraft mc) {
        return SolarPortalRenderer.hasPendingTransfer() && mc.player != null
                && !SolarSanctumManager.isInSolarSanctum(mc.player.level())
                && SolarSanctumManager.isInSolarSanctum(mc.player.connection.getLevel());
    }

    public static void onScreenOpening(ScreenEvent.Opening event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getNewScreen() instanceof ReceivingLevelScreen receiving
                && (enteringSanctum(mc) || AstralRiftTransition.isSuppressingLoadingScreen(mc))) {
            // Forge fires Opening before Minecraft releases the mouse. Keep gameplay
            // focus through the respawn instead of exposing a cursor for one frame.
            if (mc.screen == null && mc.mouseHandler.isMouseGrabbed()) event.setCanceled(true);
            else event.setNewScreen(new SeamlessSolarTransferScreen(receiving));
        }
    }

    @Override
    public void tick() {
        if (!SolarPortalRenderer.hasPendingTransfer() && !AstralRiftTransition.isSuppressingLoadingScreen(this.minecraft)
                && this.minecraft.screen == this) {
            this.minecraft.setScreen(this.vanillaScreen);
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void updateNarrationState(NarrationElementOutput output) {
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (AstralRiftTransition.isActive()) {
            AstralRiftTransition.renderOverlay(graphics, this.width, this.height, partialTick);
        } else if (SolarPortalRenderer.needsTransferBackdrop()) {
            // Also covers entry before the source world has presented its first frame.
            graphics.fill(0, 0, this.width, this.height, 0xFF180906);
        }
    }
}

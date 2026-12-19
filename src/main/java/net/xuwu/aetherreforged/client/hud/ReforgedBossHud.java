package net.xuwu.aetherreforged.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundBossEventPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.network.ModNetworking;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Custom pixel-art Boss HUD for the three dungeons, including a compact outer sanctum variant.
 * Hooks CustomizeGuiOverlayEvent.BossEventProgress at HIGH priority (before The Aether's NORMAL listener)
 * so ONLY bosses that opt in via usesCustomBossHud() replace the default bar with zero duplicates,
 * rendering ONLY the clean boss name in crisp default Minecraft font.
 */
public final class ReforgedBossHud {
    private static final ResourceLocation VALKYRIE_BAR_TEX =
            ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "textures/gui/valkyrie_boss_bar.png");
    private static final ResourceLocation SLIDER_BAR_TEX =
            ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "textures/gui/slider_boss_bar.png");

    private static final ResourceLocation SOLAR_BAR_TEX =
            ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "textures/gui/solar_boss_bar.png");
    private static final ResourceLocation DIAMOND_BAR_TEX =
            ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "textures/gui/diamond_boss_bar.png");
    private static final int TEX_W = 256;
    private static final int TEX_H = 128;

    private static final int FRAME_W = 226;
    private static final int FRAME_H = 28;
    private static final int HP_OFFSET_X = 22;
    private static final int HP_OFFSET_Y = 12;
    private static final int HP_W = 182;
    private static final int HP_H = 7;

    private static final int POSTURE_FRAME_U = 53;
    private static final int POSTURE_FRAME_V = 54;
    private static final int POSTURE_FRAME_W = 120;
    private static final int POSTURE_FRAME_H = 5;
    private static final int POSTURE_OFFSET_Y = 21; // Flush directly underneath HP bar rim!

    private static final int POSTURE_FILL_U = 57;
    private static final int POSTURE_FILL_NORMAL_V = 64;
    private static final int POSTURE_FILL_STAGGER_V = 70;
    private static final int POSTURE_FILL_W = 112;
    private static final int POSTURE_FILL_H = 2;

    private static final Map<String, ModNetworking.BossHudSyncPayload> ACTIVE_BOSSES = new HashMap<>();
    private static final ClientboundBossEventPacket.Handler REMOVAL_HANDLER = new ClientboundBossEventPacket.Handler() {
        @Override
        public void remove(UUID id) {
            ACTIVE_BOSSES.remove(id.toString());
        }
    };

    private ReforgedBossHud() {}

    public static void applySync(ModNetworking.BossHudSyncPayload payload) {
        if (!payload.active()) {
            ACTIVE_BOSSES.remove(payload.bossUuid());
        } else {
            ACTIVE_BOSSES.put(payload.bossUuid(), payload);
        }
    }

    public static void clearAll() {
        ACTIVE_BOSSES.clear();
    }

    public static void onBossEventUpdated(ClientboundBossEventPacket packet) {
        packet.dispatch(REMOVAL_HANDLER);
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        // Rendered via CustomizeGuiOverlayEvent.BossEventProgress to guarantee zero duplicate bars.
    }

    public static void onRenderBossBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        String eventId = event.getBossEvent().getId().toString();
        ModNetworking.BossHudSyncPayload boss = ACTIVE_BOSSES.get(eventId);
        Component displayName = event.getBossEvent().getName();
        ModNetworking.BossTheme theme = boss != null
                ? ModNetworking.BossTheme.byId(boss.themeId())
                : themeForBossName(displayName);
        if (theme == null) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        GuiGraphics g = event.getGuiGraphics();
        long gameTime = mc.level != null ? mc.level.getGameTime() : 0L;

        int centerX = event.getX() + 91;
        int frameX = centerX - (FRAME_W / 2);
        int titleY = event.getY() - 9;
        int frameY = event.getY() + 1;

        boolean servant = theme == ModNetworking.BossTheme.SOLAR_SERVANT;
        boolean phase2 = boss != null && boss.phase() >= 2;
        float hpProgress = Mth.clamp(event.getBossEvent().getProgress(), 0.0F, 1.0F);
        ResourceLocation barTex = switch (theme) {
            case BRONZE -> SLIDER_BAR_TEX;
            case SILVER -> VALKYRIE_BAR_TEX;
            case GOLD, SOLAR_SERVANT -> SOLAR_BAR_TEX;
            case DIAMOND -> DIAMOND_BAR_TEX;
        };

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        int frameV = servant ? 108 : phase2 ? 80 : 0;
        g.blit(barTex, frameX, frameY, 0, frameV, FRAME_W, servant ? 20 : FRAME_H, TEX_W, TEX_H);

        int hpFillW = Math.round(HP_W * hpProgress);
        if (hpFillW > 0) {
            int hpFillV = phase2 ? 42 : 32;
            g.blit(barTex,
                    frameX + HP_OFFSET_X, frameY + (servant ? 6 : HP_OFFSET_Y),
                    HP_OFFSET_X, hpFillV, hpFillW, HP_H, TEX_W, TEX_H);
        }

        float secProgress = boss == null ? 1.0F : Mth.clamp(boss.secondaryRatio(), 0.0F, 1.0F);
        if (servant) {
            boolean staggered = boss != null && boss.staggered();
            int width = staggered ? 78 : Math.round(78 * secProgress);
            if (width > 0 && (!staggered || (gameTime / 4L) % 2L == 0L)) {
                g.blit(barTex, frameX + 74, frameY + 17, 74, staggered ? 70 : 74, width, 2, TEX_W, TEX_H);
            }
        } else if (theme != ModNetworking.BossTheme.BRONZE && theme != ModNetworking.BossTheme.DIAMOND) {
            boolean invulnerable = boss != null && "hud.aether_reforged.solar_shield_invuln".equals(boss.secondaryLabelKey());
            int postureFrameX = frameX + POSTURE_FRAME_U;
            int postureFrameY = frameY + POSTURE_OFFSET_Y;
            g.blit(barTex,
                    postureFrameX, postureFrameY,
                    POSTURE_FRAME_U, POSTURE_FRAME_V, POSTURE_FRAME_W, POSTURE_FRAME_H, TEX_W, TEX_H);

            if (boss != null && boss.staggered()) {
                if ((gameTime / 4L) % 2L == 0L) {
                    g.blit(barTex,
                            frameX + POSTURE_FILL_U, postureFrameY + 1,
                            POSTURE_FILL_U, POSTURE_FILL_STAGGER_V, POSTURE_FILL_W, POSTURE_FILL_H, TEX_W, TEX_H);
                }
            } else {
                int secFillW = Math.round(POSTURE_FILL_W * secProgress);
                if (secFillW > 0) {
                    g.blit(barTex,
                            frameX + POSTURE_FILL_U, postureFrameY + 1,
                            POSTURE_FILL_U, invulnerable ? POSTURE_FILL_STAGGER_V : POSTURE_FILL_NORMAL_V, secFillW, POSTURE_FILL_H, TEX_W, TEX_H);
                }
            }
        }

        RenderSystem.disableBlend();

        // 4. Clean boss name ONLY in crisp native default Minecraft font (zero phase/stagger tags!)
        int textColor;
        if (theme == ModNetworking.BossTheme.BRONZE) {
            textColor = phase2 ? 0xFFFFB8AA : 0xFFD8F4FF;
        } else if (theme == ModNetworking.BossTheme.DIAMOND) {
            textColor = phase2 ? 0xFFE6C8FF : 0xFFD8F6FF;
        } else {
            textColor = phase2 ? 0xFFFFF3B8 : 0xFFF2F6FF;
        }
        g.drawCenteredString(font, displayName, centerX, titleY, textColor);

        event.setIncrement(servant ? 30 : theme == ModNetworking.BossTheme.BRONZE ? 33 : 36);
        event.setCanceled(true);
    }

    @Nullable
    private static ModNetworking.BossTheme themeForBossName(Component name) {
        if (name.getContents() instanceof TranslatableContents text) {
            return switch (text.getKey()) {
                case "entity.aether_reforged.remastered_valkyrie_queen.bossbar" -> ModNetworking.BossTheme.SILVER;
                case "entity.aether_reforged.remastered_slider.bossbar" -> ModNetworking.BossTheme.BRONZE;
                case "entity.aether_reforged.legendary_sun_spirit.phase1",
                        "entity.aether_reforged.legendary_sun_spirit.phase2" -> ModNetworking.BossTheme.GOLD;
                case "entity.aether_reforged.remastered_sun_spirit" -> ModNetworking.BossTheme.SOLAR_SERVANT;
                case "entity.aether_reforged.astral_lunaris.bossbar" -> ModNetworking.BossTheme.DIAMOND;
                default -> null;
            };
        }
        return null;
    }
}

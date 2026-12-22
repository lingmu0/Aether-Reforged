package net.xuwu.aetherreforged.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.math.Axis;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.xuwu.aetherreforged.client.vfx.AstralRiftTransition;
import net.xuwu.aetherreforged.client.vfx.LunarShaderCompat;
import net.xuwu.aetherreforged.combat.DashMeter;
import net.xuwu.aetherreforged.core.AetherReforgedConfig;
import net.xuwu.aetherreforged.network.ModNetworking;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

public final class DashClient {
    public static final KeyMapping DASH = new KeyMapping("key.aether_reforged.dash", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, "key.categories.aether_reforged");
    private static final Map<Integer, Integer> trails = new HashMap<>();
    private static final ArrayDeque<Echo> echoes = new ArrayDeque<>();
    private static PlayerModel<AbstractClientPlayer> regular, slim;
    private static int clock, max, cooldown = 1, debt;
    private static int step = -1;
    private static Vec3 displacement = Vec3.ZERO;

    private record Echo(AbstractClientPlayer player, Vec3 pos, float yaw, float stride, float speed, int birth) {}

    private DashClient() {}

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(DASH);
    }

    static void clear() {
        trails.clear();
        echoes.clear();
        regular = slim = null;
        max = debt = clock = 0;
        step = -1;
    }

    public static void accept(ModNetworking.DashSync packet) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        boolean start = packet.dx() != 0 || packet.dz() != 0;
        if (start) trails.put(packet.playerId(), clock + DashMeter.DURATION);
        if (packet.playerId() != mc.player.getId()) return;
        max = packet.max();
        cooldown = packet.cooldown();
        debt = packet.debt();
        if (max == 0) step = -1;
        if (start) {
            displacement = new Vec3(packet.dx(), 0, packet.dz());
            step = 0;
        }
    }

    // Let vanilla handle collisions, gravity, steps and normal movement packets.
    static void input(MovementInputUpdateEvent event) {
        if (step < 0) return;
        var player = Minecraft.getInstance().player;
        if (player == null || !player.isAlive() || player.isPassenger() || player.isSpectator()
                || AstralRiftTransition.isLockingControls()) {
            step = -1;
            return;
        }
        var input = event.getInput();
        input.leftImpulse = input.forwardImpulse = 0;
        input.jumping = false;
        double speed = DashMeter.fraction(step);
        player.setDeltaMovement(displacement.x * speed, player.getDeltaMovement().y, displacement.z * speed);
        if (++step == DashMeter.DURATION) step = -1;
    }

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        clock++;
        if (debt > 0) debt--;
        while (DASH.consumeClick()) {
            if (max == 0 || mc.screen != null || step >= 0 || AstralRiftTransition.isLockingControls()
                    || DashMeter.charges(max, cooldown, debt) == 0) continue;
            int forward = (mc.options.keyUp.isDown() ? 1 : 0) - (mc.options.keyDown.isDown() ? 1 : 0);
            int left = (mc.options.keyLeft.isDown() ? 1 : 0) - (mc.options.keyRight.isDown() ? 1 : 0);
            ModNetworking.requestDash(left, forward);
        }
        while (!echoes.isEmpty() && clock - echoes.peekFirst().birth >= 6) echoes.removeFirst();
        if (trails.isEmpty()) return;
        var it = trails.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (clock > entry.getValue() || !(mc.level.getEntity(entry.getKey()) instanceof AbstractClientPlayer p)
                    || !p.isAlive() || p.isInvisibleTo(mc.player)) {
                it.remove();
                continue;
            }
            // Sample actual positions so ghosts stop at walls. Bound memory even on crowded servers.
            if (echoes.size() >= 96) echoes.removeFirst();
            echoes.addLast(new Echo(p, new Vec3(p.xo, p.yo, p.zo), p.yBodyRot,
                    p.walkAnimation.position(), p.walkAnimation.speed(), clock));
        }
    }

    static void renderEchoes(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || echoes.isEmpty()
                || LunarShaderCompat.isRenderingShadowPass()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        Vec3 camera = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        RenderType previous = null;
        for (Echo e : echoes) {
            var p = e.player;
            if (p.level() != mc.level || p.isRemoved() || p.isInvisibleTo(mc.player)
                    || e.pos.distanceToSqr(camera) > 64 * 64 || e.pos.distanceToSqr(p.position()) < .012) continue;
            if (p == mc.player && mc.options.getCameraType().isFirstPerson()
                    && e.pos.add(0, p.getEyeHeight(), 0).distanceToSqr(camera) < .7) continue;
            float alpha = .42F * (1 - (clock - e.birth + partial) / 6F);
            if (alpha <= 0) continue;
            boolean thin = p.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM;
            if (regular == null) regular = new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
            if (slim == null) slim = new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), true);
            var model = thin ? slim : regular;
            model.setupAnim(p, e.stride, e.speed, p.tickCount, 0, 0);
            RenderType layer = RenderType.entityTranslucent(p.getSkin().texture());
            if (previous != null && previous != layer) buffers.endBatch(previous);
            previous = layer;
            pose.pushPose();
            try {
                pose.translate(e.pos.x - camera.x, e.pos.y - camera.y, e.pos.z - camera.z);
                pose.mulPose(Axis.YP.rotationDegrees(180 - e.yaw));
                pose.scale(-.9375F, -.9375F, .9375F);
                pose.translate(0, -1.501, 0);
                model.renderToBuffer(pose, buffers.getBuffer(layer), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                        ((int) (255 * alpha) << 24) | 0x8DEFFF);
            } finally {
                pose.popPose();
            }
        }
        if (previous != null) buffers.endBatch(previous);
    }

    private static final ResourceLocation WINGS = ResourceLocation.fromNamespaceAndPath(
            "aether_reforged", "textures/gui/dawnwing_dash.png");
    private static final int WIDTH = 17, HEIGHT = 13, STRIDE = 14;
    private static final int READY = 0, EMPTY = 1, CHARGING = 2, GLINT = 3;

    static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (max < 1 || mc.player == null || !mc.player.isAlive() || mc.player.isSpectator() || mc.options.hideGui) return;
        GuiGraphics g = event.getGuiGraphics();
        int width = WIDTH + (max - 1) * STRIDE;
        int x = Math.max(0, g.guiWidth() - width - AetherReforgedConfig.DASH_HUD_RIGHT.get());
        int y = Math.max(0, g.guiHeight() - HEIGHT - AetherReforgedConfig.DASH_HUD_BOTTOM.get());
        int ready = DashMeter.charges(max, cooldown, debt);
        int progress = (cooldown - debt % cooldown) % cooldown;
        int fill = WIDTH * progress / cooldown;
        for (int i = 0; i < max; i++) {
            int px = x + i * STRIDE;
            if (i < ready) {
                wing(g, px, y, READY, 0, WIDTH);
            } else if (i == ready && fill > 0) {
                // The leading highlight follows the sprite silhouette. Gold is reserved for usable charges.
                if (fill > 1) wing(g, px, y, CHARGING, 0, fill - 1);
                wing(g, px, y, GLINT, fill - 1, 1);
                wing(g, px, y, EMPTY, fill, WIDTH - fill);
            } else {
                wing(g, px, y, EMPTY, 0, WIDTH);
            }
        }
    }

    private static void wing(GuiGraphics g, int x, int y, int row, int offset, int width) {
        g.blit(WINGS, x + offset, y, offset, row * HEIGHT, width, HEIGHT, WIDTH, HEIGHT * 4);
    }
}

package net.xuwu.aetherreforged.client.vfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.network.ModNetworking.LunarCollapsePayload;
import org.joml.Matrix4f;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static net.xuwu.aetherreforged.worldgen.lunar.LunarExpanseManager.*;

/** One clock per encounter. Late arrivals resume the saved collapse instead of replaying it. */
public final class LunarFinale {
    private static LunarCollapsePayload collapse;
    private static final Matrix4f view = new Matrix4f();
    private static final Matrix4f clip = new Matrix4f();
    private static LunarGlass glass;
    private static boolean failed;
    private static boolean captured;

    private LunarFinale() {}

    public static void start(LunarCollapsePayload packet) {
        if (packet.equals(collapse) || !isInLunarExpanse(Minecraft.getInstance().level)) return;
        if (glass != null) {
            glass.close();
            glass = null;
        }
        collapse = packet;
        CataclysmLunarVfx.clearAll();
    }

    public static void clear() {
        collapse = null;
        captured = failed = false;
        if (glass != null) {
            glass.close();
            glass = null;
        }
    }

    private static boolean active(ClientLevel level) {
        var player = Minecraft.getInstance().player;
        return collapse != null && !failed && player != null && isInLunarExpanse(level)
                && nearestSlotIndex(player.getX()) == collapse.slot();
    }

    public static boolean isVoid(ClientLevel level) {
        return active(level) && level.getGameTime() - collapse.start() >= VOID_TICK;
    }

    private static String source(String extension) throws IOException {
        var id = ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "shaders/lunaris/finale." + extension);
        try (var in = Minecraft.getInstance().getResourceManager().open(id)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    public static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (!active(level) || LunarShaderCompat.isRenderingShadowPass()) return;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            LunarShaderCompat.worldMatrices(event, view, clip);
            clip.mul(view);
            captured = clip.isFinite() && Math.abs(clip.determinant()) > 1.0e-8F;
            return;
        }
        if (!captured || event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        captured = false;
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float age = level.getGameTime() - collapse.start() + pt;
        if (age < IMPACT_TICK) return;
        var target = mc.getMainRenderTarget();
        if (target.width < 1 || target.height < 1) return;
        Vec3 eye = event.getCamera().getPosition();
        Vec3 impact = new Vec3(collapse.x(), PLAYER_SPAWN_Y, collapse.z()).subtract(eye);
        BlockPos exit = new BlockPos(slotOriginX(collapse.slot()), PLAYER_SPAWN_Y, 0);
        Vec3 portal = Vec3.atBottomCenterOf(exit).subtract(eye);
        float opening = AstralRiftTransition.getWorldRiftExpansion(exit, pt);
        try {
            if (glass == null) glass = new LunarGlass(source("vsh"), source("fsh"));
            boolean shattering = age >= SHATTER_TICK && age < VOID_TICK;
            // Keep the last intact moon, water and body on the same sheet while it breaks.
            boolean capture = !shattering || !glass.hasScene();
            glass.draw(target.frameBufferId, target.getColorTextureId(), target.getDepthTextureId(),
                    target.width, target.height, new Matrix4f(clip).invert(), impact, portal,
                    Math.min(age, VOID_TICK + 20), (level.getGameTime() & 65535) + pt, opening, capture);
        } catch (IOException | RuntimeException ex) {
            failed = true;
            AetherReforged.LOGGER.error("Disabling the lunar mirror effect for this level", ex);
        }
    }
}

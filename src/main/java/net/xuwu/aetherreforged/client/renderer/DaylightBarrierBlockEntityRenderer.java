package net.xuwu.aetherreforged.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.client.vfx.LunarShaderCompat;
import net.xuwu.aetherreforged.worldgen.lunar.AetherTimeHelper;
import net.xuwu.aetherreforged.worldgen.lunar.DaylightBarrierBlock;
import net.xuwu.aetherreforged.worldgen.lunar.DaylightBarrierBlockEntity;
import org.joml.Matrix4f;

/**
 * Renders the flowing golden-white Daylight Barrier curtain during daytime,
 * fading cleanly away at night so players immediately see the entrance is open.
 */
public class DaylightBarrierBlockEntityRenderer implements BlockEntityRenderer<DaylightBarrierBlockEntity> {
    private static final ResourceLocation TEX =
            ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "textures/block/daylight_barrier.png");

    public DaylightBarrierBlockEntityRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(DaylightBarrierBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (be.isDomeAnchor() || LunarShaderCompat.isRenderingShadowPass()) {
            // City-wide Daylight Dome anchors are rendered collectively by DaylightDomeRenderer.
            return;
        }
        Level level = be.getLevel();
        if (level == null) return;
        float alpha = AetherTimeHelper.getDaylightBarrierAlpha(level);
        if (alpha <= 0.02F) return;

        float time = (level.getGameTime() + partialTick) * 0.04F;
        float pulse = 0.85F + 0.15F * Mth.sin(time * 2.2F + be.getBlockPos().getX() * 0.5F);
        int a = Mth.clamp((int) (alpha * pulse * 195.0F), 0, 235);
        int r = 255, g = 236, b = 165;

        // Scroll V softly across the 1/4th single-frame strip (texture is 16x64 animated)
        float vScroll = (time * 0.18F) % 0.25F;
        float v0 = vScroll;
        float v1 = v0 + 0.25F;

        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(TEX));
        Matrix4f mat = poseStack.last().pose();
        BlockPos pos = be.getBlockPos();

        // Draw only faces not adjacent to another DaylightBarrierBlock so the curtain looks clean & unified!
        if (!(level.getBlockState(pos.north()).getBlock() instanceof DaylightBarrierBlock)) {
            quad(vc, mat, 0, 0, 0.02F, 1, 0, 0.02F, 1, 1, 0.02F, 0, 1, 0.02F, v0, v1, r, g, b, a, 0, 0, -1);
        }
        if (!(level.getBlockState(pos.south()).getBlock() instanceof DaylightBarrierBlock)) {
            quad(vc, mat, 1, 0, 0.98F, 0, 0, 0.98F, 0, 1, 0.98F, 1, 1, 0.98F, v0, v1, r, g, b, a, 0, 0, 1);
        }
        if (!(level.getBlockState(pos.west()).getBlock() instanceof DaylightBarrierBlock)) {
            quad(vc, mat, 0.02F, 0, 1, 0.02F, 0, 0, 0.02F, 1, 0, 0.02F, 1, 1, v0, v1, r, g, b, a, -1, 0, 0);
        }
        if (!(level.getBlockState(pos.east()).getBlock() instanceof DaylightBarrierBlock)) {
            quad(vc, mat, 0.98F, 0, 0, 0.98F, 0, 1, 0.98F, 1, 1, 0.98F, 1, 0, v0, v1, r, g, b, a, 1, 0, 0);
        }
        if (!(level.getBlockState(pos.relative(Direction.UP)).getBlock() instanceof DaylightBarrierBlock)) {
            quad(vc, mat, 0, 0.98F, 0, 1, 0.98F, 0, 1, 0.98F, 1, 0, 0.98F, 1, v0, v1, r, g, b, a, 0, 1, 0);
        }
    }

    private static void quad(VertexConsumer vc, Matrix4f mat,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             float v0, float v1, int r, int g, int b, int a,
                             float nx, float ny, float nz) {
        vc.addVertex(mat, x0, y0, z0).setColor(r, g, b, a).setUv(0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
        vc.addVertex(mat, x1, y1, z1).setColor(r, g, b, a).setUv(1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
        vc.addVertex(mat, x2, y2, z2).setColor(r, g, b, a).setUv(1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
        vc.addVertex(mat, x3, y3, z3).setColor(r, g, b, a).setUv(0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(nx, ny, nz);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}

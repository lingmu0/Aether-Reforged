package net.xuwu.aetherreforged.client.vfx;

import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.xuwu.aetherreforged.network.ModNetworking;

/**
 * Dist-safe bridge invoked from common BlockEntity / networking code so dedicated servers
 * never touch client-only OpenGL/rendering classes.
 */
public final class SolarPortalClientHooks {
    private SolarPortalClientHooks() {}

    public static void registerPortal(BlockPos pos) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            SolarPortalRenderer.registerPortal(pos);
        }
    }

    public static void unregisterPortal(BlockPos pos) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            SolarPortalRenderer.unregisterPortal(pos);
        }
    }

    public static void onSeamlessTransferPacket(ModNetworking.SeamlessTransferPayload payload) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            SolarPortalRenderer.onSeamlessTransferPacket(payload);
        }
    }
}

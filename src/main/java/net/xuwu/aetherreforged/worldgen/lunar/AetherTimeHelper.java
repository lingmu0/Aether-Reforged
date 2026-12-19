package net.xuwu.aetherreforged.worldgen.lunar;

import com.aetherteam.aether.attachment.AetherDataAttachments;
import com.aetherteam.aether.attachment.AetherTimeAttachment;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * Unified day/night check supporting both The Aether's 72,000-tick cycle (AetherTimeAttachment + Sun Altar)
 * and standard 24,000-tick dimensions consistently across server and client.
 */
public final class AetherTimeHelper {
    private static final ResourceLocation AETHER_DIM_ID =
            ResourceLocation.fromNamespaceAndPath("aether", "the_aether");

    private AetherTimeHelper() {}

    /**
     * Normalized time-of-day fraction in [0.0, 1.0):
     * 0.00 = sunrise (06:00), 0.25 = noon (12:00), 0.50 = sunset (18:00), 0.75 = midnight (00:00).
     */
    public static double getDayFraction(Level level) {
        if (level == null) {
            return 0.25;
        }
        if (LunarExpanseManager.isInLunarExpanse(level)) {
            return 0.75;
        }
        if (AETHER_DIM_ID.equals(level.dimension().location())
                && level.hasData(AetherDataAttachments.AETHER_TIME)) {
            AetherTimeAttachment att = level.getData(AetherDataAttachments.AETHER_TIME);
            long dayLen = Math.max(24000L, AetherTimeAttachment.getTicksPerDay());
            long raw = att.getDayTime() >= 0L ? att.getDayTime() : level.getDayTime();
            return (double) Math.floorMod(raw, dayLen) / (double) dayLen;
        }
        return (double) Math.floorMod(level.getDayTime(), 24000L) / 24000.0;
    }

    /**
     * True during dusk through dawn (roughly 12,480..23,280 in vanilla ticks, scaled cleanly to Aether's day).
     */
    public static boolean isNight(Level level) {
        if (level == null) return false;
        if (LunarExpanseManager.isInLunarExpanse(level)) return true;
        double frac = getDayFraction(level);
        return isNightFraction(frac);
    }

    public static boolean isNightFraction(double frac) {
        double wrapped = frac - Math.floor(frac);
        return wrapped >= 0.52 && wrapped <= 0.97;
    }

    /**
     * Smooth [0..1] barrier opacity for rendering: 1.0 in full daylight, 0.0 at deep night.
     */
    public static float getDaylightBarrierAlpha(Level level) {
        if (level == null || LunarExpanseManager.isInLunarExpanse(level)) {
            return 0.0F;
        }
        double frac = getDayFraction(level);
        if (frac >= 0.54 && frac <= 0.95) {
            return 0.0F;
        }
        if (frac > 0.48 && frac < 0.54) {
            return (float) Mth.clamp((0.54 - frac) / 0.06, 0.0, 1.0);
        }
        if (frac > 0.95 && frac < 0.99) {
            return (float) Mth.clamp((frac - 0.95) / 0.04, 0.0, 1.0);
        }
        return 1.0F;
    }
}

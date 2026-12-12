package net.xuwu.aetherreforged.client.renderer;

import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.xuwu.aetherreforged.AetherReforged;

import java.util.List;

/**
 * Registers standalone Sun Spirit models. The small frozen-status stars still use iceball.json.
 */
public final class SunModels {
    public static final ModelResourceLocation SCORCHING_SUN = loc("sun/scorching_sun_giant_spirit");
    public static final ModelResourceLocation FROZEN_SUN = loc("sun/frozen_sun_giant_spirit");
    public static final ModelResourceLocation SHADOW_SUN = loc("sun/shadow_sun_giant_spirit");

    public static final ModelResourceLocation ICEBALL = loc("sun/iceball");
    public static final ModelResourceLocation FIRERAY = loc("sun/fireray");
    public static final ModelResourceLocation SUN_ALTAR = loc("sun/sun_altar");
    public static final ModelResourceLocation SUN_STONE_TABLET = loc("sun/sun_stone_tablet");
    public static final ModelResourceLocation MAGICAL_CIRCLE_22 = loc("sun/magical_circle_22");
    public static final ModelResourceLocation BLUE_RAY = loc("sun/blue_ray");
    public static final ModelResourceLocation MAGICAL_CIRCLE_23 = loc("sun/magical_circle_23");
    public static final ModelResourceLocation STONEWALL_23 = loc("sun/stonewall_23");
    public static final ModelResourceLocation BARRIER_24 = loc("sun/barrier_24");
    public static final ModelResourceLocation MAGICAL_CIRCLE_25 = loc("sun/magical_circle_25");
    public static final ModelResourceLocation STONE_CONE_25 = loc("sun/stone_cone_25");
    public static final ModelResourceLocation ICE_ARROW = loc("sun/ice_arrow");
    public static final ModelResourceLocation SUN_ARROW = loc("sun/sun_arrow");
    public static final ModelResourceLocation FIREGHOST = loc("sun/fireghost");
    public static final ModelResourceLocation LAVA_LAKE = loc("sun/lava_lake");
    public static final ModelResourceLocation LAVA_RAY = loc("sun/lava_ray");
    public static final ModelResourceLocation MAGICAL_CIRCLE_29 = loc("sun/magical_circle_29");
    public static final ModelResourceLocation STONEWALL_29_1 = loc("sun/stonewall_29_1");
    public static final ModelResourceLocation STONEWALL_29_2 = loc("sun/stonewall_29_2");
    public static final ModelResourceLocation STONEWALL_29_3 = loc("sun/stonewall_29_3");

    public static final List<ModelResourceLocation> ALL = List.of(
            SCORCHING_SUN, FROZEN_SUN, SHADOW_SUN,
            ICEBALL, FIRERAY,
            SUN_ALTAR, SUN_STONE_TABLET, MAGICAL_CIRCLE_22,
            BLUE_RAY, MAGICAL_CIRCLE_23, STONEWALL_23,
            BARRIER_24, MAGICAL_CIRCLE_25, STONE_CONE_25,
            ICE_ARROW, SUN_ARROW, FIREGHOST,
            LAVA_LAKE, LAVA_RAY, MAGICAL_CIRCLE_29,
            STONEWALL_29_1, STONEWALL_29_2, STONEWALL_29_3
    );

    private SunModels() {}

    private static ModelResourceLocation loc(String path) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, path));
    }

    public static void registerAdditionalModels(ModelEvent.RegisterAdditional event) {
        for (ModelResourceLocation mrl : ALL) {
            event.register(mrl);
        }
    }
}

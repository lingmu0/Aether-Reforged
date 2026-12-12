package net.xuwu.aetherreforged.client.model;

import net.minecraft.resources.ResourceLocation;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.entity.sunspirit.RemasteredSunSpiritEntity;
import software.bernie.geckolib.model.GeoModel;

public class RemasteredSunSpiritModel extends GeoModel<RemasteredSunSpiritEntity> {
    private static final ResourceLocation GEO = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "geo/entity/remastered_sun_spirit.geo.json");
    private static final ResourceLocation ANIM = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "animations/entity/remastered_sun_spirit.animation.json");
    private static final ResourceLocation TEX_FIRE = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "textures/entity/remastered_sun_spirit.png");
    private static final ResourceLocation TEX_SUPERNOVA = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "textures/entity/remastered_sun_spirit_supernova.png");
    private static final ResourceLocation TEX_FROZEN = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "textures/entity/remastered_sun_spirit_frozen.png");

    @Override
    public ResourceLocation getModelResource(RemasteredSunSpiritEntity animatable) {
        return GEO;
    }

    @Override
    public ResourceLocation getTextureResource(RemasteredSunSpiritEntity animatable) {
        if (animatable.isStaggered()) {
            return TEX_FROZEN;
        }
        return animatable.getPhase() >= 2 ? TEX_SUPERNOVA : TEX_FIRE;
    }

    @Override
    public ResourceLocation getAnimationResource(RemasteredSunSpiritEntity animatable) {
        return ANIM;
    }
}

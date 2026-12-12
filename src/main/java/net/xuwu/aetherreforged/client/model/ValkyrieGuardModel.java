package net.xuwu.aetherreforged.client.model;

import net.minecraft.resources.ResourceLocation;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.entity.valkyrie.ValkyrieGuardEntity;
import software.bernie.geckolib.model.GeoModel;

public final class ValkyrieGuardModel extends GeoModel<ValkyrieGuardEntity> {
    private static final ResourceLocation GEO = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "geo/entity/valkyrie_guard.geo.json");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "textures/entity/valkyrie_guard.png");
    private static final ResourceLocation ANIMATIONS = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "animations/entity/valkyrie_guard.animation.json");

    @Override
    public ResourceLocation getModelResource(ValkyrieGuardEntity guard) {
        return GEO;
    }

    @Override
    public ResourceLocation getTextureResource(ValkyrieGuardEntity guard) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(ValkyrieGuardEntity guard) {
        return ANIMATIONS;
    }
}

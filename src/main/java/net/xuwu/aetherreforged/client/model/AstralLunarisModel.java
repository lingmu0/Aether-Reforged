package net.xuwu.aetherreforged.client.model;

import net.minecraft.resources.ResourceLocation;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.combat.BossAction;
import net.xuwu.aetherreforged.entity.lunar.AstralLunarisEntity;
import software.bernie.geckolib.model.GeoModel;

public class AstralLunarisModel extends GeoModel<AstralLunarisEntity> {
    private static final ResourceLocation GEO = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "geo/entity/astral_lunaris.geo.json");
    private static final ResourceLocation ANIM = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "animations/entity/astral_lunaris.animation.json");
    private static final ResourceLocation TEX_P1 = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "textures/entity/astral_lunaris.png");
    private static final ResourceLocation TEX_P2 = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "textures/entity/astral_lunaris_p2.png");

    @Override
    public ResourceLocation getModelResource(AstralLunarisEntity animatable) {
        return GEO;
    }

    @Override
    public ResourceLocation getTextureResource(AstralLunarisEntity animatable) {
        if (animatable.getPhase() >= 2) {
            if (animatable.getActiveActionStage() != BossAction.ActionStage.TRANSITION
                    // The controller holds its action clock at zero throughout a phase transition.
                    || animatable.getEclipseProgress() >= 0.42F) {
                return TEX_P2;
            }
        }
        return TEX_P1;
    }

    @Override
    public ResourceLocation getAnimationResource(AstralLunarisEntity animatable) {
        return ANIM;
    }
}

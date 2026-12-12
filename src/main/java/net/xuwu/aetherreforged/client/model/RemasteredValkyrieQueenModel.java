package net.xuwu.aetherreforged.client.model;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.entity.valkyrie.RemasteredValkyrieQueenEntity;
import software.bernie.geckolib.model.GeoModel;

public class RemasteredValkyrieQueenModel extends GeoModel<RemasteredValkyrieQueenEntity> {
    private static final ResourceLocation GEO = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "geo/entity/remastered_valkyrie_queen.geo.json");
    private static final ResourceLocation ANIM = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "animations/entity/remastered_valkyrie_queen.animation.json");
    private static final ResourceLocation TEX_NORMAL = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "textures/entity/remastered_valkyrie_queen.png");
    private static final ResourceLocation TEX_ASCENDED = ResourceLocation.fromNamespaceAndPath(
            AetherReforged.MOD_ID, "textures/entity/remastered_valkyrie_queen_ascended.png");

    @Override
    public void setCustomAnimations(RemasteredValkyrieQueenEntity queen, long instanceId,
                                    AnimationState<RemasteredValkyrieQueenEntity> state) {
        super.setCustomAnimations(queen, instanceId, state);
        if (!"aetherial_dive".equals(queen.getActiveActionId())) return;
        float tick = queen.getActiveActionTick() + state.getPartialTick();
        // The launch pose is authored at 30 degrees. Blend to the actual locked slope, then plant the tip.
        float weight = Mth.clamp(Math.min((tick - 18) / 8, (36 - tick) / 2), 0, 1);
        if (weight > 0) {
            float correction = (queen.getDivePitch() - 30) * Mth.DEG_TO_RAD * weight;
            getBone("lance").ifPresent(lance -> lance.setRotX(lance.getRotX() - correction));
        }
    }

    @Override
    public ResourceLocation getModelResource(RemasteredValkyrieQueenEntity animatable) {
        return GEO;
    }

    @Override
    public ResourceLocation getTextureResource(RemasteredValkyrieQueenEntity animatable) {
        return textureForPhase(animatable.getPhase());
    }

    public static ResourceLocation textureForPhase(int phase) {
        return phase >= 2 ? TEX_ASCENDED : TEX_NORMAL;
    }

    @Override
    public ResourceLocation getAnimationResource(RemasteredValkyrieQueenEntity animatable) {
        return ANIM;
    }
}

package net.xuwu.aetherreforged.client.model;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.entity.lunar.GuardianSkill;
import net.xuwu.aetherreforged.entity.lunar.StarGuardian;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/** Keep all three resources on the same rig when the renderer switches trial slots. */
public final class StarGuardianModel extends GeoModel<StarGuardian> {
    private record Rig(ResourceLocation geometry, ResourceLocation texture, ResourceLocation animation) {
        Rig(String name) {
            this(asset("geo/entity/" + name + ".geo.json"),
                    asset("textures/entity/" + name + ".png"),
                    asset("animations/entity/" + name + ".animation.json"));
        }

        private static ResourceLocation asset(String path) {
            return ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, path);
        }
    }

    private static final Rig SENTINEL = new Rig("star_sentinel");
    private static final Rig MAGE = new Rig("mirror_mage");
    private static final Rig BLADE = new Rig("star_blade");

    private static Rig rig(StarGuardian entity) {
        return entity.sentinel() ? SENTINEL : entity.mage() ? MAGE : BLADE;
    }

    @Override
    public void setCustomAnimations(StarGuardian entity, long instanceId, AnimationState<StarGuardian> state) {
        super.setCustomAnimations(entity, instanceId, state);
        EntityModelData data = state.getData(DataTickets.ENTITY_MODEL_DATA);
        if (data == null || !entity.isAlive()) return;

        // Fade out tracking as the body locks onto the telegraph. The clip controls the gaze during the hit.
        GuardianSkill skill = entity.skill();
        float age = entity.skillAge(state.getPartialTick());
        float tracking = skill == GuardianSkill.NONE ? 1 :
                1 - Mth.clamp(Math.min(age, skill.duration() - age) / 3, 0, 1);
        if (tracking <= 0) return;
        getBone("head").ifPresent(head -> {
            float yawLimit = entity.sentinel() ? 18 : 26;
            float yaw = Mth.clamp(data.netHeadYaw(), -yawLimit, yawLimit);
            float pitch = Mth.clamp(data.headPitch(), -12, 15);
            head.setRotY(head.getRotY() + yaw * Mth.DEG_TO_RAD * tracking);
            head.setRotX(head.getRotX() + pitch * Mth.DEG_TO_RAD * tracking);
        });
    }

    @Override public ResourceLocation getModelResource(StarGuardian entity) { return rig(entity).geometry(); }
    @Override public ResourceLocation getTextureResource(StarGuardian entity) { return rig(entity).texture(); }
    @Override public ResourceLocation getAnimationResource(StarGuardian entity) { return rig(entity).animation(); }
}

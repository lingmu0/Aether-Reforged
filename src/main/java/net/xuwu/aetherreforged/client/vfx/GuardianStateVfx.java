package net.xuwu.aetherreforged.client.vfx;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.entity.lunar.AstralPrismEntity;
import net.xuwu.aetherreforged.entity.lunar.StarGuardian;
import net.xuwu.aetherreforged.network.ModNetworking.TelegraphKind;
import org.joml.Matrix4f;

import static net.xuwu.aetherreforged.client.vfx.GuardianVoxels.*;

/** The guardians' small weapon lights and the destructible supply crystals share the skill palette. */
public final class GuardianStateVfx {
    private GuardianStateVfx() {}

    public static void idle(StarGuardian guard, Matrix4f base, float partial, Vec3 tip) {
        if (LunarShaderCompat.isRenderingShadowPass()) return;
        float t = guard.tickCount + partial;
        float cycle = (t + (guard.getId() & 31)) % 54;
        // A passing glint on metal. Only the mage has a continuously orbiting focus.
        if (!guard.mage() && cycle >= 16) return;
        LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_GUARD_VOXEL, t * .05F, 1, false,
                !LunarMirrorWaterRenderer.isRenderingMirror(), false, buf -> {
            var fx = new GuardianVoxels(buf, base);
            if (guard.mage()) {
                for (int i = 0; i < 3; i++) {
                    float a = t * .105F + i * Mth.TWO_PI / 3;
                    fx.cube(tip.add(.235 * Mth.cos(a), .085 * Mth.sin(a * 2), .235 * Mth.sin(a)),
                            .033, i == 0 ? MOON : VIOLET, .8F);
                }
            } else {
                float glow = Mth.sin(cycle * Mth.PI / 16);
                if (guard.sentinel()) {
                    fx.star(tip.add(0, .52, 0), .155 * glow, GOLD, .85F * glow);
                } else {
                    fx.star(tip, .135 * glow, CYAN, glow);
                }
            }
        });
    }

    /** The link terminates at the fixed crystal core. Each pair of orbiting stones is a third of its health. */
    public static void relay(AstralPrismEntity prism, Matrix4f base, float partial) {
        if (LunarShaderCompat.isRenderingShadowPass()) return;
        float t = prism.tickCount + partial;
        float hp = prism.getPrismHealthRatio();
        Vec3 core = new Vec3(0, 1.65, 0);
        LunarSpellShaders.drawImmediateEx(LunarSpellShaders.MODE_GUARD_VOXEL, t * .05F, 1, false,
                !LunarMirrorWaterRenderer.isRenderingMirror(), false, buf -> {
            var fx = new GuardianVoxels(buf, base);
            fx.halo(new Vec3(0, .075, 0), 1.12, .042, GOLD, .75F);
            var crystal = new GuardianVoxels(buf, new Matrix4f(base).rotateY(.034F * t));
            for (int i = -4; i <= 4; i++) {
                int step = Math.abs(i);
                double half = .59 - step * .115;
                int color = switch (step) {
                    case 0 -> GOLD;
                    case 1 -> 0x344782;
                    case 2 -> VIOLET;
                    case 3 -> CYAN;
                    default -> MOON;
                };
                crystal.box(core.add(0, i * .29, 0), half, .145, half, color, .95F);
            }
            for (int i = 0; i < 6; ++i) {
                float a = i * Mth.PI / 3 + t * .073F;
                Vec3 node = core.add(.94 * Mth.cos(a), .22 * Mth.sin(t * .15F + i), .94 * Mth.sin(a));
                boolean lit = hp * 3 > i % 3;
                fx.cube(node, lit ? .104 : .062, lit ? CYAN : 0x475283, .95F);
                if (lit) fx.box(node, .035, .16, .035, MOON, .9F);
            }
        });
    }

    // World effects outlive the casting entity, including immediate removal of a broken relay.
    static void burst(GuardianVoxels fx, Vec3 at, TelegraphKind kind, float radius, float age, int argb) {
        int color = argb & 0xffffff;
        float alpha = (argb >>> 24) / 255F * (1 - age * age);
        if (kind == TelegraphKind.GUARD_WAVE) {
            float r = radius * (1 - .87F * (1 - age) * (1 - age) * (1 - age));
            fx.halo(at, r, .09, color, alpha);
            fx.halo(at, r * .74, .046, MOON, alpha * .68F);
        } else {
            fx.star(at, Math.min(.83F, .21F * radius) * (1 - age), color, alpha);
            fx.sparks(at, age, radius * .63, Mth.clamp((int) (radius * 4), 6, 18), color);
        }
    }
}

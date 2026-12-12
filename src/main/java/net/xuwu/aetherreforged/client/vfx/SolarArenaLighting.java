package net.xuwu.aetherreforged.client.vfx;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;
import net.xuwu.aetherreforged.AetherReforged;
import net.xuwu.aetherreforged.mixin.client.LightTextureAccessor;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/** Destination light and fog for rendering through the aperture while the client still inhabits the source level. */
final class SolarArenaLighting implements AutoCloseable {
    private static final ResourceKey<DimensionType> SANCTUM_TYPE = ResourceKey.create(Registries.DIMENSION_TYPE,
            new ResourceLocation(AetherReforged.MOD_ID, "solar_sanctum"));

    private final DimensionType dimension;
    private final Biome biome;
    private final DynamicTexture lightmap = new DynamicTexture(16, 16, false);
    @Nullable
    private LightmapInputs previousInputs;

    SolarArenaLighting(DimensionType dimension, Biome biome) {
        this.dimension = dimension;
        this.biome = biome;
    }

    static DimensionType dimension(Minecraft mc) {
        return mc.level.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE).getHolderOrThrow(SANCTUM_TYPE).value();
    }

    static Biome biome(Minecraft mc) {
        return mc.level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.THE_VOID).value();
    }

    int lightmapId(Minecraft mc, float partialTick) {
        var player = mc.player;
        var effects = DimensionSpecialEffects.forType(dimension);
        float angle = dimension.timeOfDay(mc.level.getDayTime()) * Mth.TWO_PI;
        float skyDarken = Mth.clamp(Mth.cos(angle) * 2.0F + 0.2F, 0.0F, 1.0F) * 0.8F + 0.2F;
        float flicker = ((LightTextureAccessor) mc.gameRenderer.lightTexture()).aetherreforged$getBlockLightRedFlicker();
        var darkness = player.getEffect(MobEffects.DARKNESS);
        float darknessScale = mc.options.darknessEffectScale().get().floatValue();
        float darknessGamma = darkness == null ? 0.0F : darkness.getFactorData().map(f -> f.getFactor(player, partialTick)).orElse(0F) * darknessScale;
        float darknessSubtraction = Math.max(0.0F,
                Mth.cos((player.tickCount - partialTick) * Mth.PI * 0.025F) * 0.45F * darknessGamma) * darknessScale;
        float nightVision = player.hasEffect(MobEffects.NIGHT_VISION)
                ? GameRenderer.getNightVisionScale(player, partialTick)
                : player.hasEffect(MobEffects.CONDUIT_POWER) ? player.getWaterVision() : 0.0F;
        float gamma = mc.options.gamma().get().floatValue();
        float darkenWorld = mc.gameRenderer.getDarkenWorldAmount(partialTick);
        var inputs = new LightmapInputs(skyDarken, flicker, darknessGamma, darknessSubtraction, nightVision,
                gamma, darkenWorld, effects.forceBrightLightmap());
        if (!inputs.equals(previousInputs)) {
            writeLightmap(inputs);
            previousInputs = inputs;
        }
        return lightmap.getId();
    }

    // The 1.21.1 LightTexture color curve, supplied with the destination's fixed sky and ambient ramp.
    private void writeLightmap(LightmapInputs inputs) {
        NativeImage pixels = lightmap.getPixels();
        Vector3f color = new Vector3f();
        Vector3f gammaColor = new Vector3f();
        Vector3f neutral = new Vector3f(0.75F);
        Vector3f bright = new Vector3f(0.99F, 1.12F, 1.0F);
        Vector3f skyColor = new Vector3f(inputs.skyDarken, inputs.skyDarken, 1.0F).lerp(new Vector3f(1.0F), 0.35F);
        float skyFactor = inputs.skyDarken * 0.95F + 0.05F;
        for (int sky = 0; sky < 16; sky++) {
            float skyValue = LightTexture.getBrightness(dimension, sky) * skyFactor;
            for (int block = 0; block < 16; block++) {
                float value = LightTexture.getBrightness(dimension, block) * (inputs.flicker + 1.5F);
                color.set(value, value * ((value * 0.6F + 0.4F) * 0.6F + 0.4F),
                        value * (value * value * 0.6F + 0.4F));
                if (inputs.forceBright) {
                    color.lerp(bright, 0.25F);
                    clamp(color);
                } else {
                    color.add(skyColor.x * skyValue, skyColor.y * skyValue, skyColor.z * skyValue);
                    color.lerp(neutral, 0.04F);
                    color.mul(1.0F - 0.3F * inputs.darkenWorld, 1.0F - 0.4F * inputs.darkenWorld,
                            1.0F - 0.4F * inputs.darkenWorld);
                }
                if (inputs.nightVision > 0.0F) {
                    float max = Math.max(color.x, Math.max(color.y, color.z));
                    if (max > 0.0F && max < 1.0F) color.mul(Mth.lerp(inputs.nightVision, 1.0F, 1.0F / max));
                }
                if (!inputs.forceBright) {
                    color.sub(inputs.darknessSubtraction, inputs.darknessSubtraction, inputs.darknessSubtraction);
                    clamp(color);
                }
                float gamma = Math.max(0.0F, inputs.gamma - inputs.darknessGamma);
                color.lerp(gammaColor.set(gammaCurve(color.x), gammaCurve(color.y), gammaCurve(color.z)), gamma);
                color.lerp(neutral, 0.04F);
                clamp(color);
                pixels.setPixelRGBA(block, sky, 0xFF000000 | (int) (color.z * 255.0F) << 16
                        | (int) (color.y * 255.0F) << 8 | (int) (color.x * 255.0F));
            }
        }
        lightmap.upload();
        // NativeImage.upload resets the filter. Vanilla LightTexture likewise restores linear sampling.
        lightmap.setFilter(true, false);
    }

    private static void clamp(Vector3f color) {
        color.set(Mth.clamp(color.x, 0.0F, 1.0F), Mth.clamp(color.y, 0.0F, 1.0F), Mth.clamp(color.z, 0.0F, 1.0F));
    }

    private static float gammaCurve(float component) {
        float inverse = 1.0F - component;
        return 1.0F - inverse * inverse * inverse * inverse;
    }

    Fog fog(Minecraft mc, Camera camera, Vec3 arenaCamera, float partialTick) {
        var effects = DimensionSpecialEffects.forType(dimension);
        int renderDistance = mc.options.getEffectiveRenderDistance();
        float angle = dimension.timeOfDay(mc.level.getDayTime());
        float daylight = Mth.clamp(Mth.cos(angle * Mth.TWO_PI) * 2.0F + 0.5F, 0.0F, 1.0F);
        // A flat, single-biome dimension has the same color at every Gaussian sampler tap.
        Vec3 fog = effects.getBrightnessDependentFogColor(Vec3.fromRGB24(biome.getFogColor()), daylight);
        float[] sunrise = renderDistance >= 4 ? effects.getSunriseColor(angle, partialTick) : null;
        if (sunrise != null) {
            float sunSide = Mth.sin(angle * Mth.TWO_PI) > 0.0F ? -1.0F : 1.0F;
            float sunWeight = Math.max(0.0F, camera.getLookVector().x * sunSide) * sunrise[3];
            fog = fog.lerp(new Vec3(sunrise[0], sunrise[1], sunrise[2]), sunWeight);
        }
        float skyWeight = 1.0F - (float) Math.pow(0.25F + 0.75F * renderDistance / 32.0F, 0.25);
        fog = fog.lerp(Vec3.fromRGB24(biome.getSkyColor()).scale(daylight), skyWeight);
        float distance = Math.max(32.0F, mc.gameRenderer.getRenderDistance());
        float start = distance - Mth.clamp(distance / 10.0F, 4.0F, 64.0F);
        float end = distance;
        FogShape shape = FogShape.CYLINDER;
        var darkness = mc.player.getEffect(MobEffects.DARKNESS);
        var blindness = mc.player.getEffect(MobEffects.BLINDNESS);
        if (blindness != null) {
            float visibility = blindness.endsWithin(19) ? 1.0F - blindness.getDuration() / 20.0F : 0.0F;
            fog = fog.scale(visibility * visibility);
            end = blindness.isInfiniteDuration() ? 5.0F : Mth.lerp(Math.min(1.0F, blindness.getDuration() / 20.0F), distance, 5.0F);
            start = end * 0.25F;
            shape = FogShape.SPHERE;
        } else if (darkness != null) {
            float dark = darkness.getFactorData().map(f -> f.getFactor(mc.player, partialTick)).orElse(0F);
            fog = fog.scale((1.0F - dark) * (1.0F - dark));
            end = Mth.lerp(dark, distance, 15.0F);
            start = end * 0.75F;
            shape = FogShape.SPHERE;
        } else if (effects.isFoggyAt(Mth.floor(arenaCamera.x), Mth.floor(arenaCamera.y))
                || mc.gui.getBossOverlay().shouldCreateWorldFog()) {
            start = distance * 0.05F;
            end = Math.min(distance, 192.0F) * 0.5F;
            shape = FogShape.SPHERE;
        }
        float darken = mc.gameRenderer.getDarkenWorldAmount(partialTick);
        fog = fog.multiply(1.0F - darken * 0.3F, 1.0F - darken * 0.4F, 1.0F - darken * 0.4F);
        if (darkness == null && mc.player.hasEffect(MobEffects.NIGHT_VISION) && fog.x > 0 && fog.y > 0 && fog.z > 0) {
            double max = Math.max(fog.x, Math.max(fog.y, fog.z));
            fog = fog.scale(Mth.lerp(GameRenderer.getNightVisionScale(mc.player, partialTick), 1.0, 1.0 / max));
        }
        return new Fog((float) fog.x, (float) fog.y, (float) fog.z, start, end, shape);
    }

    @Override
    public void close() {
        lightmap.close();
    }

    record Fog(float red, float green, float blue, float start, float end, FogShape shape) {
        void apply() {
            RenderSystem.setShaderFogColor(red, green, blue);
            RenderSystem.setShaderFogStart(start);
            RenderSystem.setShaderFogEnd(end);
            RenderSystem.setShaderFogShape(shape);
        }
    }

    private record LightmapInputs(float skyDarken, float flicker, float darknessGamma, float darknessSubtraction,
                                  float nightVision, float gamma, float darkenWorld, boolean forceBright) {}
}

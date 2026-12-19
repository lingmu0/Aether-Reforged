package net.xuwu.aetherreforged.client.vfx;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.PackSource;
import net.xuwu.aetherreforged.AetherReforged;

import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;

/** Some reloaders hand RegisterShadersEvent a partial cache instead of the whole resource stack. */
final class SolarPreviewResources implements ResourceProvider {
    static final ResourceLocation SHADER = ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "solar_preview");
    static final ResourceLocation APERTURE = ResourceLocation.fromNamespaceAndPath(AetherReforged.MOD_ID, "solar_aperture");
    private static final Set<String> FILES = Set.of("shaders/core/solar_aperture.json",
            "shaders/core/excalibur_light.json", "shaders/core/excalibur_light.vsh", "shaders/core/excalibur_light.fsh",
            "shaders/core/solar_aperture.vsh", "shaders/core/solar_aperture.fsh", "shaders/core/solar_preview.json",
            "shaders/core/solar_preview.vsh", "shaders/core/solar_preview.fsh",
            "shaders/core/lunar_mirror_water.json", "shaders/core/lunar_mirror_water.vsh", "shaders/core/lunar_mirror_water.fsh",
            "shaders/core/lunar_spell_energy.json", "shaders/core/lunar_spell_energy.vsh", "shaders/core/lunar_spell_energy.fsh",
            "shaders/core/lunar_arena_barrier.json", "shaders/core/lunar_arena_barrier.vsh", "shaders/core/lunar_arena_barrier.fsh");
    private final ResourceProvider primary;
    private final PathPackResources bundled;
    private int recovered;

    SolarPreviewResources(ResourceProvider primary, Path modRoot) {
        this.primary = primary;
        bundled = new PathPackResources(new PackLocationInfo(AetherReforged.MOD_ID,
                Component.literal("Aether Reforged"), PackSource.BUILT_IN, Optional.empty()), modRoot);
    }

    @Override
    public Optional<Resource> getResource(ResourceLocation id) {
        var resource = primary.getResource(id);
        if (resource.isPresent() || !SHADER.getNamespace().equals(id.getNamespace())
                || !FILES.contains(id.getPath())) return resource;
        var stream = bundled.getResource(PackType.CLIENT_RESOURCES, id);
        if (stream == null) return Optional.empty();
        recovered++;
        return Optional.of(new Resource(bundled, stream));
    }

    int recovered() {
        return recovered;
    }
}

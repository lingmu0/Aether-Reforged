package net.xuwu.aetherreforged.client.vfx;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;

import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public final class SolarPreviewResourcesTest {
    public static void verify() throws Exception {
        try (var jar = FileSystems.newFileSystem(Path.of(System.getProperty("reforged.testJar")), Map.of())) {
            var missing = ResourceProvider.fromMap(Map.of());
            var fallback = new SolarPreviewResources(missing, jar.getPath("/"));
            var shaders = List.of("solar_preview", "solar_aperture", "excalibur_light", "daylight_dome",
                    "lunar_mirror_water", "lunar_spell_energy", "lunar_arena_barrier");
            for (String name : shaders) {
                for (String ext : List.of("json", "vsh", "fsh")) {
                    String path = "shaders/core/" + name + "." + ext;
                    var id = ResourceLocation.fromNamespaceAndPath("aether_reforged", path);
                    var resource = fallback.getResourceOrThrow(id);
                    try (var in = resource.open()) {
                        if (!java.util.Arrays.equals(in.readAllBytes(),
                                Files.readAllBytes(Path.of("src/main/resources/assets/aether_reforged", path))))
                            throw new AssertionError("Wrong shader bytes for " + id);
                    }
                    var supplied = new SolarPreviewResources(ResourceProvider.fromMap(Map.of(id, resource)), jar.getPath("/"));
                    if (supplied.getResourceOrThrow(id) != resource || supplied.recovered() != 0)
                        throw new AssertionError("Resource pack priority lost");
                    if (fallback.getResource(ResourceLocation.fromNamespaceAndPath("minecraft", path)).isPresent())
                        throw new AssertionError("Unexpected namespace");
                }
            }
            if (fallback.recovered() != shaders.size() * 3) throw new AssertionError("Incomplete packaged shader");
        }
    }
}

package net.xuwu.aetherreforged.compat;

import net.minecraftforge.fml.loading.FMLLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** Decide before Mixin prepares field injections into overwritten terrain methods. */
public final class SolarRendererPlugin implements IMixinConfigPlugin {
    private boolean replacement;

    @Override
    public void onLoad(String mixinPackage) {
        var mods = FMLLoader.getLoadingModList();
        configure(id -> mods != null && mods.getModFileById(id) != null);
    }

    public void configure(Predicate<String> loaded) {
        replacement = loaded.test("embeddium") || loaded.test("sodium") || loaded.test("rubidium");
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!replacement) return true;
        // Keep compilation and draw-list interception paired. Without either hook,
        // SolarPortalRenderer waits for three complete frames from the active renderer.
        return switch (mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1)) {
            case "LevelRendererMixin", "LevelRendererAccessor", "ViewAreaAccessor",
                    "RenderChunkMixin", "ChunkRenderDispatcherAccessor", "RenderChunkInfoAccessor" -> false;
            default -> true;
        };
    }

    @Override public String getRefMapperConfig() { return null; }
    @Override public List<String> getMixins() { return null; }
    @Override public void acceptTargets(Set<String> mine, Set<String> others) {}
    @Override public void preApply(String target, ClassNode node, String name, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String name, IMixinInfo info) {}
}

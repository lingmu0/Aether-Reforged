package net.xuwu.aetherreforged.compat;

import net.neoforged.fml.loading.FMLLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** Decide before Mixin prepares field injections into overwritten terrain methods. */
public final class SolarRendererPlugin implements IMixinConfigPlugin {
    private boolean replacement;
    private boolean curios;

    @Override
    public void onLoad(String mixinPackage) {
        var mods = FMLLoader.getLoadingModList();
        configure(id -> mods != null && mods.getModFileById(id) != null);
    }

    public void configure(Predicate<String> loaded) {
        curios = loaded.test("curios");
        replacement = loaded.test("embeddium") || loaded.test("sodium") || loaded.test("rubidium");
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String name = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
        // Startup settings are read later. Never prepare optional bridge hooks without Curios.
        return switch (name) {
            case "AetherEquipmentUtilMixin", "AetherPhoenixArmorMixin", "AetherMixinHooksCuriosMixin",
                    "AccessoriesBreakStackMixin", "AccessoriesSlotReferenceMixin", "AccessoriesEventHandlerMixin",
                    "AetherGuiHooksMixin", "AccessoriesClientMixin" -> curios;
            // Keep compilation and draw-list interception paired.
            case "LevelRendererMixin", "LevelRendererAccessor", "ViewAreaAccessor",
                    "RenderSectionMixin", "SectionRenderDispatcherAccessor" -> !replacement;
            default -> true;
        };
    }

    @Override public String getRefMapperConfig() { return null; }
    @Override public List<String> getMixins() { return null; }
    @Override public void acceptTargets(Set<String> mine, Set<String> others) {}
    @Override public void preApply(String target, ClassNode node, String name, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String name, IMixinInfo info) {}
}

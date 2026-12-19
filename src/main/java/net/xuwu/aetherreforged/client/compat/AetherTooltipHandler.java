package net.xuwu.aetherreforged.client.compat;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Adds clear, detailed effect descriptions to Aether and Aether: Reforged equipment, tools,
 * armor sets, Curios accessories, and special consumables.
 */
public final class AetherTooltipHandler {
    public record Line(String key, ChatFormatting color) {}

    private static final Map<ResourceLocation, List<Line>> TOOLTIPS = buildTooltips();

    private AetherTooltipHandler() {}

    public static Map<ResourceLocation, List<Line>> registeredTooltips() {
        return TOOLTIPS;
    }

    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) {
            return;
        }
        if (id.equals(aether("book_of_lore"))) {
            boolean patchouliLoaded = ModList.get().isLoaded("patchouli");
            event.getToolTip().add(Component.translatable(
                    patchouliLoaded
                            ? "tooltip.aether_reforged.book_of_lore.patchouli"
                            : "tooltip.aether_reforged.book_of_lore.fallback"
            ).withStyle(ChatFormatting.AQUA));
            return;
        }
        List<Line> lines = TOOLTIPS.get(id);
        if (lines == null || lines.isEmpty()) {
            return;
        }
        List<Component> tip = event.getToolTip();
        for (Line line : lines) {
            tip.add(Component.translatable(line.key()).withStyle(line.color()));
        }
    }

    private static ResourceLocation aether(String path) {
        return ResourceLocation.fromNamespaceAndPath("aether", path);
    }

    private static ResourceLocation reforged(String path) {
        return ResourceLocation.fromNamespaceAndPath("aether_reforged", path);
    }

    private static List<Line> effect(String key) {
        return List.of(new Line("tooltip.aether_reforged." + key, ChatFormatting.AQUA));
    }

    private static List<Line> effect2(String key1, String key2, ChatFormatting secondColor) {
        return List.of(
                new Line("tooltip.aether_reforged." + key1, ChatFormatting.AQUA),
                new Line("tooltip.aether_reforged." + key2, secondColor)
        );
    }

    private static void putSet(Map<ResourceLocation, List<Line>> map, String prefix, List<Line> lines) {
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            map.put(aether(prefix + "_" + piece), lines);
        }
    }

    private static void putTools(Map<ResourceLocation, List<Line>> map, String prefix, List<Line> lines) {
        for (String tool : List.of("pickaxe", "axe", "shovel", "hoe")) {
            map.put(aether(prefix + "_" + tool), lines);
        }
    }

    private static Map<ResourceLocation, List<Line>> buildTooltips() {
        Map<ResourceLocation, List<Line>> m = new LinkedHashMap<>();

        // --- Curios Accessories ---
        m.put(aether("regeneration_stone"), effect2("regeneration_stone.1", "regeneration_stone.2", ChatFormatting.GRAY));
        m.put(aether("iron_bubble"), effect("iron_bubble"));
        m.put(aether("golden_feather"), effect2("slow_fall", "walk_powder_snow", ChatFormatting.GRAY));
        m.put(aether("shield_of_repulsion"), effect2("shield_of_repulsion.1", "shield_of_repulsion.2", ChatFormatting.GRAY));
        m.put(aether("valkyrie_cape"), effect2("slow_fall", "walk_powder_snow", ChatFormatting.GRAY));
        m.put(aether("agility_cape"), effect("agility_cape"));
        m.put(aether("invisibility_cloak"), effect2("invisibility_cloak.1", "invisibility_cloak.2", ChatFormatting.GRAY));
        m.put(aether("swet_cape"), effect("swet_cape"));

        List<Line> iceAccessory = effect2("ice_accessory.1", "ice_accessory.2", ChatFormatting.GRAY);
        m.put(aether("ice_ring"), iceAccessory);
        m.put(aether("ice_pendant"), iceAccessory);

        List<Line> zaniteAccessory = effect2("zanite_accessory.1", "zanite_accessory.2", ChatFormatting.GRAY);
        m.put(aether("zanite_ring"), zaniteAccessory);
        m.put(aether("zanite_pendant"), zaniteAccessory);

        List<Line> goldenPiglin = effect("golden_piglin_neutral");
        m.put(aether("golden_ring"), goldenPiglin);
        m.put(aether("golden_pendant"), goldenPiglin);
        m.put(aether("golden_gloves"), effect2("gloves_punch", "golden_piglin_neutral", ChatFormatting.GOLD));

        m.put(aether("zanite_gloves"), effect("zanite_gloves"));
        m.put(aether("gravitite_gloves"), effect2("gloves_punch", "set_gravitite", ChatFormatting.GOLD));
        m.put(aether("valkyrie_gloves"), effect2("gloves_punch", "set_valkyrie", ChatFormatting.GOLD));
        m.put(aether("neptune_gloves"), effect2("gloves_punch", "set_neptune", ChatFormatting.GOLD));
        m.put(aether("phoenix_gloves"), effect2("set_phoenix.1", "set_phoenix.2", ChatFormatting.GRAY));
        m.put(aether("obsidian_gloves"), effect2("gloves_punch", "set_obsidian", ChatFormatting.GOLD));
        m.put(aether("netherite_gloves"), effect2("gloves_punch", "netherite_fireproof", ChatFormatting.GRAY));

        // --- Armor Sets ---
        putSet(m, "zanite", effect("armor_zanite"));
        putSet(m, "gravitite", effect("set_gravitite"));
        putSet(m, "valkyrie", effect("set_valkyrie"));
        putSet(m, "neptune", effect("set_neptune"));
        putSet(m, "phoenix", effect2("set_phoenix.1", "set_phoenix.2", ChatFormatting.GRAY));
        putSet(m, "obsidian", effect("set_obsidian"));
        m.put(aether("sentry_boots"), effect("sentry_boots"));

        // --- Tools & Material Swords ---
        m.put(aether("skyroot_sword"), effect("skyroot_sword"));
        putTools(m, "skyroot", effect("skyroot_tool"));

        m.put(aether("holystone_sword"), effect("holystone_sword"));
        putTools(m, "holystone", effect("holystone_tool"));

        m.put(aether("zanite_sword"), effect("zanite_sword"));
        putTools(m, "zanite", effect("zanite_tool"));

        m.put(aether("gravitite_sword"), effect("gravitite_sword"));
        putTools(m, "gravitite", effect("gravitite_tool"));

        List<Line> valkyrieReach = effect("valkyrie_reach");
        m.put(aether("valkyrie_lance"), valkyrieReach);
        putTools(m, "valkyrie", valkyrieReach);

        // --- Dungeon Loot Weapons & Utility ---
        m.put(aether("holy_sword"), effect("holy_sword"));
        m.put(aether("flaming_sword"), effect("flaming_sword"));
        m.put(aether("lightning_sword"), effect("lightning_sword"));
        m.put(aether("vampire_blade"), effect("vampire_blade"));
        m.put(aether("pig_slayer"), effect("pig_slayer"));
        m.put(aether("candy_cane_sword"), effect("candy_cane_sword"));
        m.put(aether("hammer_of_kingbdogz"), effect("hammer_of_kingbdogz"));
        m.put(aether("phoenix_bow"), effect("phoenix_bow"));
        m.put(aether("lightning_knife"), effect("lightning_knife"));
        m.put(aether("cloud_staff"), effect2("cloud_staff.1", "cloud_staff.2", ChatFormatting.GRAY));
        m.put(aether("nature_staff"), effect("nature_staff"));
        m.put(aether("golden_dart_shooter"), effect("dart_shooter"));
        m.put(aether("poison_dart_shooter"), effect("poison_dart_shooter"));
        m.put(aether("enchanted_dart_shooter"), effect("enchanted_dart_shooter"));
        m.put(aether("poison_dart"), effect("poison_dart"));
        m.put(aether("enchanted_dart"), effect("enchanted_dart"));

        // --- Special Consumables & Aether: Reforged Items ---
        m.put(aether("life_shard"), effect("life_shard"));
        m.put(aether("healing_stone"), effect("healing_stone"));
        m.put(aether("white_apple"), effect("white_apple"));
        m.put(aether("cold_parachute"), effect("cold_parachute"));
        m.put(aether("golden_parachute"), effect("golden_parachute"));

        m.put(reforged("rematch_token"), effect2("rematch_token.1", "rematch_token.2", ChatFormatting.GRAY));
        m.put(reforged("seraph_whistle"), effect2("seraph_whistle.1", "seraph_whistle.2", ChatFormatting.GRAY));
        m.put(reforged("bronze_core_shard"), effect("bronze_core_shard"));
        m.put(reforged("valkyrie_plume"), effect("valkyrie_plume"));
        m.put(reforged("solar_ember"), effect("solar_ember"));
        m.put(reforged("diamond_dungeon_key"), effect("diamond_dungeon_key"));
        m.put(reforged("astral_diamond_shard"), effect("astral_diamond_shard"));

        return Collections.unmodifiableMap(m);
    }
}

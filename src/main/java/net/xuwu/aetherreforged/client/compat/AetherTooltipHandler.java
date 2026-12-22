package net.xuwu.aetherreforged.client.compat;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.MutableComponent;
import net.xuwu.aetherreforged.client.DashClient;
import java.util.regex.Pattern;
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
    private static final int GOLD = 0xFFCF78, LILAC = 0xCBB0FF, MINT = 0x88E6C4;
    private static final int SILVER = 0xBBCEEB, COPPER = 0xF5AD83, ICE = 0x82D7FA;
    private static final int BODY = 0xE1E5ED, NOTE = 0xABB5CA, DIVIDER = 0x737F99;
    private static final Pattern DETAILS = Pattern.compile("[+-]?[0-9]+(?:[./][0-9]+)?[%％]?|「[^」]+」");

    public record Line(String key, int accent) {}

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
            event.getToolTip().add(format(new Line(
                    patchouliLoaded
                            ? "tooltip.aether_reforged.book_of_lore.patchouli"
                            : "tooltip.aether_reforged.book_of_lore.fallback", LILAC)));
            return;
        }
        List<Line> lines = TOOLTIPS.get(id);
        if (lines == null || lines.isEmpty()) {
            return;
        }
        List<Component> tip = event.getToolTip();
        for (Line line : lines) {
            tip.add(format(line));
        }
        if (id.getNamespace().equals("aether_reforged") && id.getPath().equals("dawnwing_charm")) {
            var key = ink("[", DIVIDER).append(DashClient.DASH.getTranslatedKeyMessage().copy()
                    .withStyle(style -> style.withColor(MINT))).append(ink("]", DIVIDER));
            tip.add(Component.translatable("tooltip.aether_reforged.dash_key", key)
                    .withStyle(style -> style.withColor(GOLD)));
        }
    }

    private static MutableComponent ink(String text, int color) {
        return Component.literal(text).withStyle(style -> style.withColor(color));
    }

    // These translations are static text. Preserve literal percentages and accept either locale's separator.
    private static Component format(Line line) {
        String text = Language.getInstance().getOrDefault(line.key()).strip();
        if (text.startsWith("▸")) text = text.substring(1).stripLeading();
        int split = text.indexOf('：');
        if (split < 0) split = text.indexOf(':');
        int accent = line.accent();
        int body = accent == NOTE ? NOTE : BODY;
        var out = ink(accent == NOTE ? "  · " : "◆ ", accent);
        if (split > 0) {
            out.append(ink(text.substring(0, split), accent)).append(ink("  |  ", DIVIDER));
            text = text.substring(split + 1).stripLeading();
        }
        var details = DETAILS.matcher(text);
        int start = 0;
        while (details.find()) {
            if (start < details.start()) out.append(ink(text.substring(start, details.start()), body));
            out.append(ink(details.group(), details.group().startsWith("「") ? LILAC : MINT));
            start = details.end();
        }
        if (start < text.length()) out.append(ink(text.substring(start), body));
        return out;
    }

    private static ResourceLocation aether(String path) {
        return ResourceLocation.fromNamespaceAndPath("aether", path);
    }

    private static ResourceLocation reforged(String path) {
        return ResourceLocation.fromNamespaceAndPath("aether_reforged", path);
    }

    private static int accent(String key) {
        if (key.startsWith("set_")) return LILAC;
        return switch (key) {
            case "bronze_core_shard" -> COPPER;
            case "valkyrie_plume", "seraph_whistle.1" -> SILVER;
            case "astral_diamond_shard", "diamond_dungeon_key" -> ICE;
            case "life_shard", "healing_stone", "white_apple" -> MINT;
            default -> GOLD;
        };
    }

    private static List<Line> effect(String key) {
        return List.of(new Line("tooltip.aether_reforged." + key, accent(key)));
    }

    private static List<Line> effect2(String key1, String key2, int secondColor) {
        return List.of(
                new Line("tooltip.aether_reforged." + key1, accent(key1)),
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
        m.put(aether("regeneration_stone"), effect2("regeneration_stone.1", "regeneration_stone.2", NOTE));
        m.put(aether("iron_bubble"), effect("iron_bubble"));
        m.put(aether("golden_feather"), effect2("slow_fall", "walk_powder_snow", NOTE));
        m.put(aether("shield_of_repulsion"), effect2("shield_of_repulsion.1", "shield_of_repulsion.2", NOTE));
        m.put(aether("valkyrie_cape"), effect2("slow_fall", "walk_powder_snow", NOTE));
        m.put(aether("agility_cape"), effect("agility_cape"));
        m.put(aether("invisibility_cloak"), effect2("invisibility_cloak.1", "invisibility_cloak.2", NOTE));
        m.put(aether("swet_cape"), effect("swet_cape"));

        List<Line> iceAccessory = effect2("ice_accessory.1", "ice_accessory.2", NOTE);
        m.put(aether("ice_ring"), iceAccessory);
        m.put(aether("ice_pendant"), iceAccessory);

        List<Line> zaniteAccessory = effect2("zanite_accessory.1", "zanite_accessory.2", NOTE);
        m.put(aether("zanite_ring"), zaniteAccessory);
        m.put(aether("zanite_pendant"), zaniteAccessory);

        List<Line> goldenPiglin = effect("golden_piglin_neutral");
        m.put(aether("golden_ring"), goldenPiglin);
        m.put(aether("golden_pendant"), goldenPiglin);
        m.put(aether("golden_gloves"), effect2("gloves_punch", "golden_piglin_neutral", GOLD));

        m.put(aether("zanite_gloves"), effect("zanite_gloves"));
        m.put(aether("gravitite_gloves"), effect2("gloves_punch", "set_gravitite", GOLD));
        m.put(aether("valkyrie_gloves"), effect2("gloves_punch", "set_valkyrie", GOLD));
        m.put(aether("neptune_gloves"), effect2("gloves_punch", "set_neptune", GOLD));
        m.put(aether("phoenix_gloves"), effect2("set_phoenix.1", "set_phoenix.2", NOTE));
        m.put(aether("obsidian_gloves"), effect2("gloves_punch", "set_obsidian", GOLD));
        m.put(aether("netherite_gloves"), effect2("gloves_punch", "netherite_fireproof", NOTE));

        // --- Armor Sets ---
        putSet(m, "zanite", effect("armor_zanite"));
        putSet(m, "gravitite", effect("set_gravitite"));
        putSet(m, "valkyrie", effect("set_valkyrie"));
        putSet(m, "neptune", effect("set_neptune"));
        putSet(m, "phoenix", effect2("set_phoenix.1", "set_phoenix.2", NOTE));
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
        m.put(aether("cloud_staff"), effect2("cloud_staff.1", "cloud_staff.2", NOTE));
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

        m.put(reforged("rematch_token"), List.of(
                new Line("tooltip.aether_reforged.rematch_token.1", SILVER),
                new Line("tooltip.aether_reforged.rematch_token.2", GOLD),
                new Line("tooltip.aether_reforged.rematch_token.3", ICE),
                new Line("tooltip.aether_reforged.rematch_cost", NOTE)));
        m.put(reforged("dawnwing_charm"), effect2("dawnwing_charm", "dawnwing_air", NOTE));
        m.put(reforged("seraph_whistle"), effect2("seraph_whistle.1", "seraph_whistle.2", NOTE));
        m.put(reforged("bronze_core_shard"), effect("bronze_core_shard"));
        m.put(reforged("valkyrie_plume"), effect("valkyrie_plume"));
        m.put(reforged("solar_ember"), effect("solar_ember"));
        m.put(reforged("diamond_dungeon_key"), effect("diamond_dungeon_key"));
        m.put(reforged("astral_diamond_shard"), effect("astral_diamond_shard"));

        return Collections.unmodifiableMap(m);
    }
}

package net.xuwu.aetherreforged.combat;

import net.minecraft.world.entity.EquipmentSlot;
import java.util.HashMap;
import java.util.Map;

/** Bonuses on top of Aether's own attributes. Wear scaling, enchantments and abilities stay intact. */
public final class AetherGear {
    private AetherGear() {}

    // Damage per fully charged hit, not DPS. The Slider already multiplies direct pickaxe hits by 1.5.
    public static double attackBonus(String item) {
        return switch (item) {
            case "holystone_pickaxe" -> 1;
            case "zanite_pickaxe" -> 2.5;
            case "zanite_sword" -> 2;
            case "zanite_axe" -> 1.5;
            case "gravitite_sword" -> 2.5;
            case "gravitite_pickaxe", "gravitite_axe" -> 3;
            // Bronze rewards. The long lance swings slower than a sword.
            case "flaming_sword" -> 3.5;
            case "hammer_of_kingbdogz" -> 4;
            case "valkyrie_lance" -> 4.5;
            // Silver rewards. Lightning already deals splash damage.
            case "lightning_sword" -> 5;
            case "holy_sword", "valkyrie_pickaxe" -> 6;
            case "valkyrie_axe" -> 7;
            // Gold rewards, before the Diamond Dungeon.
            case "pig_slayer", "vampire_blade" -> 8;
            default -> 0;
        };
    }

    public static double gloveBonus(String item) {
        return switch (item) {
            case "gravitite_gloves" -> 0.25;
            case "neptune_gloves" -> 0.75;
            case "valkyrie_gloves" -> 0.5;
            case "phoenix_gloves", "obsidian_gloves" -> 1;
            default -> 0;
        };
    }

    public record ArmorBonus(EquipmentSlot slot, int armor, int toughness, int health) {}

    // Individual pieces also work in mixed sets. Slot order is head, chest, legs, feet.
    private static final Map<String, ArmorBonus> ARMOR = armorBonuses();

    private static Map<String, ArmorBonus> armorBonuses() {
        var bonuses = new HashMap<String, ArmorBonus>();
        set(bonuses, "zanite",    new int[]{0,1,1,0}, new int[]{0,1,1,0}, new int[]{0,1,1,0});
        set(bonuses, "gravitite", new int[]{0,0,0,0}, new int[]{0,0,0,0}, new int[]{1,1,1,1});
        set(bonuses, "neptune",   new int[]{1,2,1,1}, new int[]{1,1,1,1}, new int[]{1,2,2,1});
        set(bonuses, "valkyrie",  new int[]{0,1,1,0}, new int[]{0,1,1,0}, new int[]{2,2,2,2});
        set(bonuses, "phoenix",   new int[]{1,1,1,0}, new int[]{1,1,1,1}, new int[]{3,3,3,3});
        set(bonuses, "obsidian",  new int[]{1,1,1,1}, new int[]{0,1,1,0}, new int[]{2,3,3,2});
        bonuses.put("sentry_boots", new ArmorBonus(EquipmentSlot.FEET, 2, 2, 2));
        return Map.copyOf(bonuses);
    }

    private static void set(Map<String, ArmorBonus> map, String material, int[] armor, int[] toughness, int[] health) {
        String[] pieces = {"helmet", "chestplate", "leggings", "boots"};
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < pieces.length; i++) {
            map.put(material + "_" + pieces[i], new ArmorBonus(slots[i], armor[i], toughness[i], health[i]));
        }
    }

    public static ArmorBonus armor(String item) {
        return ARMOR.get(item);
    }
}

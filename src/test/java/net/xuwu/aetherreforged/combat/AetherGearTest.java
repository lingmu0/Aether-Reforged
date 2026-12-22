package net.xuwu.aetherreforged.combat;

import net.minecraft.world.entity.EquipmentSlot;
import java.util.HashSet;
import java.util.List;

public final class AetherGearTest {
    private AetherGearTest() {}

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void set(String material, int armor, int toughness, int health) {
        var slots = new HashSet<EquipmentSlot>();
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            var bonus = AetherGear.armor(material + "_" + piece);
            check(bonus != null && slots.add(bonus.slot()), "Missing or duplicate slot on " + material + " " + piece);
            armor -= bonus.armor();
            toughness -= bonus.toughness();
            health -= bonus.health();
        }
        check(armor == 0 && toughness == 0 && health == 0, "Wrong four-piece totals for " + material);
    }

    // Vanilla armor formula for a full-strength, unenchanted regular hit. Exclude crits, phases and shield time.
    private static int hits(double hp, double armor, double toughness, double damage) {
        double points = Math.min(20, Math.max(armor * 0.2, armor - damage / (2 + toughness / 4)));
        return (int) Math.ceil(hp / (damage * (1 - points / 25)));
    }

    public static void verify() {
        set("zanite", 2, 2, 2);
        set("gravitite", 0, 0, 4);
        set("neptune", 5, 4, 6);
        set("valkyrie", 2, 2, 8);
        set("phoenix", 3, 4, 12);
        set("obsidian", 4, 2, 10);
        check(AetherGear.armor("sentry_boots").slot() == EquipmentSlot.FEET, "Boots in wrong slot");
        check(AetherGear.armor("diamond_chestplate") == null && AetherGear.attackBonus("skyroot_sword") == 0
                && AetherGear.gloveBonus("iron_gloves") == 0, "Unrelated equipment changed");
        double zanite = 6 + AetherGear.attackBonus("zanite_sword");
        double gravitite = 7 + AetherGear.attackBonus("gravitite_sword");
        double bronze = 7 + AetherGear.attackBonus("flaming_sword");
        double silver = 7 + AetherGear.attackBonus("holy_sword");
        double gold = 7 + AetherGear.attackBonus("vampire_blade");
        check(zanite < gravitite && gravitite < bronze && bronze < silver && silver < gold, "Broken sword progression");
        double pick = (4 + AetherGear.attackBonus("zanite_pickaxe")) * 1.5;
        check(pick > zanite && pick < (5 + AetherGear.attackBonus("gravitite_pickaxe")) * 1.5, "Slider pickaxe curve");
        check(silver * 9 < 130, "Normal sword hits should not saturate solar shield damage");
        int slider = hits(420, 6, 0, pick), queen = hits(560, 10, 0, bronze);
        int sun = hits(800, 8, 0, silver) + hits(1000, 8, 0, silver), moon = hits(840, 14, 6, gold);
        check(slider == 46 && queen == 66 && sun == 149 && moon == 92, "Review unenchanted encounter estimates");
        System.out.println("Gear verified: six armor sets, progression and regular hits (per phase for Slider): "
                + slider + ", " + queen + ", " + sun + ", " + moon);
    }
}

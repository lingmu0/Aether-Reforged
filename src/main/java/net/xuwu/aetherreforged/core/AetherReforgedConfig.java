package net.xuwu.aetherreforged.core;

import net.minecraftforge.common.ForgeConfigSpec;

public final class AetherReforgedConfig {
    public static final ForgeConfigSpec COMMON_SPEC;

    public static final ForgeConfigSpec.DoubleValue BOSS_HEALTH_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue BOSS_DAMAGE_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue MULTIPLAYER_HEALTH_BONUS_PER_PLAYER;
    public static final ForgeConfigSpec.DoubleValue SLIDER_PICKAXE_MULTIPLIER;
    public static final ForgeConfigSpec.BooleanValue QUEEN_SUSTAIN;
    public static final ForgeConfigSpec.IntValue QUEEN_BUFF_TICKS, QUEEN_MAX_STACKS;
    public static final ForgeConfigSpec.DoubleValue QUEEN_HEAL_PER_STACK, QUEEN_EXCALIBUR_RATIO;
    public static final Protection SLIDER, QUEEN, SUN;

    public static final class Protection {
        public final ForgeConfigSpec.BooleanValue capEnabled, dynamicEnabled, percentEnabled, rangeEnabled;
        public final ForgeConfigSpec.DoubleValue hitCap, capacity, recovery, percent, range;

        Protection(ForgeConfigSpec.Builder b, String key, double cap, double dps, double fraction, double distance) {
            b.push(key);
            capEnabled = b.comment("Limit individual non-player hits. Player attacks and their projectiles are exempt.")
                    .define("limitHits", true);
            hitCap = b.defineInRange("hitCap", cap, 0.1, 1000000.0);
            dynamicEnabled = b.comment("Share a regenerating damage budget between non-player attackers.")
                    .define("dynamicReduction", true);
            capacity = b.defineInRange("burstCapacity", cap, 0.1, 1000000.0);
            recovery = b.defineInRange("recoveryPerSecond", dps, 0.1, 1000000.0);
            percentEnabled = b.define("extraHealthDamage", true);
            percent = b.comment("Extra fraction of target max health on a damaging attack, before mitigation.")
                    .defineInRange("healthFraction", fraction, 0.0, 1.0);
            rangeEnabled = distance > 0 ? b.define("rangeProtection", true) : null;
            range = distance > 0 ? b.comment("Full damage inside this distance, fading to zero at 1.5 times this range.")
                    .defineInRange("fullDamageDistance", distance, 1.0, 512.0) : null;
            b.pop();
        }
    }
    public static final ForgeConfigSpec.IntValue VALKYRIE_MEDALS_REQUIRED;
    public static final ForgeConfigSpec.BooleanValue SUN_SPIRIT_ACTIVE_FROST_PILLARS;
    public static final ForgeConfigSpec.BooleanValue ENABLE_ANTI_CHEESE_BARRIER;
    public static final ForgeConfigSpec.BooleanValue CONVERT_VANILLA_BOSSES;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.push("combat");
        BOSS_HEALTH_MULTIPLIER = builder
                .comment("Global health multiplier for all three remastered Aether bosses.")
                .defineInRange("bossHealthMultiplier", 1.0, 0.25, 10.0);
        BOSS_DAMAGE_MULTIPLIER = builder
                .comment("Global attack damage multiplier for all three remastered Aether bosses.")
                .defineInRange("bossDamageMultiplier", 1.0, 0.25, 10.0);
        MULTIPLAYER_HEALTH_BONUS_PER_PLAYER = builder
                .comment("Extra health ratio added per additional player beyond the first inside a boss arena.")
                .defineInRange("multiplayerHealthBonusPerPlayer", 0.35, 0.0, 2.0);
        SLIDER_PICKAXE_MULTIPLIER = builder.comment("Only a direct pickaxe strike. Set to 1 to disable.")
                .defineInRange("sliderPickaxeMultiplier", 1.5, 1.0, 100.0);
        QUEEN_SUSTAIN = builder.define("queenSustain", true);
        QUEEN_BUFF_TICKS = builder.defineInRange("queenBuffTicks", 100, 1, 72000);
        QUEEN_MAX_STACKS = builder.defineInRange("queenMaxStacks", 5, 1, 100);
        QUEEN_HEAL_PER_STACK = builder.defineInRange("queenHealPerStack", 0.01, 0.0, 1.0);
        QUEEN_EXCALIBUR_RATIO = builder.comment("Excalibur has its own fraction and never adds the regular bonus twice.")
                .defineInRange("queenExcaliburFraction", 0.75, 0.0, 1.0);
        SLIDER = new Protection(builder, "slider", 25, 20, 0.03, 16);
        QUEEN = new Protection(builder, "queen", 30, 24, 0.04, 20);
        SUN = new Protection(builder, "sunSpirit", 40, 32, 0.05, 0);
        VALKYRIE_MEDALS_REQUIRED = builder
                .comment("Victory Medals required to challenge the Remastered Valkyrie Queen.")
                .defineInRange("valkyrieMedalsRequired", 10, 1, 10);
        SUN_SPIRIT_ACTIVE_FROST_PILLARS = builder
                .comment("Enable interactive Frost Sundial Crystals around the Gold Dungeon arena for active Solar Aegis breaking.")
                .define("sunSpiritActiveFrostPillars", true);
        builder.pop();

        builder.push("arena");
        ENABLE_ANTI_CHEESE_BARRIER = builder
                .comment("Prevents breaking or placing blocks inside an active remastered boss room during combat.")
                .define("enableAntiCheeseBarrier", true);
        CONVERT_VANILLA_BOSSES = builder
                .comment("Automatically upgrade vanilla Aether Slider, Valkyrie Queen, and Sun Spirit spawns into their Remastered counterparts.")
                .define("convertVanillaBosses", true);
        builder.pop();

        COMMON_SPEC = builder.build();
    }

    private AetherReforgedConfig() {}
}

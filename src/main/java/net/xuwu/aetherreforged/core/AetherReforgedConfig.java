package net.xuwu.aetherreforged.core;

import net.minecraftforge.common.ForgeConfigSpec;

public final class AetherReforgedConfig {
    public static final ForgeConfigSpec.IntValue DASH_CHARGES, DASH_COOLDOWN, DASH_INVULNERABLE, DASH_HUD_RIGHT, DASH_HUD_BOTTOM;
    public static final ForgeConfigSpec.DoubleValue DASH_DISTANCE;
    public static final ForgeConfigSpec COMMON_SPEC;

    public static final ForgeConfigSpec.DoubleValue BOSS_HEALTH_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue BOSS_DAMAGE_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue MULTIPLAYER_HEALTH_BONUS_PER_PLAYER;
    public static final ForgeConfigSpec.DoubleValue SLIDER_PICKAXE_MULTIPLIER;
    public static final ForgeConfigSpec.BooleanValue QUEEN_SUSTAIN;
    public static final ForgeConfigSpec.IntValue QUEEN_BUFF_TICKS, QUEEN_MAX_STACKS;
    public static final ForgeConfigSpec.DoubleValue QUEEN_HEAL_PER_STACK, QUEEN_EXCALIBUR_RATIO;
    public static final QueenPosture QUEEN_POSTURE;
    public static final Protection SLIDER, QUEEN, SUN, DIAMOND;

    public static final class QueenPosture {
        public final ForgeConfigSpec.DoubleValue maxPosture;
        public final ForgeConfigSpec.IntValue staggerTicks;
        public final ForgeConfigSpec.DoubleValue staggerDamageMultiplier;
        public final ForgeConfigSpec.DoubleValue normalHitCap;
        public final ForgeConfigSpec.DoubleValue excaliburHitCap;
        public final ForgeConfigSpec.IntValue normalHitCooldownTicks;
        public final ForgeConfigSpec.IntValue excaliburHitCooldownTicks;
        public final ForgeConfigSpec.IntValue breakImmunityTicks;
        public final ForgeConfigSpec.IntValue regenDelayTicks;
        public final ForgeConfigSpec.DoubleValue regenPerSecond;
        public final ForgeConfigSpec.DoubleValue mechanicChunkFraction;

        QueenPosture(ForgeConfigSpec.Builder b) {
            b.push("queenPosture");
            maxPosture = b.comment("Maximum posture (poise) bar value for the Remastered Valkyrie Queen.")
                    .defineInRange("maxPosture", 120.0, 10.0, 100000.0);
            staggerTicks = b.comment("Stagger (kneeling) duration in ticks when posture reaches zero (20 ticks = 1 second).")
                    .defineInRange("staggerTicks", 90, 1, 1200);
            staggerDamageMultiplier = b.comment("Incoming damage multiplier while the Valkyrie Queen is staggered.")
                    .defineInRange("staggerDamageMultiplier", 1.45, 1.0, 10.0);
            normalHitCap = b.comment("Maximum posture drained by a single regular hit.")
                    .defineInRange("normalHitCap", 20.0, 0.0, 100000.0);
            excaliburHitCap = b.comment("Maximum posture drained by a single hit during Excalibur windup.")
                    .defineInRange("excaliburHitCap", 34.0, 0.0, 100000.0);
            normalHitCooldownTicks = b.comment("Internal cooldown in ticks between regular posture drains.")
                    .defineInRange("normalHitCooldownTicks", 10, 0, 1200);
            excaliburHitCooldownTicks = b.comment("Internal cooldown in ticks between posture drains during Excalibur windup.")
                    .defineInRange("excaliburHitCooldownTicks", 6, 0, 1200);
            breakImmunityTicks = b.comment("Posture protection cooldown in ticks after recovering from stagger.")
                    .defineInRange("breakImmunityTicks", 160, 0, 72000);
            regenDelayTicks = b.comment("Out-of-pressure delay in ticks before passive posture regeneration begins.")
                    .defineInRange("regenDelayTicks", 100, 0, 72000);
            regenPerSecond = b.comment("Passive posture regenerated per second after regenDelayTicks elapses.")
                    .defineInRange("regenPerSecond", 10.0, 0.0, 10000.0);
            mechanicChunkFraction = b.comment("Fraction of max posture removed by mechanic parries (deflected Thunder Orb / flanking Honor Guard).")
                    .defineInRange("mechanicChunkFraction", 0.45, 0.0, 1.0);
            b.pop();
        }

        public float maxPosture() {
            return COMMON_SPEC.isLoaded() ? maxPosture.get().floatValue() : 120.0F;
        }

        public int staggerTicks() {
            return COMMON_SPEC.isLoaded() ? staggerTicks.get() : 90;
        }

        public float staggerDamageMultiplier() {
            return COMMON_SPEC.isLoaded() ? staggerDamageMultiplier.get().floatValue() : 1.45F;
        }

        public float normalHitCap() {
            return COMMON_SPEC.isLoaded() ? normalHitCap.get().floatValue() : 20.0F;
        }

        public float excaliburHitCap() {
            return COMMON_SPEC.isLoaded() ? excaliburHitCap.get().floatValue() : 34.0F;
        }

        public int normalHitCooldownTicks() {
            return COMMON_SPEC.isLoaded() ? normalHitCooldownTicks.get() : 10;
        }

        public int excaliburHitCooldownTicks() {
            return COMMON_SPEC.isLoaded() ? excaliburHitCooldownTicks.get() : 6;
        }

        public int breakImmunityTicks() {
            return COMMON_SPEC.isLoaded() ? breakImmunityTicks.get() : 160;
        }

        public int regenDelayTicks() {
            return COMMON_SPEC.isLoaded() ? regenDelayTicks.get() : 100;
        }

        public float regenPerTick() {
            return COMMON_SPEC.isLoaded() ? (float) (regenPerSecond.get() / 20.0) : 0.50F;
        }

        public float mechanicChunkFraction() {
            return COMMON_SPEC.isLoaded() ? mechanicChunkFraction.get().floatValue() : 0.45F;
        }
    }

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

    public enum BossMusicMode {
        CUSTOM,
        VANILLA
    }

    public static final ForgeConfigSpec.IntValue VALKYRIE_MEDALS_REQUIRED;
    public static final ForgeConfigSpec.BooleanValue ENABLE_ANTI_CHEESE_BARRIER;
    public static final ForgeConfigSpec.BooleanValue CONVERT_VANILLA_BOSSES;
    public static final ForgeConfigSpec.EnumValue<BossMusicMode> BOSS_MUSIC_MODE;
    public static final ForgeConfigSpec.BooleanValue HIT_INDICATOR_COMPAT;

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
        QUEEN_POSTURE = new QueenPosture(builder);
        SLIDER = new Protection(builder, "slider", 25, 20, 0.03, 16);
        QUEEN = new Protection(builder, "queen", 30, 24, 0.04, 20);
        SUN = new Protection(builder, "sunSpirit", 40, 32, 0.05, 0);
        DIAMOND = new Protection(builder, "diamond", 45, 36, 0.05, 0);
        VALKYRIE_MEDALS_REQUIRED = builder
                .comment("Victory Medals required to challenge the Remastered Valkyrie Queen.")
                .defineInRange("valkyrieMedalsRequired", 10, 1, 10);
        builder.pop();

        builder.push("arena");
        ENABLE_ANTI_CHEESE_BARRIER = builder
                .comment("Prevents breaking or placing blocks inside an active remastered boss room during combat.")
                .define("enableAntiCheeseBarrier", true);
        CONVERT_VANILLA_BOSSES = builder
                .comment("Automatically upgrade vanilla Aether Slider, Valkyrie Queen, and Sun Spirit spawns into their Remastered counterparts.")
                .define("convertVanillaBosses", true);
        builder.pop();

        builder.push("audio");
        BOSS_MUSIC_MODE = builder
                .comment("Boss music played during Remastered Aether boss fights.",
                        "CUSTOM = Aether: Reforged custom boss tracks; VANILLA = original Aether boss BGM.")
                .defineEnum("bossMusicMode", BossMusicMode.CUSTOM);
        builder.pop();

        builder.push("compatibility");
        HIT_INDICATOR_COMPAT = builder
                .comment("Let scripted boss and guard attacks bypass Attack Indicator (hit_indicator) windups.",
                        "Enable to preserve skill timing and projectile volleys.")
                .define("hitIndicator", false);
        builder.pop();

        builder.push("dash");
        DASH_CHARGES = builder.comment("Maximum stored dashes / 冲刺次数上限").defineInRange("maxCharges", 2, 1, 8);
        DASH_DISTANCE = builder.comment("Horizontal distance in blocks / 水平冲刺距离（格）").defineInRange("distance", 3.0, 0.5, 16.0);
        DASH_INVULNERABLE = builder.comment("Extra invulnerability, 20 ticks per second / 额外无敌时间（刻）")
                .defineInRange("invulnerableTicks", 0, 0, 200);
        DASH_COOLDOWN = builder.comment("Ticks per charge, recovered one at a time / 每次充能冷却（刻）")
                .defineInRange("cooldownTicks", 80, 1, 12000);
        DASH_HUD_RIGHT = builder.comment("Client HUD offset from right edge / 距离屏幕右侧的像素")
                .defineInRange("hudRight", 12, 0, 8192);
        DASH_HUD_BOTTOM = builder.comment("Client HUD offset from bottom edge / 距离屏幕底部的像素")
                .defineInRange("hudBottom", 38, 0, 8192);
        builder.pop();
        COMMON_SPEC = builder.build();
    }

    public static boolean useVanillaBossMusic() {
        return COMMON_SPEC.isLoaded() && BOSS_MUSIC_MODE.get() == BossMusicMode.VANILLA;
    }

    public static boolean hitIndicatorCompatEnabled() {
        return COMMON_SPEC.isLoaded() && HIT_INDICATOR_COMPAT.get();
    }

    private AetherReforgedConfig() {}
}

package net.xuwu.aetherreforged.entity.lunar;

import java.util.Locale;

/** One server tick is one keyframe unit (1/20 s). All cooldowns start at the first wind-up tick. */
public enum GuardianSkill {
    //        impact, length, cooldown, radius / half width, sector half angle in degrees
    NONE(          0,      0,        0,     0,   0),
    BASH(         14,     30,       46,  4.6F,  68),
    AEGIS(         8,     44,      148,     0,  68),
    QUAKE(        26,     46,      122,  6.8F, 180),
    RELAY(        24,     42,      268,     0,   0),
    LANCE(        24,     40,       98, 0.42F,   0),
    REFRACT(      22,     38,       80, 0.23F,   0),
    NOVA(         26,     42,       88,  2.8F, 180),
    REPULSE(      14,     30,       96,  3.7F, 180),
    CUT(          10,     22,       36,  2.9F,  57),
    DASH(         14,     32,       80, 0.95F,   0),
    RIPOSTE(      16,     30,       64, 3.35F,  67);

    public static final int DASH_END = 20;
    public static final int GUARD_END = 32;
    public static final int LANCE_STEP_DEGREES = 16;

    private final String clip;
    private final int impact, duration, cooldown;
    private final float radius, halfAngle;
    private final double minDot;

    GuardianSkill(int impact, int duration, int cooldown, float radius, float halfAngle) {
        clip = name().toLowerCase(Locale.ROOT);
        this.impact = impact;
        this.duration = duration;
        this.cooldown = cooldown;
        this.radius = radius;
        this.halfAngle = halfAngle;
        minDot = Math.cos(Math.toRadians(halfAngle));
    }

    public String clip() { return clip; }
    public int impact() { return impact; }
    public int duration() { return duration; }
    public int cooldown() { return cooldown; }
    public float radius() { return radius; }
    public float halfAngle() { return halfAngle; }
    public int rayCount() { return this == LANCE ? 5 : this == REFRACT ? 2 : 0; }
    public int primaryRay() { return this == LANCE ? rayCount() / 2 : 0; }

    public boolean matches(int slot) {
        return switch (this) {
            case NONE -> false;
            case BASH, AEGIS, QUAKE, RELAY, LANCE -> slot == 2;
            case REFRACT, NOVA, REPULSE -> slot == 1 || slot == 5 || slot == 8 || slot == 9;
            case CUT, DASH, RIPOSTE -> slot == 0 || slot == 3 || slot == 4 || slot == 6 || slot == 7;
        };
    }

    /** Inclusive window. Multi-ray casts still have only a single damage tick. */
    public boolean active(int age) {
        return this != NONE && age >= impact && age <= activeUntil();
    }

    public int activeUntil() {
        return switch (this) {
            case AEGIS -> GUARD_END;
            case DASH -> DASH_END;
            default -> impact;
        };
    }

    /** Server hit test for sectors and radial attacks. Lines use a swept segment instead. */
    public boolean contains(double horizontalDistance, double facingDot) {
        return switch (this) {
            case AEGIS -> horizontalDistance > 0 && facingDot >= minDot;
            case BASH, CUT, RIPOSTE -> horizontalDistance <= radius && (horizontalDistance == 0 || facingDot >= minDot);
            case REPULSE, QUAKE, NOVA -> horizontalDistance <= radius;
            default -> false;
        };
    }
}

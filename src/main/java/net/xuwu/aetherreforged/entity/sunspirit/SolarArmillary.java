package net.xuwu.aetherreforged.entity.sunspirit;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Per-spirit visual clock. Integrate speed on ticks so changing speed cannot jump the rotation phase. */
public final class SolarArmillary {
    public static final int RING_COUNT = 4;

    private boolean initialized;
    private float oldCharge, charge;
    private float oldFrost, frost;
    private float oldAlign, laserAlignBlend;
    private float oldOrbitTime, orbitTime;
    private float oldSpinTime, spinTime;

    public static boolean isRayCard(int card, boolean phaseTwo) {
        return switch (card) {
            case 18, 21, 23, 24, 25, 26, 27, 29 -> true;
            case 19, 22 -> !phaseTwo; // Replaced by ghosts and diffuse fireballs in the second deck.
            default -> false;
        };
    }

    public void tick(boolean awakened, boolean laser, boolean frozen) {
        if (!initialized) {
            // A player joining mid-fight should see an already focused aperture.
            initialized = true;
            charge = awakened ? 1 : 0;
            frost = frozen ? 1 : 0;
            laserAlignBlend = laser && !frozen ? 1 : 0;
        }
        oldCharge = charge;
        oldFrost = frost;
        oldAlign = laserAlignBlend;
        oldOrbitTime = orbitTime;
        oldSpinTime = spinTime;
        charge = Mth.approach(charge, awakened ? 1 : 0, 1.0F / 24);
        frost = Mth.approach(frost, frozen ? 1 : 0, 0.125F);
        boolean focus = laser && !frozen;
        laserAlignBlend = Mth.approach(laserAlignBlend, focus ? 1 : 0, focus ? 0.2F : 0.1F);
        float speed = 1 - smooth(frost);
        orbitTime += speed;
        spinTime += speed * (1 + 3.5F * smooth(laserAlignBlend));
    }

    private static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }

    public float laserAlignBlend(float partial) { return smooth(Mth.lerp(partial, oldAlign, laserAlignBlend)); }
    public float charge(float partial) { return smooth(Mth.lerp(partial, oldCharge, charge)); }
    public float frost(float partial) { return smooth(Mth.lerp(partial, oldFrost, frost)); }
    public float orbitTime(float partial) { return Mth.lerp(partial, oldOrbitTime, orbitTime); }
    public float spinTime(float partial) { return Mth.lerp(partial, oldSpinTime, spinTime); }

    public static float radius(int index) {
        // The eight original spike tips reach 3.21 blocks at the awakened model scale.
        return 3.63F + 0.69F * index;
    }

    /** Rings lie in local XY. At full focus their only remaining relative rotation is about local +Z. */
    public static Quaternionf orientation(int index, float orbitTime, float spinTime, float laserAlignBlend,
                                          float yawDegrees, float pitchDegrees) {
        float direction = index % 2 == 0 ? 1 : -1;
        float phase = index * 1.91F;
        Quaternionf frame = new Quaternionf().rotationY(-yawDegrees * Mth.DEG_TO_RAD)
                .rotateX(pitchDegrees * Mth.DEG_TO_RAD);
        if (laserAlignBlend < 1) {
            // Sweep the axis in longitude and latitude. The bounded tilt can cross edge-on in
            // both directions without introducing a +/- pi branch cut during convergence.
            float longitude = phase + direction * orbitTime * (0.019F + index * 0.005F);
            float latitude = 0.44F * Mth.sin(phase + orbitTime * (0.027F + index * 0.003F));
            float tilt = (1 - laserAlignBlend) * (0.36F + 2.21F * Mth.sin(phase + 0.6F
                    + direction * orbitTime * (0.047F - index * 0.006F)));
            float horizontal = Mth.cos(latitude);
            frame.rotateAxis(tilt, Mth.cos(longitude) * horizontal, Mth.sin(longitude) * horizontal, Mth.sin(latitude));
        }
        return frame.rotateZ(phase + direction * spinTime * (0.049F - index * 0.007F));
    }

    /** Quadratic sag with fixed endpoints. Also works in a boss-relative coordinate frame. */
    public static Vec3 conduitPoint(Vec3 eye, Vec3 core, double t) {
        double sag = Math.min(7.0, Math.hypot(core.x - eye.x, core.z - eye.z) * 0.074);
        return eye.lerp(core, t).add(0, -4 * sag * t * (1 - t), 0);
    }
}

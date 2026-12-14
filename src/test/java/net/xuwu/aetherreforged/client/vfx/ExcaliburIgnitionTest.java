package net.xuwu.aetherreforged.client.vfx;

import net.xuwu.aetherreforged.entity.valkyrie.ExcaliburGeometry;

public final class ExcaliburIgnitionTest {
    private ExcaliburIgnitionTest() {}

    public static void verify() {
        var speeds = new java.util.HashSet<Float>();
        for (int i = 0; i < 129; i++) {
            float omega = ExcaliburLight.orbitSpeed(i);
            if (Math.abs(omega) < .10F || (omega > 0) != (i % 2 == 0) || !speeds.add(Math.abs(omega)))
                throw new AssertionError("Expected distinct counter-rotating light trails at index " + i);
        }
        for (float shaft : new float[] {2.375F, 3.1F}) {
            float previous = 0;
            for (int frame = -180; frame <= 1040; frame++) {
                float age = frame * .1F;
                var light = ExcaliburLight.ignition(age);
                var pillar = ExcaliburGeometry.pillar(age / 104);
                float length = light.length(pillar, shaft, 0);
                if (!Float.isFinite(length) || length < previous - .0001F || length - previous > .2F)
                    throw new AssertionError("Blade length discontinuity at tick " + age);
                if (frame == 0 && (Math.abs(length - shaft) > .0001F || light.reach() != 1 || light.aura() != 0))
                    throw new AssertionError("Ignition must start at the live tip");
                if (age > 0 && (light.reach() != 1 || light.shaft() + light.bloom() < .99F))
                    throw new AssertionError("Lost the luminous core during ignition");
                previous = length;
            }
        }
        var p = ExcaliburGeometry.pillar(1);
        var light = ExcaliburLight.ignition(104);
        for (float swing : new float[] {0, .5F, 1}) {
            float length = light.length(p, 2.375F, swing);
            float edge = light.width(p, .8F, length, swing);
            if (edge <= light.width(p, .5F, length, swing) || edge <= light.width(p, .9F, length, swing)
                    || light.width(p, 1, length, swing) != 0)
                throw new AssertionError("The final fifth of the blade must taper to a point");
        }
    }
}

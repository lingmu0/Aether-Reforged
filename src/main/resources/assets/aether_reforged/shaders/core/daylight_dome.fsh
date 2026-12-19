#version 150

uniform float DomeTime;
uniform float BarrierAlpha;
uniform vec4 DomeRadii;
uniform vec4 PlayerHitRel;

in vec3 vRelCam;
in vec3 vLocalDome;
in vec2 vDomeUV;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.53);
    return fract(p.x * p.y);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

// Crisp hexagonal sacred solar honeycomb edge distance (0 at cell border, ~0.5 at cell center)
float hexEdgeDist(vec2 p) {
    vec2 r = vec2(1.0, 1.7320508);
    vec2 h = r * 0.5;
    vec2 a = mod(p, r) - h;
    vec2 b = mod(p - h, r) - h;
    vec2 gv = dot(a, a) < dot(b, b) ? a : b;
    float d = max(abs(gv.x), dot(abs(gv), normalize(r)));
    return 0.5 - d;
}

void main() {
    if (BarrierAlpha <= 0.005) discard;

    // Exact analytic ellipsoid outward normal for silky-smooth Fresnel grazing glow
    float rx = max(1.0, DomeRadii.x);
    float ry = vLocalDome.y >= 0.0 ? max(1.0, DomeRadii.y) : max(1.0, DomeRadii.z);
    float rz = max(1.0, DomeRadii.w);
    vec3 N = normalize(vec3(
        vLocalDome.x / (rx * rx),
        vLocalDome.y / (ry * ry),
        vLocalDome.z / (rz * rz)
    ));
    vec3 V = normalize(-vRelCam);
    float ndotv = clamp(abs(dot(N, V)), 0.0, 1.0);
    float fresnel = pow(1.0 - ndotv, 2.35);

    // Spherical coordinates: sinPhi in [-1, 1], theta in [-PI, PI]
    float sinPhi = clamp(vDomeUV.y, -1.0, 1.0);
    float cosPhi = sqrt(max(0.0001, 1.0 - sinPhi * sinPhi));
    float theta = atan(vLocalDome.z, vLocalDome.x);

    // Smooth dusk dissolution sweep from nadir (-1) upward to zenith (+1)
    float dissolveFloor = -1.08 + (1.0 - BarrierAlpha) * 2.16;
    float dissolveFade = smoothstep(dissolveFloor - 0.14, dissolveFloor + 0.16, sinPhi);
    if (dissolveFade <= 0.004) discard;
    float dissolveRim = exp(-pow((sinPhi - dissolveFloor) / 0.075, 2.0)) * smoothstep(0.98, 0.72, BarrierAlpha);

    // 1. Sacred Geodesic Solar Honeycomb Filigree (crisp, scale-balanced across latitude)
    vec2 hexUV = vec2(theta * 14.0 * max(0.32, cosPhi), asin(sinPhi) * 14.0);
    float hexD = hexEdgeDist(hexUV);
    float hexAA = max(fwidth(hexD), 0.012);
    float hexLine = 1.0 - smoothstep(0.0, 0.042 + hexAA * 1.4, hexD);
    float hexGlow = exp(-pow(hexD / 0.095, 2.0)) * 0.36;

    // 2. 12 Slowly Rotating Golden Solar Meridian Arcs & Ascending Corona Pulses
    float rotTheta = theta + DomeTime * 0.022;
    float meridWave = abs(sin(rotTheta * 6.0));
    float meridAA = max(fwidth(meridWave), 0.008);
    float meridCore = (1.0 - smoothstep(0.0, 0.018 + meridAA * 1.5, meridWave)) * smoothstep(0.985, 0.86, abs(sinPhi));
    float meridBloom = exp(-pow(meridWave / 0.058, 2.0)) * 0.34 * smoothstep(0.99, 0.85, abs(sinPhi));

    // Flowing sunlit pulse beads gliding smoothly along meridians
    float meridPulse = smoothstep(0.55, 1.0, sin(sinPhi * 10.0 - DomeTime * 2.1 + floor((rotTheta / 3.14159265) * 6.0) * 1.1));
    float meridEnergy = (meridCore * (0.72 + 0.45 * meridPulse) + meridBloom * (0.55 + 0.45 * meridPulse));

    // 3. Radiant Equatorial Astrolabe Sun-Dial Band & Secondary Latitude Rings
    float eqBand = exp(-pow(sinPhi / 0.024, 2.0));
    float eqTicks = smoothstep(0.65, 0.95, abs(sin(theta * 36.0 - DomeTime * 0.35))) * exp(-pow(sinPhi / 0.048, 2.0)) * 0.42;
    float latUpper = exp(-pow((sinPhi - 0.56) / 0.014, 2.0)) * 0.58;
    float latLower = exp(-pow((sinPhi + 0.48) / 0.014, 2.0)) * 0.44;
    float zenithRing = exp(-pow((sinPhi - 0.945) / 0.016, 2.0)) * 0.78;
    float astrolabeRings = eqBand * 0.82 + eqTicks + latUpper + latLower + zenithRing;

    // 4. Gently Ascending Sunlit Caustic Waves sweeping upward across the golden barrier
    float causticNoise = vnoise(vec2(theta * 5.0 + DomeTime * 0.12, sinPhi * 8.0 - DomeTime * 0.55));
    float sweepPhase1 = fract(DomeTime * 0.11);
    float sweepPhase2 = fract(DomeTime * 0.11 + 0.5);
    float sweepY1 = mix(-0.92, 0.96, sweepPhase1);
    float sweepY2 = mix(-0.92, 0.96, sweepPhase2);
    float sweepWave = exp(-pow((sinPhi - sweepY1) / 0.065, 2.0)) * sin(sweepPhase1 * 3.14159)
                    + exp(-pow((sinPhi - sweepY2) / 0.065, 2.0)) * sin(sweepPhase2 * 3.14159);
    float sunShimmer = (0.78 + 0.22 * causticNoise) * sweepWave;

    // 5. Live Molten-Gold Forcefield Impact Ripple when player approaches or presses against the dome!
    float hitGlow = 0.0;
    float hitHexBoost = 0.0;
    float hitProx = PlayerHitRel.w;
    if (hitProx > 0.01) {
        float hitDist = length(vLocalDome - PlayerHitRel.xyz);
        if (hitDist < 16.0) {
            float localMask = exp(-hitDist * 0.16) * hitProx;
            hitHexBoost = localMask * 1.15;
            for (int k = 0; k < 2; k++) {
                float cyc = fract(DomeTime * 0.65 + float(k) * 0.5);
                float rad = 1.0 + cyc * 9.5;
                float ring = exp(-pow((hitDist - rad) / 0.55, 2.0)) * (1.0 - cyc) * hitProx;
                hitGlow += ring * 0.88;
            }
            hitGlow += exp(-hitDist * 0.35) * hitProx * 0.42;
        }
    }

    // === Pure Solar / Daylight Celestial Color Palette (ZERO blue/cyan!) ===
    vec3 honeyAmber    = vec3(0.95, 0.62, 0.16);
    vec3 solarGold     = vec3(1.00, 0.83, 0.36);
    vec3 dawnChampagne = vec3(1.00, 0.93, 0.68);
    vec3 sunIvory      = vec3(1.00, 0.99, 0.90);

    float elevT = smoothstep(-0.65, 0.85, sinPhi);
    vec3 baseTint = mix(honeyAmber, dawnChampagne, elevT);
    vec3 col = mix(baseTint, solarGold, clamp(fresnel * 0.85 + 0.15, 0.0, 1.0));

    // Honeycomb visibility: delicate on grazing angles & rising sun-waves, flares brilliantly on player touch!
    float hexMask = (fresnel * 0.58 + sunShimmer * 0.48 + eqBand * 0.32 + hitHexBoost) * (hexLine * 0.85 + hexGlow);
    col = mix(col, solarGold * 1.08, clamp(hexMask * 0.72, 0.0, 0.82));

    // Crisp luminous golden-white highlights on meridians, equatorial astrolabe rings, ripples & dusk edge
    float brightFeatures = clamp(meridEnergy * 0.65 + astrolabeRings * 0.72 + hitGlow + dissolveRim * 1.15 + sunShimmer * 0.35, 0.0, 1.0);
    col = mix(col, sunIvory, clamp(brightFeatures * 0.78 + fresnel * fresnel * 0.35, 0.0, 0.92));

    // Clean balanced transparency: crystal clear looking straight through into the floating city, luminous golden glass rim!
    float shellAlpha = 0.035 + fresnel * 0.28 + fresnel * fresnel * 0.14;
    float detailAlpha = hexMask * 0.34 + meridEnergy * 0.28 + astrolabeRings * 0.34
                      + sunShimmer * 0.16 + hitGlow * 0.62 + dissolveRim * 0.68;
    float outA = clamp((shellAlpha + detailAlpha) * BarrierAlpha * dissolveFade, 0.0, 0.88);
    if (outA < 0.008) discard;

    fragColor = vec4(col, outA);
}

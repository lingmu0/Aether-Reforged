#version 150

uniform float WaterTime;
uniform float Eclipse;
uniform vec3 BossRelXZ;
uniform vec4 Ripple0;
uniform vec4 Ripple1;
uniform vec4 Ripple2;
uniform vec4 Ripple3;
uniform vec4 Ripple4;
uniform vec4 Ripple5;
uniform vec4 Ripple6;
uniform vec4 Ripple7;

in vec3 vRelPos;
in vec2 vWorldXZ;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

// Smooth multi-octave shallow mirror-water wave height field (Rennala Phase 2 gentle liquid ripples)
float waveHeight(vec2 p, float t) {
    float h = 0.0;
    // Broad slow swells creating sweeping horizontal moonlight bands
    vec2 p1 = vec2(p.x * 0.22 + p.y * 0.09, p.y * 0.34 - p.x * 0.07) + vec2(t * 0.16, t * 0.24);
    h += valueNoise(p1) * 0.52;

    // Cross-drifting medium shallow ripples
    vec2 p2 = vec2(p.x * 0.54 - p.y * 0.26, p.y * 0.68 + p.x * 0.18) + vec2(-t * 0.28, t * 0.36);
    h += valueNoise(p2) * 0.29;

    // Fine capillary ripples catching shimmering silver moonlight flecks
    vec2 p3 = vec2(p.x * 1.35 + p.y * 0.45, p.y * 1.65 - p.x * 0.35) + vec2(t * 0.52, -t * 0.44);
    h += valueNoise(p3) * 0.13;

    // Micro glint facets
    vec2 p4 = vec2(p.x * 2.85 - p.y * 0.90, p.y * 3.15 + p.x * 0.70) + vec2(-t * 0.78, t * 0.62);
    h += valueNoise(p4) * 0.06;

    return h;
}

// Concentric expanding shallow-water ring contribution (returns vec3(dhdx, dhdz, crestGlow))
// High strength (> 1.1) signals a Boss spell impact wave that travels farther & glows brighter!
vec3 evalRing(vec2 relXZ, vec4 rip) {
    float age = rip.z;
    float str = rip.w;
    if (str <= 0.001 || age > 3.0) return vec3(0.0);
    float speed = str > 1.15 ? 7.2 : 2.45;
    float maxAge = str > 1.15 ? 2.8 : 2.4;
    if (age > maxAge) return vec3(0.0);
    vec2 d = relXZ - rip.xy;
    float dist = length(d);
    float radius = 0.28 + age * speed;
    float band = abs(dist - radius);
    float widthK = str > 1.15 ? 1.4 : 4.8;
    float fadeIn = smoothstep(0.0, 0.14, age);
    float env = exp(-band * band * widthK) * fadeIn * max(0.0, 1.0 - age / maxAge) * min(str, 2.0);
    if (env <= 0.001 || dist < 0.001) return vec3(0.0);
    float wave = sin((dist - radius) * (str > 1.15 ? 8.0 : 14.0));
    float deriv = cos((dist - radius) * (str > 1.15 ? 8.0 : 14.0)) * env * 0.40;
    vec2 dir = d / dist;
    return vec3(dir.x * deriv, dir.y * deriv, max(0.0, wave) * env);
}

void main() {
    float horizDist = length(vRelPos.xz);
    vec3 V = normalize(-vRelPos);

    // Distance-attenuated finite-difference normal so far horizon stays silky with zero aliasing/moire!
    float detailFade = 1.0 - smoothstep(32.0, 145.0, horizDist);
    float eps = mix(0.28, 0.075, detailFade);
    float hC = waveHeight(vWorldXZ, WaterTime);
    float hX = waveHeight(vWorldXZ + vec2(eps, 0.0), WaterTime);
    float hZ = waveHeight(vWorldXZ + vec2(0.0, eps), WaterTime);

    float slopeScale = mix(0.11, 0.26, detailFade);
    float dx = ((hX - hC) / eps) * slopeScale;
    float dz = ((hZ - hC) / eps) * slopeScale * 1.30; // slight Z emphasis for horizontal moonlit water bands

    // Live player footstep rings + boss spell Mirror-Sea impact ripples
    float ringGlow = 0.0;
    vec3 r0 = evalRing(vRelPos.xz, Ripple0);
    vec3 r1 = evalRing(vRelPos.xz, Ripple1);
    vec3 r2 = evalRing(vRelPos.xz, Ripple2);
    vec3 r3 = evalRing(vRelPos.xz, Ripple3);
    vec3 r4 = evalRing(vRelPos.xz, Ripple4);
    vec3 r5 = evalRing(vRelPos.xz, Ripple5);
    vec3 r6 = evalRing(vRelPos.xz, Ripple6);
    vec3 r7 = evalRing(vRelPos.xz, Ripple7);
    dx += r0.x + r1.x + r2.x + r3.x + r4.x + r5.x + r6.x + r7.x;
    dz += r0.y + r1.y + r2.y + r3.y + r4.y + r5.y + r6.y + r7.y;
    ringGlow += r0.z + r1.z + r2.z + r3.z + r4.z + r5.z + r6.z + r7.z;

    // Gentle expanding celestial tide ring pulsing beneath Astral Lunaris
    if (BossRelXZ.z > 0.01) {
        vec2 bd = vRelPos.xz - BossRelXZ.xy;
        float bDist = length(bd);
        if (bDist < 12.0 && bDist > 0.05) {
            float pulse = sin(bDist * 2.4 - WaterTime * 2.8);
            float bEnv = exp(-bDist * 0.24) * BossRelXZ.z;
            vec2 bDir = bd / bDist;
            dx += bDir.x * pulse * bEnv * 0.09;
            dz += bDir.y * pulse * bEnv * 0.09;
            ringGlow += max(0.0, pulse) * bEnv * 0.22;
        }
    }

    vec3 N = normalize(vec3(-dx, 1.0, -dz));
    float ndotv = clamp(dot(N, V), 0.0, 1.0);
    float fresnel = 0.14 + 0.86 * pow(1.0 - ndotv, 3.2);

    // Direction toward the colossal northern 50/50 horizon Full Moon (-Z, upper half 0°..+27.3°)
    vec3 moonDirHigh = normalize(vec3(0.0, 0.2200, -0.9755));
    vec3 moonDirLow  = normalize(vec3(0.0, 0.0600, -0.9982));

    // Reflected ray & half-vectors for Rennala's signature shimmering liquid-silver moonlight path
    vec3 R = reflect(-V, N);
    vec3 Hhigh = normalize(moonDirHigh + V);
    vec3 Hlow  = normalize(moonDirLow + V);

    // 1. Wide luminous moonlight sheen directly beneath the giant 54.6°-wide 50/50 Full Moon
    float alignX = exp(-pow(R.x * 1.72, 2.0));
    float facingNorth = smoothstep(-0.08, -0.58, R.z);
    float broadPath = alignX * facingNorth * smoothstep(0.0, 0.22, 1.0 - ndotv);

    // 2. Rippling horizontal silver-aqua specular bands & glittering crests stretching right up to the player!
    float specBroad  = pow(max(dot(N, Hhigh), 0.0), 14.0) * 0.36;
    float specSharp  = pow(max(dot(N, Hhigh), 0.0), 74.0) * 0.98;
    float specNear   = pow(max(dot(N, Hlow),  0.0), 92.0) * 0.88;
    float sparkleMask = smoothstep(0.46, 0.78, hC);
    float glitter    = (specSharp + specNear) * (0.48 + 0.72 * sparkleMask);

    // Subtle ambient sky-glint on ripples in other directions so the whole sea feels genuinely wet
    float ambientWaveSheen = smoothstep(0.56, 0.84, hC) * (0.045 + 0.11 * fresnel) * detailFade;

    // Color palette matching Elden Ring Rennala Phase 2 nocturnal mirror sea (shifts violet during Eclipse)
    vec3 deepWater  = mix(vec3(0.032, 0.098, 0.142), vec3(0.068, 0.036, 0.138), Eclipse);
    vec3 midWater   = mix(vec3(0.078, 0.195, 0.255), vec3(0.118, 0.065, 0.215), Eclipse);
    vec3 horizonFog = mix(vec3(0.115, 0.245, 0.305), vec3(0.145, 0.088, 0.255), Eclipse);
    vec3 moonSheen  = mix(vec3(0.62,  0.86,  0.90),  vec3(0.58,  0.42,  0.94),  Eclipse);
    vec3 moonGlint  = mix(vec3(0.90,  0.99,  1.00),  vec3(0.84,  0.74,  1.00),  Eclipse);

    vec3 waterCol = mix(deepWater, midWater, clamp(fresnel * 0.85, 0.0, 1.0));
    // Soft moonlit reflection bands broken by gentle ripples
    float rippleMod = 0.62 + 0.56 * smoothstep(0.28, 0.72, hC);
    waterCol += moonSheen * (broadPath * 0.28 * rippleMod + specBroad * (1.0 - Eclipse * 0.30));
    waterCol += moonGlint * (glitter * (1.0 - Eclipse * 0.25) + ambientWaveSheen);
    // Crisp silver-cyan highlights along player footstep rings & boss water aura
    waterCol += moonGlint * (ringGlow * 0.55);

    // Transparency: clear dark-mirror glass letting the lower 50% reflected Full Moon & reflected Boss shine crisply!
    // Keeps alpha gently lower in the moonlight reflection corridor so the reflected moon semicircle pops cleanly!
    float specBoost = clamp(glitter * 0.42 + specBroad * 0.18 + broadPath * 0.08 + ringGlow * 0.26, 0.0, 0.56);
    float baseAlpha = mix(0.26, 0.44, fresnel) + specBoost;

    // Seamless infinite horizon fog transition (gentle mist keeps the 50% reflected moon equator crystal clear!)
    float distFog = smoothstep(115.0, 215.0, horizDist);
    vec3 finalRgb = mix(waterCol, horizonFog, distFog);
    float finalAlpha = mix(clamp(baseAlpha, 0.22, 0.86), 0.52, distFog);

    fragColor = vec4(finalRgb, finalAlpha);
}

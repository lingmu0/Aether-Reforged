#version 150

uniform float SpellTime;
uniform float StyleMode;
uniform float Intensity;

in vec3 vViewPos;
in vec2 vUV;
in vec4 vColor;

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

float fbm(vec2 p) {
    float v = 0.0;
    float amp = 0.54;
    for (int i = 0; i < 3; i++) {
        v += vnoise(p) * amp;
        p = mat2(0.80, -0.60, 0.60, 0.80) * p * 2.05 + vec2(11.3, 7.1);
        amp *= 0.50;
    }
    return v;
}

void main() {
    vec3 baseCol = vColor.rgb;
    float alpha = vColor.a;

    // Guard geometry supplies its own face shading and stepped silhouette.
    if (StyleMode > 7.5) {
        if (alpha <= 0.004) discard;
        fragColor = vec4(baseCol * Intensity, alpha);
        return;
    }

    // =========================================================================
    // MODE 0: SILK_RIBBON — Curved Gradient Plasma Trails, Razor Lasers & Lightning Arcs
    // =========================================================================
    if (StyleMode < 0.5) {
        if (alpha <= 0.004) discard;
        float d = abs(vUV.x * 2.0 - 1.0);
        float core = exp(-d * d * 24.0);
        float innerGlow = exp(-d * d * 6.5);
        float outerFade = exp(-d * d * 2.8) * (1.0 - smoothstep(0.76, 1.0, d));

        float energyWave = 0.90 + 0.10 * sin(vUV.y * 9.0 - SpellTime * 15.0);
        float subtlePlasma = 0.92 + 0.08 * vnoise(vec2(vUV.x * 3.0, vUV.y * 3.5 - SpellTime * 6.0));
        vec3 whiteHot = mix(baseCol, vec3(0.96, 0.99, 1.0), 0.80);

        vec3 col = mix(baseCol * 0.95, whiteHot, clamp(core * 0.88 + innerGlow * 0.14, 0.0, 0.92));
        col *= energyWave * subtlePlasma * Intensity;

        float outA = alpha * clamp(core * 0.95 + innerGlow * 0.55 + outerFade * 0.38, 0.0, 1.0);
        if (outA < 0.012) discard;
        fragColor = vec4(col, outA);
        return;
    }

    // =========================================================================
    // MODE 1: VECTOR_RING — Razor-Thin Luminous Concentric Vector Rings
    // =========================================================================
    if (StyleMode < 1.5) {
        vec2 p = vUV * 2.0 - 1.0;
        float r = length(p);
        float aa = max(fwidth(r), 0.0045);
        if (alpha <= 0.004 || r > 1.0) discard;

        float dr = abs(r - 0.91);
        float razorCore = exp(-pow(dr / max(0.011, aa * 1.45), 2.0));
        float tightBloom = exp(-pow(dr / 0.056, 2.0)) * 0.58;
        float innerRimWash = smoothstep(0.62, 0.91, r) * (1.0 - smoothstep(0.91, 0.96, r)) * 0.12;

        float ang = atan(p.y, p.x);
        float shimmer = 0.92 + 0.08 * sin(ang * 4.0 - SpellTime * 4.2);
        vec3 whiteHot = mix(baseCol, vec3(0.96, 0.99, 1.0), 0.76);

        vec3 col = mix(baseCol, whiteHot, clamp(razorCore * 0.88, 0.0, 0.88)) * shimmer * Intensity;
        float edgeMask = 1.0 - smoothstep(0.97, 1.0, r);
        float outA = alpha * clamp(razorCore * 0.98 + tightBloom + innerRimWash, 0.0, 1.0) * edgeMask;
        if (outA < 0.012) discard;
        fragColor = vec4(col, outA);
        return;
    }

    // =========================================================================
    // MODE 2: STAR_FLARE — Crisp 4-Pointed Diamond Star-Flare & Cross-Needles (✦)
    // =========================================================================
    if (StyleMode < 2.5) {
        vec2 p = vUV * 2.0 - 1.0;
        float r = length(p);
        if (alpha <= 0.004 || r > 1.0) discard;

        float l1 = abs(p.x) + abs(p.y);
        float diamond = exp(-pow(l1 * 5.6, 2.0));

        float spikeH = exp(-abs(p.y) * 26.0) * exp(-abs(p.x) * 3.0);
        float spikeV = exp(-abs(p.x) * 26.0) * exp(-abs(p.y) * 3.0);
        vec2 d45 = vec2(p.x + p.y, p.x - p.y) * 0.70710678;
        float diag = (exp(-abs(d45.y) * 36.0) * exp(-abs(d45.x) * 5.2)
                    + exp(-abs(d45.x) * 36.0) * exp(-abs(d45.y) * 5.2)) * 0.36;
        float spikes = clamp(spikeH + spikeV + diag, 0.0, 1.0);

        float halo = exp(-r * r * 6.8) * (1.0 - smoothstep(0.68, 1.0, r));
        float twinkle = 0.93 + 0.07 * sin(SpellTime * 9.5);

        vec3 whiteHot = mix(baseCol, vec3(0.98, 0.99, 1.0), 0.86);
        float coreMask = clamp(diamond * 0.96 + spikes * 0.56, 0.0, 0.95);
        vec3 col = mix(baseCol * 1.04, whiteHot, coreMask) * twinkle * Intensity;

        float outA = alpha * clamp(diamond * 0.98 + spikes * 0.82 + halo * 0.54, 0.0, 1.0);
        if (outA < 0.012) discard;
        fragColor = vec4(col, outA);
        return;
    }

    // =========================================================================
    // MODE 5: PLASMA_RIFT — Crackling Jagged Starfield Cosmic Void Rift
    // =========================================================================
    if (StyleMode > 4.5 && StyleMode < 5.5) {
        if (alpha <= 0.004) discard;
        vec2 p = vUV * 2.0 - 1.0;
        float ay = abs(p.y);
        if (ay >= 1.0) discard;

        float env = pow(max(0.0, 1.0 - ay), 1.32) * 0.64;
        float jag1 = (vnoise(vec2(p.y * 7.0, floor(SpellTime * 8.0) * 0.37)) - 0.5) * 0.22;
        float jag2 = sin(p.y * 15.0 + SpellTime * 5.2) * 0.045;
        float halfW = max(0.012, env + (jag1 + jag2) * (1.0 - ay * 0.85));

        float distEdge = abs(p.x) - halfW;
        float inside = 1.0 - smoothstep(-0.015, 0.015, distEdge);

        vec2 starGrid = p * vec2(16.0, 26.0) + vec2(0.0, SpellTime * 0.25);
        vec2 cellId = floor(starGrid);
        vec2 cellUv = fract(starGrid) - 0.5;
        float starRnd = hash21(cellId);
        float starDot = step(0.91, starRnd) * exp(-dot(cellUv, cellUv) * 32.0)
                      * (0.65 + 0.35 * sin(SpellTime * 4.5 + starRnd * 30.0));
        float nebula = fbm(p * 3.5 + vec2(0.0, SpellTime * 0.35));

        vec3 voidCol = mix(vec3(0.03, 0.07, 0.20), baseCol * 0.36, nebula * 0.72) + vec3(0.82, 0.94, 1.0) * starDot * 1.15;

        float crackRim = exp(-pow(distEdge / 0.028, 2.0));
        float outerAura = exp(-pow(max(0.0, distEdge) / 0.13, 2.0)) * 0.62 * (1.0 - smoothstep(0.84, 1.0, abs(p.x)));
        vec3 rimWhite = mix(baseCol, vec3(0.95, 0.99, 1.0), 0.78);

        vec3 col = mix(baseCol * 0.95, voidCol, inside);
        col = mix(col, rimWhite, clamp(crackRim * 0.92, 0.0, 0.92));
        col *= Intensity;

        float tipFade = 1.0 - smoothstep(0.94, 1.0, ay);
        float outA = alpha * clamp(inside * 0.94 + crackRim * 0.98 + outerAura, 0.0, 1.0) * tipFade;
        if (outA < 0.015) discard;
        fragColor = vec4(col, outA);
        return;
    }

    // Shared view-space facet normal for 3D shader cubes, crystals & celestial mirrors
    vec3 dpdx = dFdx(vViewPos);
    vec3 dpdy = dFdy(vViewPos);
    vec3 cr = cross(dpdx, dpdy);
    float nLen = length(cr);
    vec3 N = nLen > 1e-6 ? (cr / nLen) : vec3(0.0, 0.0, 1.0);
    vec3 V = normalize(-vViewPos);
    float ndotv = clamp(abs(dot(N, V)), 0.0, 1.0);
    float fresnel = pow(1.0 - ndotv, 2.6);
    if (alpha <= 0.004) discard;

    // =========================================================================
    // MODE 3: MOON_CUBE_INNER — Dual-Layer Shader Moon Cube (Solid Cosmic Inner Core)
    // =========================================================================
    if (StyleMode < 3.5) {
        vec3 keyLight = normalize(vec3(0.38, 0.78, 0.50));
        float faceShade = mix(0.38, 0.94, dot(N, keyLight) * 0.5 + 0.5);

        vec2 fuv = fract(vUV);
        float border = min(min(fuv.x, 1.0 - fuv.x), min(fuv.y, 1.0 - fuv.y));
        float edgeBevel = 1.0 - smoothstep(0.0, 0.075, border);
        float innerFrame = exp(-pow((border - 0.14) / 0.018, 2.0)) * 0.55;

        vec2 p = fuv * 3.0;
        float swirlA = fbm(p + vec2(SpellTime * 0.24, -SpellTime * 0.16));
        float swirlB = fbm(p * 1.75 + vec2(-SpellTime * 0.34 + swirlA * 1.25, SpellTime * 0.26));
        float veins = smoothstep(0.38, 0.86, swirlB);

        float centerPulse = exp(-length(fuv - 0.5) * 4.4) * (0.32 + 0.12 * sin(SpellTime * 3.2));
        vec3 highlightCol = mix(baseCol, vec3(0.88, 0.97, 1.0), 0.52);

        vec3 heartCol = baseCol * mix(0.16, 0.72, veins) * faceShade;
        vec3 col = mix(heartCol, baseCol * 0.95, clamp(centerPulse + fresnel * 0.35, 0.0, 0.72));
        col = mix(col, highlightCol, clamp(edgeBevel * 0.58 + innerFrame * 0.45 + smoothstep(0.84, 0.97, swirlB) * 0.28, 0.0, 0.72));
        col *= Intensity;

        fragColor = vec4(col, alpha);
        return;
    }

    // =========================================================================
    // MODE 4: MOON_CUBE_OUTER — Dual-Layer Translucent Plasma-Glass Wireframe Shell
    // =========================================================================
    if (StyleMode < 4.5) {
        vec2 fuv = fract(vUV);
        float border = min(min(fuv.x, 1.0 - fuv.x), min(fuv.y, 1.0 - fuv.y));
        float wireCore = exp(-pow(border / 0.030, 2.0));
        float wireBloom = exp(-pow(border / 0.095, 2.0)) * 0.55;

        vec2 cornerD = min(fuv, 1.0 - fuv);
        float cornerNode = exp(-dot(cornerD, cornerD) * 42.0) * 0.75;

        float wave = fbm(fuv * 3.2 + vec2(SpellTime * 0.42, -SpellTime * 0.55));
        float plasmaBand = smoothstep(0.46, 0.86, wave) * 0.36;

        vec3 whiteHot = mix(baseCol, vec3(0.94, 0.98, 1.0), 0.72);
        vec3 col = mix(baseCol * 0.92, whiteHot, clamp(wireCore * 0.82 + cornerNode * 0.45 + fresnel * 0.22, 0.0, 0.86));
        col *= Intensity;

        float shellA = clamp(0.14 + plasmaBand + fresnel * 0.40 + wireBloom + wireCore * 0.88 + cornerNode * 0.65, 0.0, 0.96);
        float outA = alpha * shellA;
        if (outA < 0.015) discard;
        fragColor = vec4(col, outA);
        return;
    }

    // =========================================================================
    // MODE 6: CRYSTAL_PRISM — Sleek Obsidian-Astral Crystal with Razor Neon Wireframe Edges
    // =========================================================================
    if (StyleMode < 6.5) {
        vec3 keyLight = normalize(vec3(0.42, 0.82, 0.38));
        float ndl = dot(N, keyLight) * 0.5 + 0.5;
        float faceShade = mix(0.18, 0.66, smoothstep(0.15, 0.88, ndl));

        vec2 fuv = fract(vUV);
        float border = min(min(fuv.x, 1.0 - fuv.x), min(fuv.y, 1.0 - fuv.y));
        float edgeWire = (1.0 - smoothstep(0.0, 0.062, border));
        float innerGlass = vnoise(vUV * 4.0 + vec2(SpellTime * 0.25, -SpellTime * 0.40));

        vec3 edgeGlow = mix(baseCol * 1.15, vec3(0.88, 0.97, 1.0), 0.52);
        vec3 col = baseCol * faceShade * (0.84 + 0.16 * innerGlass);
        col = mix(col, edgeGlow, clamp(edgeWire * 0.78 + fresnel * 0.44, 0.0, 0.88));
        col *= Intensity;

        float outA = alpha * clamp(0.86 + edgeWire * 0.14 + fresnel * 0.10, 0.0, 1.0);
        if (outA < 0.015) discard;
        fragColor = vec4(col, outA);
        return;
    }

    // =========================================================================
    // MODE 7: ASTRAL_MIRROR — Celestial Reflective Mirror Surface for Total Eclipse 4 Corners!
    // Parallax nocturnal starfield reflection + liquid-silver glass glint + concentric focal ripples + luminous bezel!
    // =========================================================================
    vec2 fuv = fract(vUV);
    vec2 centered = fuv - 0.5;
    float distC = length(centered);
    vec3 R = reflect(-V, N);

    // 1. Parallax cosmic mirror depth (reflects starry night sky + violet eclipse horizon sheen!)
    vec2 reflP = centered * 2.2 + R.xy * 0.55;
    float skyGrad = clamp(0.45 + R.y * 0.55 + centered.y * 0.35, 0.0, 1.0);
    float nebula = fbm(reflP * 2.1 + vec2(SpellTime * 0.12, -SpellTime * 0.09));
    vec3 mirrorBase = mix(vec3(0.04, 0.11, 0.24), vec3(0.14, 0.30, 0.52), skyGrad);
    mirrorBase = mix(mirrorBase, baseCol * 0.58, clamp(nebula * 0.65 + 0.15, 0.0, 0.78));

    // Twinkling parallax starfield reflected inside the mirror glass
    vec2 starGrid = reflP * 9.5 + vec2(0.0, SpellTime * 0.08);
    vec2 sId = floor(starGrid);
    vec2 sUv = fract(starGrid) - 0.5;
    float sRnd = hash21(sId);
    float starPt = step(0.88, sRnd) * exp(-dot(sUv, sUv) * 30.0) * (0.65 + 0.35 * sin(SpellTime * 4.0 + sRnd * 24.0));
    mirrorBase += vec3(0.84, 0.96, 1.0) * starPt * 0.95;

    // 2. Crisp liquid-silver diagonal mirror specular sweep that shifts naturally as the player walks around!
    float diagCoord = fuv.x * 0.70 + fuv.y * 0.52 + R.x * 0.55 - 0.58;
    float glassSweep1 = exp(-pow(diagCoord * 6.5, 2.0)) * 0.52;
    float glassSweep2 = exp(-pow((diagCoord - 0.24) * 14.0, 2.0)) * 0.34;
    vec3 silverSheen = vec3(0.86, 0.96, 1.0) * (glassSweep1 + glassSweep2);

    // 3. Concentric glowing resonance ripples pulsing outward from the beam focal center!
    float wavePhase = fract(distC * 3.4 - SpellTime * 0.90);
    float rippleRing = exp(-pow((wavePhase - 0.5) * 9.5, 2.0)) * (1.0 - smoothstep(0.28, 0.48, distC)) * 0.58;
    float focalGlow = exp(-distC * distC * 22.0) * (0.72 + 0.18 * sin(SpellTime * 6.5));

    // 4. Precision double-line luminous arcane mirror bezel
    float border = min(min(fuv.x, 1.0 - fuv.x), min(fuv.y, 1.0 - fuv.y));
    float outerBezel = 1.0 - smoothstep(0.0, 0.052, border);
    float innerFiligree = exp(-pow((border - 0.095) / 0.010, 2.0)) * 0.78;
    vec3 bezelWhite = mix(baseCol, vec3(0.95, 0.99, 1.0), 0.72);

    vec3 col = mirrorBase + silverSheen;
    col = mix(col, baseCol * 1.15, clamp(rippleRing * 0.65 + fresnel * 0.42, 0.0, 0.78));
    col = mix(col, bezelWhite, clamp(focalGlow * 0.78 + outerBezel * 0.88 + innerFiligree * 0.65, 0.0, 0.94));
    col *= Intensity;

    float outA = alpha * clamp(0.88 + outerBezel * 0.12 + fresnel * 0.10, 0.0, 1.0);
    fragColor = vec4(col, outA);
}

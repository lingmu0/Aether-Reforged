#version 150

uniform float WallTime;
uniform float Eclipse;
uniform vec4 PlayerWallPos;
uniform vec4 Touch0;
uniform vec4 Touch1;
uniform vec4 Touch2;
uniform vec4 Touch3;

in vec3 vRelPos;
in vec2 vWallUV;

out vec4 fragColor;

vec2 evalTouchRipple(vec3 relPos, vec4 touch) {
    float age = touch.w;
    if (age < 0.0 || age > 2.4) return vec2(0.0);
    float dist = length(relPos - touch.xyz);
    float radius = 0.22 + age * 2.45;
    float band = abs(dist - radius);
    float fadeIn = smoothstep(0.0, 0.14, age);
    float env = exp(-band * band * 5.0) * fadeIn * max(0.0, 1.0 - age / 2.4);
    if (env <= 0.002) return vec2(0.0);
    float crest = max(0.0, sin((dist - radius) * 14.0)) * env;
    float ringBand = env * 0.72;
    return vec2(crest, ringBand);
}

void main() {
    // 1. Proximity reveal aura centered smoothly around the player's closest point on the barrier!
    float dPlayer = length(vRelPos - PlayerWallPos.xyz);
    float prox = (1.0 - smoothstep(1.2, 9.2, dPlayer)) * PlayerWallPos.w;

    // 2. Live concentric liquid-water contact ripples expanding across the vertical wall when pressed!
    vec2 r0 = evalTouchRipple(vRelPos, Touch0);
    vec2 r1 = evalTouchRipple(vRelPos, Touch1);
    vec2 r2 = evalTouchRipple(vRelPos, Touch2);
    vec2 r3 = evalTouchRipple(vRelPos, Touch3);
    float ripCrest = clamp(r0.x + r1.x + r2.x + r3.x, 0.0, 1.35);
    float ripEnv   = clamp(r0.y + r1.y + r2.y + r3.y, 0.0, 1.0);

    // Completely invisible when far away and no touch ripples are active!
    float reveal = max(prox, ripEnv * 0.92);
    if (reveal < 0.008) discard;

    // Distances are measured in world blocks. Keep hairlines anti-aliased at oblique angles.
    float x = vWallUV.x;
    float h = vWallUV.y;
    float aa = clamp(length(fwidth(vWallUV)) * 0.45, 0.002, 0.09);
    float fade = 1.0 - smoothstep(4.2, 13.5, h);
    float lane = floor(h / 2.4);
    float signX = mod(lane, 2.0) * 2.0 - 1.0;
    float y = mod(h, 2.4) - 1.2;
    float dx = mod(x + lane * 2.8, 5.6) - 2.8;
    float d = abs(abs(dx) + abs(y) - 0.48);
    float diamond = 1.0 - smoothstep(0.012, 0.032 + aa, d);
    float edge = abs(y) + max(0.0, 0.52 - abs(dx));
    float rail = 1.0 - smoothstep(0.012, 0.024 + aa, edge);
    float tail = fract((signX*x + WallTime*(2.8+0.25*lane))/5.6);
    float trail = pow(tail, 5.0) * rail;
    float glow = exp(-10.0*edge) + exp(-11.0*d);
    float seam = exp(-h*8.0);
    float filament = diamond*0.66 + rail*0.38 + trail + seam;
    vec3 ice = mix(vec3(0.18,0.83,1.0),vec3(0.68,0.29,1.0),Eclipse);
    vec3 gold = vec3(1.0,0.79,0.36);
    vec3 col = mix(ice*0.46, ice, min(1.0,filament+glow));
    col = mix(col,gold,diamond*0.9) + vec3(0.63,0.77,0.96)*(ripCrest+trail);
    float alpha = clamp((prox*(0.075+filament+0.18*glow)+ripEnv*0.22+ripCrest*0.78)*fade,0.0,0.96);
    if (alpha < 0.012) discard;
    fragColor = vec4(col, alpha);
}

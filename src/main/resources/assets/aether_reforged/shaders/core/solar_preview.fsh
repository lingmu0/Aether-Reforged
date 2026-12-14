#version 150

uniform sampler2D Sampler0;
uniform vec4 FogColor;
uniform float FogStart;
uniform float FogEnd;

in vec2 uv;
in vec4 litColor;
in float distanceToEye;
out vec4 fragColor;

void main() {
    vec4 texel = texture(Sampler0, uv) * litColor;
    if (texel.a < 0.1) discard;
    float fog = smoothstep(FogStart, max(FogStart + 0.01, FogEnd), distanceToEye);
    fragColor = vec4(mix(texel.rgb, FogColor.rgb, fog), texel.a);
}

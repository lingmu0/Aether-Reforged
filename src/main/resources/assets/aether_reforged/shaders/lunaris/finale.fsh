#version 150

uniform sampler2D Scene;
uniform sampler2D Depth;
uniform int Pass;
uniform mat4 InverseClip;
uniform vec3 Impact;
uniform vec3 Portal;
uniform vec2 Size;
uniform float Spread;
uniform float Fall;
uniform float Reveal;
uniform float Clock;
uniform float Opening;
in vec2 uv;
in vec3 bary;
flat in float glint;
out vec4 fragColor;

const vec3 ice = vec3(.58,.87,1.);
const vec3 violet = vec3(.34,.18,.85);

vec3 reconstruct(float d) {
    vec4 p = InverseClip * vec4(uv*2.-1., d*2.-1., 1.);
    return p.xyz / max(p.w, .000001);
}

vec2 hash(vec2 p) {
    vec3 q = fract(p.xyx * vec3(.1031,.1030,.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.xx + q.yz) * q.zy);
}

// Distance to the seam between the two nearest seeded facets.
float seam(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    float a = 8., b = 8.;
    for (int i=-1; i<=1; i++) for (int j=-1; j<=1; j++) {
        vec2 k = vec2(i,j);
        vec2 q = k + .12 + .76 * hash(cell+k) - f;
        float d = dot(q,q);
        b = min(b,max(a,d));
        a = min(a,d);
    }
    return sqrt(b) - sqrt(a);
}

float facetEdge() {
    vec3 v = bary / max(fwidth(bary), vec3(.00001));
    return min(min(v.x,v.y),v.z);
}

vec3 fracture(vec3 scene) {
    vec3 p = reconstruct(texture(Depth,uv).r) - Impact;
    vec3 ray = normalize(reconstruct(.5));
    // Map distant sky pixels to a dome so cracks also reach the full moon.
    float sky = smoothstep(100.,140.,length(p));
    vec3 surface = mix(p, ray*115., sky);
    float r = length(surface);
    float body = (1.-smoothstep(1.45,2.25,r))*smoothstep(.018,.095,p.y);
    float progress = clamp(Spread,0.,1.);
    float front = smoothstep(.19,.95,progress);
    float bodyFront = smoothstep(0.,.26,progress);
    float bodyDist = length(p - vec3(0.,.58,0.));
    float show = mix(1.-smoothstep(front*124.-1.,front*124.+.05,r),
                     1.-smoothstep(bodyFront*2.6-.2,bodyFront*2.6+.02,bodyDist),body);
    // Two different scales let the fine porcelain veins escape onto the mirror floor.
    vec2 plane = surface.xz + surface.y*vec2(.33,.65);
    vec2 coord = mix(plane*.113, plane*3.1, body);
    float d = seam(coord + vec2(3.2,8.5));
    float a = atan(plane.y, plane.x + 1.e-6);
    float bend = .66*abs(fract(.091*r+.4*sin(5.*a))-.5)
               + .26*abs(fract(.31*r+.6*sin(8.*a))-.5);
    float spokes = abs(sin(a*8. + bend)) * max(.36,r*.24);
    float fault = min(d,spokes);
    float width = clamp(fwidth(fault)*.74,.009,.074);
    float core = 1.-smoothstep(.002,width+.005,fault);
    float glow = exp(-fault*14.);
    float lead = exp(-abs(r-front*124.)*.53);
    float join = (1.-smoothstep(.0,1.35,facetEdge())) * smoothstep(.75,1.,progress);
    float light = show * (.66 + .30 * lead + .44 * body);
    vec3 result = scene * (1.-.28*progress);
    result += light * (ice * core + violet * glow * .57);
    result += ice * (join * .26 + .18*smoothstep(.96,1.,progress));
    return result;
}

vec3 darkness(vec3 scene) {
    vec3 ray = normalize(reconstruct(.5));
    vec2 n = Portal.xz / max(.001,length(Portal.xz));
    float f = dot(n,ray.xz);
    float dist = length(Portal.xz);
    vec3 hit = ray * (dist / max(.0001, f)) - Portal;
    float y = (hit.y - 1.72 - .055*sin(Clock*.055)) / 1.48;
    float x = dot(hit.xz, vec2(-n.y,n.x));
    float profile = max(0.,cos(clamp(y,-1.,1.)*1.570796));
    float ripple = .014*sin(15.*y+Clock*.11) + .009*sin(25.*y-Clock*.084);
    float slit = abs(x) - profile*(.30+ripple);
    float edge = length(vec2(slit, max(0.,abs(y)-1.)));
    float pulse = .84 + .16*sin(Clock*.067);
    float thickness = clamp(.009 + dist/Size.y, .01,.06);
    float crest = exp(-edge/thickness);
    float mist = exp(-edge*5.4);
    float halo = exp(-2.9*length(vec2(x, max(0.,abs(y)-.55))));
    vec3 faint = ice*(.32*crest + .071*mist) + vec3(.11,.19,.34)*halo*.49;
    faint += vec3(.025,.065,.12)*profile*(1.-smoothstep(-.08,.01,slit));
    faint *= pulse*smoothstep(.0,.08,f)*smoothstep(.0,1.,Reveal);
    // Allow the physical chest, key and shards to be seen up close in the rift's dim light.
    vec3 p = reconstruct(texture(Depth,uv).r) - Portal;
    float local = (1.-smoothstep(3.,6.,dist))*(1.-smoothstep(2.6,3.25,length(p)));
    vec3 dark = faint + local*scene*vec3(.39,.46,.62);
    float window = (1.-smoothstep(1.,1.55,abs(x))) * (1.-smoothstep(1.12,1.4,abs(y)));
    return mix(dark,scene,window*smoothstep(0.,.24,Opening));
}

void main() {
    vec3 scene = texture(Scene,uv).rgb;
    if (Pass == 0) {
        fragColor = vec4(fracture(scene),1.);
    } else if (Pass == 1) {
        float edge = exp(-facetEdge()*.95);
        vec3 silver = scene*(1.-.34*Fall) + ice*(edge*(.42+glint)+glint*.27);
        fragColor = vec4(silver*(1.-smoothstep(.46,1.,Fall)),1.);
    } else {
        fragColor = vec4(darkness(scene),1.);
    }
}

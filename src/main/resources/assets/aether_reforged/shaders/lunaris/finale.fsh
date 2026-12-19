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
in vec2 uv;
in vec3 bary;
in float layer;
in float stress;
flat in int face;
flat in float glint;
out vec4 fragColor;

const vec3 ice = vec3(.58,.87,1.);
const vec3 violet = vec3(.34,.18,.85);

vec3 reconstruct(float d) {
    vec4 p = InverseClip * vec4(uv*2.-1., d*2.-1., 1.);
    return p.xyz / max(p.w, .000001);
}

// The walking / damage transform can translate the eye in the projection matrix.
// Unproject the entire viewing line, not a direction from the world origin.
vec3 eyeOffset() {
    vec4 eye = InverseClip[2];
    return eye.xyz / eye.w;
}

vec3 viewRay(vec3 eye) {
    vec4 farPoint = InverseClip * vec4(uv*2.-1.,1.,1.);
    return normalize(farPoint.xyz - farPoint.w*eye);
}

vec2 hash(vec2 p) {
    vec3 q = fract(p.xyx * vec3(.1031,.1030,.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.xx + q.yz) * q.zy);
}

// Distance to the seam between the two nearest seeded facets.
float seam(vec2 p, out vec2 tilt) {
    tilt = vec2(0.);
    vec2 cell = floor(p);
    vec2 f = fract(p);
    float a = 8., b = 8.;
    for (int i=-1; i<=1; i++) for (int j=-1; j<=1; j++) {
        vec2 k = vec2(i,j);
        vec2 seed = hash(cell+k);
        vec2 q = k + .12 + .76 * seed - f;
        float d = dot(q,q);
        if (d < a) tilt = seed*2.-1.;
        b = min(b,max(a,d));
        a = min(a,d);
    }
    return sqrt(b) - sqrt(a);
}

float facetEdge() {
    vec3 v = bary / max(fwidth(bary), vec3(.00001));
    return min(min(v.x,v.y),v.z);
}

// Joined, straight segments keep a vein in place while its tip advances.
float zigzag(float t, float seed) {
    vec2 node = vec2(floor(t),seed);
    return mix(hash(node).x,hash(node+vec2(1.,0.)).x,fract(t))*2.-1.;
}

// The growing tip and the dimmer line behind it share a fixed path.
float vein(float d, float arrival, float progress) {
    float age = progress - arrival;
    float aa = clamp(fwidth(d)*.78,.004,.09);
    d = abs(d);
    float core = 1.-smoothstep(.002,aa+.006,d);
    float lit = smoothstep(-.012,.032,age);
    float tip = 1.-smoothstep(.03,.10,age);
    return lit * ((.68 + .32*tip)*core + .19*exp(-d*26.));
}

vec3 fracture(vec3 scene) {
    vec3 eye = eyeOffset();
    vec3 ray = viewRay(eye);
    float depth = texture(Depth,uv).r;
    vec3 p = reconstruct(depth) - Impact;
    // Intersect the same arena-centred shell for every camera, including the horizon
    // where the water depth ends. Unroll its arc onto the edge of the mirror floor.
    const float radius = 78.;
    vec3 origin = eye - Portal;
    float b = dot(origin,ray);
    float rim = -b + sqrt(max(0.,b*b + radius*radius - dot(origin,origin)));
    vec3 offset = Impact - Portal;
    vec3 surface = p + offset;
    bool dome = depth >= .999999 || length(surface) > radius;
    if (dome) surface = origin + ray*rim;
    float radial = length(surface.xz);
    float elevation = dome ? atan(max(0.,surface.y),max(.001,radial)) : 0.;
    vec2 ground = dome ? surface.xz*(radius/max(.001,radial)) : surface.xz;
    vec2 plane = ground*(1.+elevation) - offset.xz;

    // Only the long impact cracks follow the arc. Their staggered tips stop
    // below the crown, before azimuth becomes singular.
    float progress = clamp(Spread,0.,1.);
    float r = length(plane);
    float a = atan(plane.y,plane.x+.00001);
    float groundRun = length(ground-offset.xz) / (radius+length(offset.xz));
    float arc = pow(elevation/1.5707963,.76);
    const float stems = 11.;
    const float spacing = 6.2831853/stems;
    float stem = floor(a/spacing+.5);
    float seed = mod(stem,stems);
    vec2 choice = hash(vec2(seed,41.));
    float end = .43+.63*choice.y;
    float reach = 1.-smoothstep(end-.22,end,elevation);
    float arrival = .13 + groundRun*(.27+.095*choice.x) + arc*(.36+.12*choice.x);
    float bend = zigzag(r*.086,seed) + .35*zigzag(r*.31,seed+17.);
    float across = (a-stem*spacing)*r + bend*min(.15*r,5.);
    float trunk = vein(across*.14,arrival,progress);
    float run = mod(r+seed*11.,36.);
    float fork = across * (choice.y<.5 ? -1. : 1.) - run*(.48+.16*choice.x);
    float twig = vein(fork*.17,arrival+.004*run,progress);
    twig *= (1.-smoothstep(9.,19.,run))*smoothstep(7.,25.,r);

    // Stereographic coordinates are continuous at the zenith. The dome and
    // its reflection share the same glass panes all along the waterline.
    vec2 sheet = surface.xz/(1.+max(0.,surface.y)/radius);
    vec2 pane, bodyPane;
    float gap = seam(sheet*.057+vec2(3.2,8.5),pane);
    float travel = mix(groundRun, .81, smoothstep(.1,1.,elevation));
    float webTime = .19 + travel*.34 + arc*.40 + .041*sin(dot(sheet,vec2(.097,.078)));
    float web = vein(gap,webTime,progress);
    float mainCrack = reach*max(trunk,.58*twig);
    float split = smoothstep(.77+.085*webTime+.105*stress,.945+.065*stress,progress);
    float network = max(mainCrack,(.55-.20*split)*web);
    float body = (1.-smoothstep(1.45,2.25,length(p)))*smoothstep(.018,.095,p.y);
    float bodyTime = length(p-vec3(0.,.58,0.))*.094;
    float porcelain = vein(seam((p.xz+p.y*vec2(.33,.65))*1.95+vec2(3.2,8.5),bodyPane),
                           bodyTime,progress);
    float light = mix(network,porcelain,body);

    // The first split exposes a bevel. Slightly different slopes on either
    // side refract the captured scene and catch a moving silver reflection.
    float glass = mix(smoothstep(-.02,.095,progress-webTime),smoothstep(-.01,.06,progress-bodyTime),body);
    glass = max(glass,smoothstep(.0,.14,light));
    vec2 slope = mix(pane,bodyPane,body);
    float lip = light*(1.-smoothstep(.32,.9,light));
    vec2 shift = slope * (.007*glass+.016*lip) * vec2(Size.y/Size.x,1.);
    vec3 through = texture(Scene,uv+shift).rgb;
    through.rb = vec2(texture(Scene,uv+shift*1.12).r,texture(Scene,uv+shift*.88).b);
    float stripe = dot(ray,vec3(.82,.38,.16)) + dot(slope,vec2(.13,.20)) + .64*progress-.4;
    float glint = exp(-abs(stripe)*14.) + .33*exp(-abs(stripe-.11)*39.);
    float facet = .035+.036*slope.y+.018*slope.x;
    vec3 silver = through*vec3(.79,.86,.97) + ice*(facet+.155*glint);
    vec3 tint = mix(violet,ice,smoothstep(.018,.61,light));
    // Extend the existing fracture front onto the real shard boundaries.
    // Keep the fine cuts dimmer than the primary cracks until they separate.
    float hairline = exp(-1.7*facetEdge()) * split * (1.-.68*stress);
    return mix(scene,silver,glass)*(1.-.14*progress-.38*lip) + tint*light + ice*(.25*hairline);
}

vec3 darkness(vec3 scene) {
    // The original 3D rift renders on top, using the same geometry during exit.
    vec3 p = reconstruct(texture(Depth,uv).r) - Portal;
    float local = (1.-smoothstep(3.,6.,length(Portal.xz)))*(1.-smoothstep(2.6,3.25,length(p)));
    return smoothstep(0.,1.,Reveal)*local*scene*vec3(.39,.46,.62);
}

void main() {
    vec3 scene = texture(Scene,uv).rgb;
    if (Pass == 0) {
        fragColor = vec4(fracture(scene),1.);
    } else if (Pass == 1) {
        float edge = exp(-facetEdge()*.95)*smoothstep(0.,.07,Fall);
        vec3 silver = scene*(1.-.34*Fall) + ice*(edge*(.42+glint)+glint*.27);
        if (face == 1) {
            silver = scene.bgr*vec3(.32,.43,.62) + ice*(.12+glint*.45+edge*.55);
        } else if (face == 2) {
            float bevel = pow(abs(2.*layer-1.),4.);
            silver = scene*vec3(.07,.16,.26) + ice*(.10+.46*bevel+.50*glint);
        }
        fragColor = vec4(silver*(1.-smoothstep(.46,1.,Fall)),1.);
    } else {
        fragColor = vec4(darkness(scene),1.);
    }
}

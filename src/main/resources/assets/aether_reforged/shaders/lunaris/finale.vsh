#version 150

uniform int Pass;
uniform float Fall;
uniform vec2 Size;
out vec2 uv;
out vec3 bary;
flat out float glint;

vec2 random2(vec2 p) {
    vec3 q = fract(p.xyx * vec3(.1031,.1030,.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.xx + q.yz) * q.zy);
}

// Neighbours share the same perturbed corners. The outer row extends beyond the frame.
vec2 knot(vec2 index) {
    return (index + (random2(index + 91.) - .5) * .78 - .5) / vec2(15., 9.);
}

void main() {
    int id = gl_VertexID;
    bary = vec3(0.);
    bary[id % 3] = 1.;
    glint = 0.;
    if (Pass == 2) {
        uv = vec2(id == 1 ? 2. : 0., id == 2 ? 2. : 0.);
        gl_Position = vec4(uv * 2. - 1., 0., 1.);
        return;
    }
    vec2 cell = vec2((id / 6) % 16, id / 96);
    vec2 x = vec2(1,0), y = vec2(0,1);
    if (random2(cell + 23.).x < .5) {
        cell += x;
        x = -x;
    }
    vec2 a = knot(cell + x);
    vec2 b = knot(cell + y);
    vec2 c = knot(cell + (id % 6 < 3 ? vec2(0) : x+y));
    uv = id % 3 == 0 ? a : (id % 3 == 1 ? b : c);
    vec2 pos = uv * 2. - 1.;
    if (Pass == 1) {
        vec2 center = (a+b+c)/3.;
        vec2 seed = random2(floor(center * 1451.));
        vec2 metric = vec2(Size.x/Size.y, 1.);
        float t = pow(clamp(Fall, 0., 1.), 1.2);
        vec3 local = vec3((uv-center)*metric,0.);
        vec3 axis = normalize(vec3(seed * 2. - 1., .27));
        float angle = t * (2.8 + 5.3 * seed.y);
        vec3 spin = local * cos(angle) + cross(axis,local) * sin(angle)
                  + axis * dot(axis,local) * (1.-cos(angle));
        float depth = max(.45, 1. + spin.z + (seed.x - .4)*t);
        vec2 velocity = (center-.5)*.75 + (seed-.5)*vec2(.82,.9);
        velocity.y += .18;
        vec2 travel = velocity*t - vec2(0., (1.35 + 1.1*seed.x)*t*t);
        pos = (center + travel + spin.xy / (depth*metric))*2.-1.;
        glint = pow(abs(sin(angle)), 5.) * (.35+.65*seed.x);
    }
    gl_Position = vec4(pos, 0., 1.);
}

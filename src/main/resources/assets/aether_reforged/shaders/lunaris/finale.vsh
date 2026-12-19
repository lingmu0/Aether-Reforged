#version 150

uniform int Pass;
uniform float Fall;
uniform vec2 Size;
out vec2 uv;
out vec3 bary;
out float layer;
out float stress;
flat out int face;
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

vec3 rotateShard(vec3 p, vec3 axis, float angle) {
    return p*cos(angle) + cross(axis,p)*sin(angle) + axis*dot(axis,p)*(1.-cos(angle));
}

void main() {
    int id = gl_VertexID;
    bary = vec3(0.);
    bary[id % 3] = 1.;
    glint = 0.;
    layer = 0.;
    stress = 0.;
    face = 0;
    if (Pass == 2) {
        uv = vec2(id == 1 ? 2. : 0., id == 2 ? 2. : 0.);
        gl_Position = vec4(uv * 2. - 1., 0., 1.);
        return;
    }

    // Use these exact front triangles for the last hairline cracks before
    // the sheet breaks into prisms with two caps and three pairs of sides.
    int shard = Pass == 0 ? id / 3 : id / 24;
    int vertex = id % 24;
    vec2 cell = vec2((shard / 2) % 16, shard / 32);
    vec2 x = vec2(1,0), y = vec2(0,1);
    if (random2(cell + 23.).x < .5) {
        cell += x;
        x = -x;
    }
    vec2 corners[3];
    corners[0] = knot(cell + x);
    corners[1] = knot(cell + y);
    corners[2] = knot(cell + (shard % 2 == 0 ? vec2(0) : x+y));
    if (Pass == 0) {
        uv = corners[id % 3];
        // Each shared corner starts one continuous split across adjacent panes.
        stress = random2(uv * 37. + 4.).x;
        gl_Position = vec4(uv * 2. - 1., 0., 1.);
        return;
    }
    vec2 center = (corners[0]+corners[1]+corners[2])/3.;
    vec2 seed = random2(floor(center * 1451.));
    vec2 metric = vec2(Size.x/Size.y, 1.);
    float t = pow(clamp(Fall, 0., 1.), 1.2);
    vec3 axis = normalize(vec3(seed * 2. - 1., .27));
    float angle = t * (2.8 + 5.3 * seed.y);
    if (vertex < 6) {
        face = vertex / 3;
        layer = float(face);
        uv = corners[vertex % 3];
        glint = pow(abs(sin(angle)), 5.) * (.35+.65*seed.x);
    } else {
        face = 2;
        int side = vertex / 6 - 1;
        vec2 a = corners[side], b = corners[(side+1) % 3];
        int k = vertex % 6;
        // A0 B0 B1 / A0 B1 A1
        uv = (k == 0 || k == 3 || k == 5) ? a : b;
        layer = (k == 2 || k >= 4) ? 1. : 0.;
        vec2 tangent = normalize((b-a)*metric);
        vec3 normal = rotateShard(vec3(-tangent.y,tangent.x,0.),axis,angle);
        glint = pow(abs(dot(normal,normalize(vec3(-.46,.72,.52)))), 4.);
    }
    float thickness = mix(.0055,.009,seed.y) * smoothstep(0.,.085,Fall);
    vec3 local = vec3((uv-center)*metric,(layer-.5)*thickness);
    vec3 spin = rotateShard(local,axis,angle);
    float depth = 1. + spin.z + (seed.x - .4)*t;
    vec2 velocity = (center-.5)*.75 + (seed-.5)*vec2(.82,.9);
    velocity.y += .18;
    vec2 travel = velocity*t - vec2(0.,(1.35 + 1.1*seed.x)*t*t);
    vec2 pos = (center+travel)*2.-1.;
    gl_Position = vec4(pos*depth + 2.*spin.xy/metric, .72*(depth-1.), depth);
}

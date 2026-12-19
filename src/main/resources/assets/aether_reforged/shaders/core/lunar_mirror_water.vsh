#version 150

in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec2 CamXZMod;

out vec3 vRelPos;
out vec2 vWorldXZ;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vRelPos = Position;
    vWorldXZ = CamXZMod + Position.xz;
}

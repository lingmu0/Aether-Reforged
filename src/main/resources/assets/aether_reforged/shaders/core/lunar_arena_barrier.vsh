#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 vRelPos;
out vec2 vWallUV;

void main() {
    vRelPos = Position;
    vWallUV = UV0;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}

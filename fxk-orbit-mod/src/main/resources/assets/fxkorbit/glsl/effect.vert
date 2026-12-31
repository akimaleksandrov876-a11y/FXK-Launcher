in vec3 Position;
in vec4 Color;
uniform mat4 View;
uniform mat4 Projection;
out vec4 rgba;
#ifdef TEXTURED
in vec2 UV;
out vec2 uv;
#endif

void main() {
    gl_Position = Projection * (View * vec4(Position, 1.0));
    rgba = Color;
#ifdef TEXTURED
    uv = UV;
#endif
}

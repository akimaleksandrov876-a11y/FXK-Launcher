in vec3 Position;
in vec2 UV;
in float Shape;
in vec4 Color;
uniform mat4 Transform;
uniform mat4 Inverse;
out vec2 uv;
out vec3 p;
out vec4 paint;
flat out int shape;
void main() {
    uv = UV;
    paint = Color;
    shape = int(Shape);
    p = Position;
    gl_Position = Transform * vec4(Position,1.0);
    if (shape == 10) {
        gl_Position = vec4(UV,1.0,1.0);
        p = (Inverse * gl_Position).xyz;
    }
}

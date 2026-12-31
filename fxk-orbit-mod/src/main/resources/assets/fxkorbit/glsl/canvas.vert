in vec2 Position;
in vec2 Local;
in vec4 Shape;
in vec4 Bounds;
in vec4 Color;
uniform vec4 Layout;
out vec2 point;
out vec2 uv;
out vec4 paint;
flat out vec4 shape;
flat out vec4 clipRect;

void main() {
    point = Position;
    uv = Local;
    paint = Color;
    shape = Shape;
    clipRect = Bounds;
    gl_Position = vec4(Position * Layout.xy + Layout.zw, 0.0, 1.0);
}

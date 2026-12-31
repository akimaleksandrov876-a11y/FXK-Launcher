in vec4 rgba;
uniform vec4 Tint;
out vec4 pixel;
#ifdef TEXTURED
uniform sampler2D Image;
in vec2 uv;
#endif

void main() {
    vec4 paint = rgba;
#ifdef TEXTURED
    paint *= texture(Image, uv);
#endif
    if (paint.a <= 0.0) discard;
    pixel = paint * Tint;
}

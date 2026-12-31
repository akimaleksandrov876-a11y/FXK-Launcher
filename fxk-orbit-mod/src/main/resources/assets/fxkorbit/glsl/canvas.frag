in vec2 point;
in vec2 uv;
in vec4 paint;
flat in vec4 shape;
flat in vec4 clipRect;
uniform sampler2D Font;
uniform float Opacity;
uniform float Clock;
out vec4 pixel;

float ridge(float x) {
    return 0.53 * sin(x) + 0.22 * sin(2.9*x + 1.2) + 0.13 * sin(5.7*x)
        + 0.05 * sin(12.7*x - 0.5) + 0.03 * sin(27.0*x) + 0.02 * sin(48.0*x);
}

// Animated miniature of an alpine lake. Only the preview rectangle evaluates this material.
vec3 landscape(vec2 p, vec3 accent) {
    float time = Clock * 0.12;
    float x = p.x * 2.0 - 1.0;
    float y = p.y;
    vec3 night = vec3(0.038, 0.046, 0.115);
    vec3 haze = mix(accent, vec3(1.0, 0.66, 0.71), 0.38);
    vec3 color = mix(night, accent * vec3(0.56, 0.44, 0.76), smoothstep(-0.21, 0.72, y));
    color += haze * 0.74 * exp(-4.0*abs(y - 0.82) - 1.6*x*x);
    // Two translucent, wind-swept bands of light.
    float band = y - 0.29 - 0.11*sin(x*3.1 + time) - 0.18*x;
    color += accent * (0.12 + 0.1*sin(x*6.0 - time)) * exp(-9.0*abs(band));
    color += vec3(0.06, 0.13, 0.15) * exp(-13.0*abs(band + 0.1 + 0.18*x));
    float back = 0.73 - abs(x)*0.32 + 0.13*ridge(x*10.7 + time*0.15);
    float mid = 0.80 - abs(x)*0.25 + 0.12*ridge(x*7.2 + time*0.24 + 5.0);
    float near = 0.865 - abs(x)*0.21 + 0.08*ridge(x*8.2 + time*0.37 + 10.0);
    color = mix(color, accent*0.39 + vec3(0.03,0.01,0.06), smoothstep(back, back+0.008, y));
    color = mix(color, accent*0.22 + night*0.54, smoothstep(mid, mid+0.008, y));
    color = mix(color, accent*0.06 + night*0.86, smoothstep(near, near+0.008, y));
    float ripple = sin(y*328.0 + time*7.0) * sin(y*83.0 - time);
    vec3 reflection = night + accent * (0.11 + 0.41*exp(-6.0*abs(x + ripple*0.14))) * (0.8+0.42*ripple);
    color = mix(color, reflection, smoothstep(0.86,0.87,y));
    return color * (1.0 - 0.28*x*x);
}

void main() {
    if (any(lessThan(point, clipRect.xy)) || any(greaterThanEqual(point, clipRect.zw))) discard;
    vec4 result = paint;
    if (shape.w == -1.0) {
        result.a *= clamp(texture(Font, uv).r * 1.15 - 0.06, 0.0, 1.0);
    } else if (shape.w != -2.0) {
        vec2 q = abs(uv) - shape.xy + shape.z;
        float d = length(max(q, vec2(0.0))) + min(max(q.x, q.y), 0.0) - shape.z;
        if (shape.w < -3.0) {
            float blur = max(0.0, d) / shape.w;
            result.a *= exp(-1.72 * blur * blur);
        } else {
            float aa = max(0.0001, fwidth(d));
            if (shape.w > 0.0) d = abs(d + shape.w*0.5) - shape.w*0.5;
            if (shape.w == -3.0) result.rgb = landscape(uv/(shape.xy*2.0) + 0.5, paint.rgb);
            result.a *= clamp(0.5 - d / aa, 0.0, 1.0);
        }
    }
    pixel = vec4(result.rgb, result.a * Opacity);
}

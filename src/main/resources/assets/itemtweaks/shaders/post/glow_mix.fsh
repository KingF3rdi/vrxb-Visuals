#version 330

uniform sampler2D LineSampler;
uniform sampler2D NearSampler;
uniform sampler2D FarSampler;
uniform sampler2D MaskSampler;

layout(std140) uniform GlowConfig {
    vec4 Primary;   // rgb, mode: 0 entity color, 1 gradient, 2 rainbow
    vec4 Secondary; // rgb, animation speed
    vec4 Shape;     // intensity, radius px, inner, outer
    vec4 Line;      // thickness px, opacity, taps, time
};

in vec2 texCoord;

out vec4 fragColor;

vec3 hue(float h) {
    return clamp(abs(fract(h + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
}

vec3 tint(vec3 entity) {
    if (Primary.w > 1.5) {
        return mix(hue(Line.w * abs(Secondary.w) * 0.25 + texCoord.y * 0.6), vec3(1.0), 0.12);
    }
    if (Primary.w > 0.5) {
        float t = 0.5 + 0.5 * sin(texCoord.y * 9.0 - Line.w * abs(Secondary.w) * 2.0);
        return mix(Primary.rgb, Secondary.rgb, t);
    }
    return entity;
}

// Outline, then two glow layers: a tight bright one and a wide soft one. Falloff is exponential, so the glow
// fades out evenly instead of ending in a hard ring, and it never covers the model itself.
void main() {
    vec4 line = texture(LineSampler, texCoord);
    vec4 near = texture(NearSampler, texCoord);
    vec4 far = texture(FarSampler, texCoord);
    float inside = texture(MaskSampler, texCoord).a;
    vec3 entity = far.a > 0.001 ? far.rgb / far.a : (near.a > 0.001 ? near.rgb / near.a : Primary.rgb);
    vec3 color = tint(entity);

    float intensity = Shape.x;
    float glow = 1.0 - exp(-(near.a * 1.6 + far.a * 1.1) * 2.2 * intensity);
    float outer = glow * Shape.w * (1.0 - inside) * (Secondary.w < 0.0 ? 0.85 : 0.6);
    bool pure = Secondary.w < 0.0; // one solid color: no white in the line, no tint over the model
    float inner = pure ? 0.0 : (1.0 - near.a) * inside * Shape.z * 0.45 * intensity;
    float edge = line.a * Line.y;

    // liquid line (line.r streak, line.g rim) laid over a light aura, so the aura shows through the line
    vec3 lineColor = pure ? color : mix(mix(color, vec3(1.0), line.g * 0.3), vec3(1.0), line.r * 0.4);
    float aura = max(outer, inner);
    float alpha = edge + aura * (1.0 - edge);
    vec3 rgb = alpha > 0.001 ? (lineColor * edge + color * aura * (1.0 - edge)) / alpha : color;
    fragColor = vec4(rgb, clamp(alpha, 0.0, 1.0));
}

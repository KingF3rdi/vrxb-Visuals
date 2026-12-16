#version 330

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform GlowConfig {
    vec4 Primary;
    vec4 Secondary;
    vec4 Shape;
    vec4 Line;
};

in vec2 texCoord;

out vec4 fragColor;

// The outline just outside the silhouette, shaded like a tube of glowing liquid: a see-through body, a bright
// streak along the middle and lighter rims. Coverage falls off over half a pixel (anti-aliased edge).
// Output: r = streak, g = rim, b unused, a = coverage times the body opacity.
void main() {
    float thickness = Line.x;
    float center = texture(InSampler, texCoord).a;
    if (thickness <= 0.01 || center > 0.5) {
        fragColor = vec4(0.0);
        return;
    }
    vec2 texel = 1.0 / InSize;
    float cover = 0.0;
    float nearest = 99.0;
    int reach = int(ceil(thickness + 0.5));
    for (int x = -5; x <= 5; x++) {
        for (int y = -5; y <= 5; y++) {
            if (abs(x) > reach || abs(y) > reach) {
                continue;
            }
            float a = texture(InSampler, texCoord + vec2(x, y) * texel).a;
            float d = length(vec2(x, y));
            cover = max(cover, a * clamp(thickness + 0.5 - d, 0.0, 1.0));
            if (a > 0.5) {
                nearest = min(nearest, d);
            }
        }
    }
    // 0 at the silhouette, 1 at the outer edge of the line
    float t = clamp((nearest - 0.5) / max(thickness, 1.0), 0.0, 1.0);
    float streak = exp(-pow((t - 0.42) / 0.2, 2.0));
    float rim = smoothstep(0.7, 1.0, t) * 0.7 + (1.0 - smoothstep(0.0, 0.25, t)) * 0.45;
    // thin lines have no room for the tube shading; they stay solid
    float liquid = Secondary.w < 0.0 ? 0.0 : smoothstep(1.2, 3.0, thickness); // pure color: a solid line
    float body = mix(1.0, clamp(0.38 + streak * 0.5 + rim * 0.4, 0.0, 1.0), liquid);
    fragColor = vec4(streak * liquid, rim * liquid, 0.0, cover * (1.0 - center) * body);
}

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

// A crisp outline just outside the silhouette. Coverage falls off over half a pixel at the chosen
// thickness, which anti-aliases the edge instead of stepping it.
void main() {
    float thickness = Line.x;
    if (thickness <= 0.01) {
        fragColor = vec4(0.0);
        return;
    }
    vec2 texel = 1.0 / InSize;
    float center = texture(InSampler, texCoord).a;
    float cover = 0.0;
    vec3 color = vec3(0.0);
    float weight = 0.0;
    int reach = int(ceil(thickness + 0.5));
    for (int x = -4; x <= 4; x++) {
        for (int y = -4; y <= 4; y++) {
            if (abs(x) > reach || abs(y) > reach) {
                continue;
            }
            vec4 s = texture(InSampler, texCoord + vec2(x, y) * texel);
            float d = length(vec2(x, y));
            float k = s.a * clamp(thickness + 0.5 - d, 0.0, 1.0);
            cover = max(cover, k);
            color += s.rgb * s.a;
            weight += s.a;
        }
    }
    color = weight > 0.0 ? color / weight : vec3(0.0);
    fragColor = vec4(color, cover * (1.0 - center));
}

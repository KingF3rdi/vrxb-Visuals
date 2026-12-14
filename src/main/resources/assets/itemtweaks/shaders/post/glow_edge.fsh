#version 330

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

in vec2 texCoord;

out vec4 fragColor;

// A two-texel-wide edge around each silhouette, colored from the neighbours that are inside it.
void main() {
    vec2 texel = 1.0 / InSize;
    vec4 center = texture(InSampler, texCoord);
    vec3 color = vec3(0.0);
    float weight = 0.0;
    float edge = 0.0;
    for (int x = -2; x <= 2; x++) {
        for (int y = -2; y <= 2; y++) {
            if (x * x + y * y > 5) {
                continue;
            }
            vec4 s = texture(InSampler, texCoord + vec2(x, y) * texel);
            edge = max(edge, abs(s.a - center.a));
            color += s.rgb * s.a;
            weight += s.a;
        }
    }
    color = weight > 0.0 ? color / weight : vec3(0.0);
    float rim = smoothstep(0.2, 0.85, edge);
    fragColor = vec4(color, rim * (1.0 - center.a));
}

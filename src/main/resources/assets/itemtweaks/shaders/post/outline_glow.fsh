#version 330

// Glowing outline: a crisp line on the silhouette's edge with a hot core, plus a soft halo outside the body.
// In   = the entity_outline mask (outline color where an entity is, transparent elsewhere)
// Edge = the sobel edge of that mask
// Glow = the mask blurred wide; its rgb / alpha is the outline color again
uniform sampler2D InSampler;
uniform sampler2D EdgeSampler;
uniform sampler2D GlowSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform GlowConfig {
    float Strength;
    float Core;
};

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 mask = texture(InSampler, texCoord);
    vec4 edge = texture(EdgeSampler, texCoord);
    vec4 glow = texture(GlowSampler, texCoord);

    vec3 color = glow.a > 0.0005 ? glow.rgb / glow.a : vec3(0.0);
    float halo = clamp(glow.a * Strength, 0.0, 1.0) * (1.0 - mask.a);
    halo = halo * halo * (3.0 - 2.0 * halo);
    float line = clamp(edge.a * 1.4, 0.0, 1.0);

    float alpha = max(line, halo);
    vec3 hot = mix(color, vec3(1.0), Core);
    vec3 rgb = mix(color, hot, alpha > 0.0005 ? line / alpha : 0.0);
    fragColor = vec4(rgb, alpha);
}

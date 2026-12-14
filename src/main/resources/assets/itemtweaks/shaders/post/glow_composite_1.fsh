#version 330

uniform sampler2D EdgeSampler;
uniform sampler2D GlowSampler;
uniform sampler2D MaskSampler;

in vec2 texCoord;

out vec4 fragColor;

// A see-through colored bloom with a thin white highlight, like the liquid glass HUD.
void main() {
    vec4 edge = texture(EdgeSampler, texCoord);
    vec4 glow = texture(GlowSampler, texCoord);
    float inside = texture(MaskSampler, texCoord).a;
    float glowAlpha = max(glow.a, 0.0);
    vec3 glowColor = glowAlpha > 0.001 ? glow.rgb / max(glowAlpha, 0.001) : edge.rgb;
    vec3 glass = mix(glowColor, vec3(1.0), 0.32);
    float rim = smoothstep(0.12, 0.7, edge.a);
    float bloom = pow(clamp(glowAlpha * 1.55, 0.0, 1.0), 0.8);
    bloom *= smoothstep(0.04, 0.22, glowAlpha);
    float outside = 1.0 - inside;
    float alpha = max(rim * 0.62, bloom * 0.4) * outside;
    vec3 color = mix(glass, vec3(1.0), rim * 0.7);
    fragColor = vec4(color, alpha);
}

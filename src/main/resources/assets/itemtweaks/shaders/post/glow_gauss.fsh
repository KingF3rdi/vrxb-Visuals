#version 330

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform BlurConfig {
    vec2 BlurDir;
    float Radius; // multiplier on the glow radius setting, so the inner and outer layer share one slider
};

layout(std140) uniform GlowConfig {
    vec4 Primary;   // rgb, mode
    vec4 Secondary; // rgb, speed
    vec4 Shape;     // intensity, radius px, inner, outer
    vec4 Line;      // thickness px, opacity, taps, time
};

in vec2 texCoord;

out vec4 fragColor;

// Separable Gaussian. Taps are spread over the radius and read with bilinear filtering, so a wide glow
// stays smooth (no box-blur squares) at a fixed cost per pixel.
void main() {
    float radius = max(Radius * Shape.y, 1.0);
    float taps = clamp(Line.z, 4.0, 24.0);
    float spacing = max(radius / taps, 1.0);
    int n = int(min(taps, ceil(radius / spacing)));
    float sigma = radius * 0.5;
    vec2 dir = BlurDir / InSize;
    vec4 sum = texture(InSampler, texCoord);
    float total = 1.0;
    for (int i = 1; i <= 24; i++) {
        if (i > n) {
            break;
        }
        float d = float(i) * spacing;
        float w = exp(-0.5 * d * d / (sigma * sigma));
        sum += (texture(InSampler, texCoord + dir * d) + texture(InSampler, texCoord - dir * d)) * w;
        total += 2.0 * w;
    }
    fragColor = sum / total;
}

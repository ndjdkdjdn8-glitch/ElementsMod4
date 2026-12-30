#version 150

uniform sampler2D DiffuseSampler;
in vec2 texCoord;
in vec2 oneTexel;
out vec4 fragColor;

// How much a pixel glows: bright and blue or purple
vec3 glow(vec2 uv) {
    vec3 c = texture(DiffuseSampler, uv).rgb;
    float mask = smoothstep(0.55, 0.95, c.b) * smoothstep(0.0, 0.25, c.b - c.g * 0.8);
    return c * mask;
}

void main() {
    vec2 centre = texCoord - 0.5;
    float edge = dot(centre, centre);

    // Chromatic aberration, only towards the edges
    vec2 shift = centre * edge * 0.012;
    vec3 color = vec3(texture(DiffuseSampler, texCoord + shift).r,
                      texture(DiffuseSampler, texCoord).g,
                      texture(DiffuseSampler, texCoord - shift).b);

    // Bloom
    vec3 bloom = vec3(0.0);
    for (int ring = 1; ring <= 3; ring++) {
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.785398 + float(ring) * 0.4;
            bloom += glow(texCoord + vec2(cos(a), sin(a)) * oneTexel * float(ring) * 4.0) / float(ring);
        }
    }
    color += bloom * 0.11;

    // Colour grade: cool violet shadows, a little more contrast
    float luma = dot(color, vec3(0.299, 0.587, 0.114));
    color = mix(vec3(luma), color, 0.88);
    color = mix(color * vec3(0.82, 0.80, 1.18), color, smoothstep(0.1, 0.6, luma));
    color = (color - 0.5) * 1.08 + 0.5;

    // Vignette
    color *= 1.0 - smoothstep(0.12, 0.55, edge) * 0.55;
    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}

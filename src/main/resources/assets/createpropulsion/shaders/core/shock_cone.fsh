#version 150

in vec2 texCoord0;
in vec4 vertexColor;
uniform float Time;
out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(cell), hash(cell + vec2(1, 0)), f.x),
               mix(hash(cell + vec2(0, 1)), hash(cell + vec2(1)), f.x), f.y);
}

void main() {
    float angle = texCoord0.x * 6.2831853;
    float t = texCoord0.y;
    vec2 radial = vec2(cos(angle), sin(angle));
    vec2 p = radial * (6.0 + 3.0 * t) - vec2(Time * 1.5, Time * 0.6);
    float vapor = noise(p) * 0.65 + noise(p * 3.8 + Time) * 0.35;
    float alpha;
    if (vertexColor.r > 0.5) {
        float edge = abs(t - 0.52 - (vapor - 0.5) * 0.06);
        alpha = 0.70 * (1.0 - smoothstep(0.0, 0.12, edge))
              + 0.30 * (1.0 - smoothstep(0.0, 0.44, edge));
    } else {
        float rim = 1.0 - smoothstep(0.0, 0.09, abs(t - 0.24 - 0.06 * vapor));
        float body = smoothstep(0.0, 0.24, t) * (1.0 - smoothstep(0.35, 0.78 + 0.22 * vapor, t));
        alpha = body * (0.22 + 0.65 * vapor) + 0.28 * rim;
    }
    fragColor = vec4(0.87, 0.94, 1.0, vertexColor.a * alpha);
}

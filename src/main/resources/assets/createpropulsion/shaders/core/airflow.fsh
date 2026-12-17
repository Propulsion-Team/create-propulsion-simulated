#version 150

in vec2 texCoord0;
in vec4 vertexColor;
out vec4 fragColor;

void main() {
    float y = abs(texCoord0.y);
    vec2 p = vec2((0.75 - fract(texCoord0.x)) * 14.0, y);
    vec2 arm = vec2(1.0, 0.72);
    float t = clamp(dot(p, arm) / dot(arm, arm), 0.0, 1.0);
    float stroke = min(y, length(p - arm * t));
    float aa = clamp(0.5 * fwidth(texCoord0.y), 0.01, 0.25);
    float alpha = 1.0 - smoothstep(0.14 - aa, 0.14 + aa, stroke);
    fragColor = vec4(vertexColor.rgb, vertexColor.a * alpha);
}

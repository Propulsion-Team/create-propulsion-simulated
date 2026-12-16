#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ViewProjection;

flat out vec3 lightPosition;
flat out vec4 lightColor;
flat out float radius;

void main() {
    lightPosition = Position;
    lightColor = Color;
    radius = abs(UV0.x);
    vec4 center = ViewProjection * vec4(Position, 1.0);
    mat4 rows = transpose(ViewProjection);
    vec2 extent = vec2(length(rows[0].xyz), length(rows[1].xyz)) * radius;
    float reach = length(rows[3].xyz) * radius;
    vec2 corner = sign(UV0);
    vec2 bounds = center.xy + corner * extent;
    vec2 nearEdge = bounds / max(center.w - reach, 0.0001);
    vec2 farEdge = bounds / max(center.w + reach, 0.0001);
    vec2 edge = corner * max(corner * nearEdge, corner * farEdge);
    gl_Position = vec4(clamp(edge, -1.0, 1.0), 0.0, 1.0);
    if (center.w + reach <= 0.0) gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
}

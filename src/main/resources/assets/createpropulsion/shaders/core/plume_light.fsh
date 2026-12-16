#version 150

uniform sampler2D SceneDepth;
uniform mat4 InverseViewProjection;

flat in vec3 lightPosition;
flat in vec4 lightColor;
flat in float radius;

out vec4 fragColor;

void main() {
    float depth = texelFetch(SceneDepth, ivec2(gl_FragCoord.xy), 0).r;
    vec2 uv = gl_FragCoord.xy / vec2(textureSize(SceneDepth, 0));
    vec4 point = InverseViewProjection * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 position = point.xyz / point.w;
    vec3 normal = cross(dFdx(position), dFdy(position));
    vec3 toLight = lightPosition - position;
    float distanceSq = dot(toLight, toLight);
    if (depth >= 1.0 || depth <= 0.0 || distanceSq >= radius * radius) discard;

    float diffuse = dot(normal, toLight) * inversesqrt(max(dot(normal, normal) * distanceSq, 1e-20));
    float attenuation = 1.0 - sqrt(distanceSq) / radius;
    float strength = 0.65 * lightColor.a * attenuation * attenuation * clamp(diffuse, 0.0, 1.0);
    fragColor = vec4(lightColor.rgb, strength);
}

#version 150

uniform sampler2D SceneColor;
uniform vec2 Resolution;
uniform vec4 Strain;
uniform float Intensity;
uniform float BlurStrength;
out vec4 fragColor;

void main() {
    vec2 uv = gl_FragCoord.xy / Resolution;
    vec4 scene = texture(SceneColor, uv);
    float positive = Strain.x;
    float negative = Strain.y;
    float blackout = Strain.z;
    float pulse = Strain.w;
    float severity = max(positive, negative);
    vec2 p = (uv - 0.5) * 2.0;
    float edge = smoothstep(0.2, 1.3, length(p));
    p.x *= Resolution.x / Resolution.y;
    float radius = mix(1.6, 0.11, severity) - 0.035 * pulse * severity;
    float tunnel = smoothstep(radius - 0.22, radius + 0.22, length(p));
    float periphery = mix(edge, tunnel, severity);
    float blur = BlurStrength * smoothstep(0.2, 0.9, severity) * (periphery + 0.15 * severity);
    vec3 color = scene.rgb;
    if (blur > 0.001) {
        vec2 stepUV = (uv - 0.5) * blur * (0.014 + 0.003 * pulse);
        color *= 0.4;
        color += 0.2 * (texture(SceneColor, uv + stepUV).rgb + texture(SceneColor, uv - stepUV).rgb);
        color += 0.1 * (texture(SceneColor, uv + 2.0 * stepUV).rgb + texture(SceneColor, uv - 2.0 * stepUV).rgb);
    }
    float grey = dot(color, vec3(0.2126, 0.7152, 0.0722));
    float desaturation = smoothstep(0.12, 0.95, positive * (0.95 + 0.8 * periphery));
    color = mix(color, vec3(grey), desaturation);
    float red = clamp(negative * (0.32 + 0.8 * periphery + 0.54 * negative + 0.08 * pulse), 0.0, 1.0);
    color *= mix(vec3(1.0), vec3(0.84, 0.14, 0.09), red);
    color.r += red * (0.07 + 0.18 * periphery);
    float shade = positive * (0.22 * edge + 1.3 * tunnel + 0.07 * pulse * periphery);
    color *= 1.0 - clamp(shade + 0.5 * negative * tunnel, 0.0, 1.0);
    color *= 1.0 - 0.48 * pulse * smoothstep(0.78, 1.0, severity);
    color *= 1.0 - smoothstep(0.0, 1.0, blackout);
    fragColor = vec4(mix(scene.rgb, color, Intensity), scene.a);
}

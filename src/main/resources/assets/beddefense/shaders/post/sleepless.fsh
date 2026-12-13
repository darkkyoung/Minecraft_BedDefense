#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D InSampler;
layout(location = 0) in vec2 texCoord;
layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 uv = texCoord;
    float row = floor(uv.y * 91.0);
    float dropout = fract(sin(row * 71.31) * 671.2);
    uv.x += step(0.944, dropout) * (dropout - 0.97) * 0.31;
    vec3 rgb = texture(InSampler, clamp(uv, 0.0, 1.0)).rgb;
    float luma = dot(rgb, vec3(0.24, 0.67, 0.09));
    vec2 p = uv - 0.5;
    float grain = fract(sin(dot(floor(uv*InSize*0.5),vec2(12.131,78.21)))*3457.71);
    float vignette = 1.0 - 0.86 * smoothstep(0.055, 0.43, dot(p,p));
    float level = (luma * 1.08 + (grain - 0.5) * 0.046) * vignette;
    fragColor = vec4(vec3(level),1.0);
}

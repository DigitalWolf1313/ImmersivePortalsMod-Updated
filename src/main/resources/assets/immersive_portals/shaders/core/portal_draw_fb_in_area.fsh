#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D DiffuseSampler;

layout(location = 0) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

// The vertex alpha is the opacity of the view, which is applied by ordered dithering.
const float BAYER[16] = float[16](
    0.0, 8.0, 2.0, 10.0, 12.0, 4.0, 14.0, 6.0,
    3.0, 11.0, 1.0, 9.0, 15.0, 7.0, 13.0, 5.0
);

void main() {
    ivec2 cell = ivec2(gl_FragCoord.xy) & 3;
    if (vertexColor.a < (BAYER[cell.y * 4 + cell.x] + 0.5) / 16.0) discard;
    
    // The sampled framebuffer has the same size as the one being drawn into.
    vec2 size = vec2(textureSize(DiffuseSampler, 0));

    fragColor = vec4(texture(DiffuseSampler, gl_FragCoord.xy / size).xyz, 1.0);
}

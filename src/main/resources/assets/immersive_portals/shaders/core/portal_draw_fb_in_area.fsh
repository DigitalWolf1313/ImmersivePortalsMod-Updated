#version 150

uniform sampler2D DiffuseSampler;

uniform float w;
uniform float h;

in vec4 vertexColor;

out vec4 fragColor;

// The vertex alpha is the opacity of the view, which is applied by ordered dithering.
const float BAYER[16] = float[16](
    0.0, 8.0, 2.0, 10.0, 12.0, 4.0, 14.0, 6.0,
    3.0, 11.0, 1.0, 9.0, 15.0, 7.0, 13.0, 5.0
);

void main() {
    ivec2 cell = ivec2(gl_FragCoord.xy) & 3;
    if (vertexColor.a < (BAYER[cell.y * 4 + cell.x] + 0.5) / 16.0) discard;
    
    //screen space from -1 to 1
    //texture from 0 to 1

    fragColor = vec4(texture(DiffuseSampler, vec2(gl_FragCoord.x/w, gl_FragCoord.y/h)).xyz, 1.0);

    //vec4 sampled=texture2D(sampler, vec2(gl_FragCoord.x/w, gl_FragCoord.y/h));
    //gl_FragColor = vec4(1.0,sampled.yz,1.0);
}
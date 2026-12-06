#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>

// The fog of the world seen through the portal, which already fogs the distance from the camera.
layout(std140) uniform DestFog {
    vec4 DestFogColor;
    float DestEnvironmentalStart;
    float DestEnvironmentalEnd;
    float DestRenderDistanceStart;
    float DestRenderDistanceEnd;
    float DestSkyEnd;
    float DestCloudEnd;
};

layout(location = 0) in vec3 cameraRelativePosition;

layout(location = 0) out vec4 fragColor;

void main() {
    float sphericalDistance = fog_spherical_distance(cameraRelativePosition);
    float cylindricalDistance = fog_cylindrical_distance(cameraRelativePosition);

    // Evaluate per fragment so large portal triangles do not fog uniformly.
    float outerAmount = total_fog_value(
        sphericalDistance, cylindricalDistance,
        FogEnvironmentalStart, FogEnvironmentalEnd,
        FogRenderDistanceStart, FogRenderDistanceEnd
    ) * FogColor.a;
    float destAmount = total_fog_value(
        sphericalDistance, cylindricalDistance,
        DestEnvironmentalStart, DestEnvironmentalEnd,
        DestRenderDistanceStart, DestRenderDistanceEnd
    ) * DestFogColor.a;

    // The destination fog already covers this distance, so only the extra fog of the outer world is added.
    float destTransmittance = 1.0 - destAmount;
    float extraAmount = destTransmittance > 0.0001
        ? max(0.0, 1.0 - (1.0 - outerAmount) / destTransmittance)
        : 0.0;
    fragColor = vec4(FogColor.rgb, extraAmount);
}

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

float ipLinearFog(float distance, float fogStart, float fogEnd) {
    if (distance <= fogStart) {
        return 0.0;
    }
    if (distance >= fogEnd) {
        return 1.0;
    }
    return (distance - fogStart) / (fogEnd - fogStart);
}

void main() {
    // Evaluate per fragment so large portal triangles do not fog uniformly.
    float sphericalDistance = fog_spherical_distance(cameraRelativePosition);
    float cylindricalDistance = fog_cylindrical_distance(cameraRelativePosition);

    float outerEnvironmental = ipLinearFog(sphericalDistance, FogEnvironmentalStart, FogEnvironmentalEnd) * FogColor.a;
    float destEnvironmental = ipLinearFog(sphericalDistance, DestEnvironmentalStart, DestEnvironmentalEnd) * DestFogColor.a;
    float outerBorder = ipLinearFog(cylindricalDistance, FogRenderDistanceStart, FogRenderDistanceEnd) * FogColor.a;

    // The destination view already applies its environmental fog over the distance in front of the portal.
    // Only the part of the outer environmental fog that goes beyond it is added.
    // The divisor is clamped so a fully fogged destination still gets the outer fog color.
    float environmentalRatio = (1.0 - outerEnvironmental) / max(1.0 - destEnvironmental, 0.0001);
    float environmentalAmount = clamp(1.0 - environmentalRatio, 0.0, 1.0);

    // A destination that is thicker than the outer world hides its content, but its fog color is still the wrong one.
    // This moves the color toward the outer fog color, and it vanishes when both fog colors match.
    float colorDifference = clamp(distance(FogColor.rgb, DestFogColor.rgb) * 2.0, 0.0, 1.0);
    float tintAmount = outerEnvironmental * destEnvironmental * colorDifference;

    // The render distance border hides whatever lies beyond it, and the destination view has nothing there to fog.
    // So the border fog of the outer world is applied in full instead of being reduced by the destination fog.
    float amount = max(max(environmentalAmount, tintAmount), outerBorder);

    fragColor = vec4(FogColor.rgb, amount);
}

package qouteall.imm_ptl.core.render;

import org.jetbrains.annotations.Nullable;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The render pipelines used for drawing portal view areas, portal fog and framebuffer blits.
 * A pipeline fixes the depth, cull, blend and write-mask state, so each state combination is its own pipeline.
 * The variants are created on first use and kept for the rest of the session.
 */
public class PortalPipelines {
    private static final String NAMESPACE = "immersive_portals";
    
    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(NAMESPACE, path);
    }
    
    /**
     * Builds the color target state from an optional blend function and the write masks.
     */
    private static ColorTargetState colorState(@Nullable BlendFunction blend, boolean writeRgb, boolean writeAlpha) {
        int mask = (writeRgb ? ColorTargetState.WRITE_COLOR : 0) | (writeAlpha ? ColorTargetState.WRITE_ALPHA : 0);
        return new ColorTargetState(Optional.ofNullable(blend), mask);
    }
    
    private static RenderPipeline.Builder withMatrices(RenderPipeline.Builder builder) {
        return builder
            .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
            .withUniform("Projection", UniformType.UNIFORM_BUFFER);
    }
    
    private static final Map<Integer, RenderPipeline> portalAreaPipelines = new HashMap<>();
    
    /**
     * Draws the portal view area as colored triangles.
     * The fragment color is the fog color when the area is used as a placeholder for a not-yet-rendered portal.
     */
    public static RenderPipeline portalArea(boolean cull, boolean writeColor, boolean writeDepth) {
        int key = (cull ? 1 : 0) | (writeColor ? 2 : 0) | (writeDepth ? 4 : 0);
        return portalAreaPipelines.computeIfAbsent(key, k -> withMatrices(RenderPipeline.builder())
            .withLocation(id("pipeline/portal_area_" + k))
            .withVertexShader(id("core/portal_area"))
            .withFragmentShader(id("core/portal_area"))
            .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES)
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, writeDepth))
            .withCull(cull)
            .withColorTargetState(colorState(null, writeColor, writeColor))
            .build()
        );
    }
    
    private static RenderPipeline portalShadowAreaPipeline;
    
    /**
     * Draws the portal view area as white triangles into a shadow map.
     * It declares a sampler because the shader pack's shadow program samples the block atlas texture slot.
     * Iris must be told to substitute the pack's shadow program for this pipeline, otherwise the pack's shadow distortion is not applied.
     */
    public static RenderPipeline portalShadowArea() {
        if (portalShadowAreaPipeline == null) {
            portalShadowAreaPipeline = withMatrices(RenderPipeline.builder())
                .withLocation(id("pipeline/portal_shadow_area"))
                .withVertexShader(id("core/portal_area"))
                .withFragmentShader(id("core/portal_area"))
                .withSampler("Sampler0")
                .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES)
                .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, true))
                .withCull(false)
                .withColorTargetState(colorState(null, true, true))
                .build();
        }
        return portalShadowAreaPipeline;
    }
    
    private static final Map<Integer, RenderPipeline> drawFbInAreaPipelines = new HashMap<>();
    
    /**
     * Draws a framebuffer's color into the screen-space region covered by the portal view area.
     * It samples with the fragment position, so the sampled framebuffer must have the same size as the target.
     */
    public static RenderPipeline drawFbInArea(boolean cull) {
        int key = cull ? 1 : 0;
        return drawFbInAreaPipelines.computeIfAbsent(key, k -> withMatrices(RenderPipeline.builder())
            .withLocation(id("pipeline/portal_draw_fb_in_area_" + k))
            .withVertexShader(id("core/portal_draw_fb_in_area"))
            .withFragmentShader(id("core/portal_draw_fb_in_area"))
            .withSampler("DiffuseSampler")
            .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES)
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, true))
            .withCull(cull)
            .withColorTargetState(colorState(null, true, true))
            .build()
        );
    }
    
    private static RenderPipeline portalFogPipeline;
    
    /**
     * Blends the world's fog color over the portal view area.
     * It reads the vanilla "Fog" uniform buffer.
     */
    public static RenderPipeline portalFog() {
        if (portalFogPipeline == null) {
            portalFogPipeline = withMatrices(RenderPipeline.builder())
                .withLocation(id("pipeline/portal_fog"))
                .withVertexShader(id("core/portal_fog"))
                .withFragmentShader(id("core/portal_fog"))
                .withUniform("Fog", UniformType.UNIFORM_BUFFER)
                .withUniform("DestFog", UniformType.UNIFORM_BUFFER)
                .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES)
                .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false))
                .withCull(false)
                // Vanilla fog changes RGB and preserves framebuffer alpha.
                .withColorTargetState(colorState(new BlendFunction(
                    SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA,
                    SourceFactor.ZERO, DestFactor.ONE
                ), true, true))
                .build();
        }
        return portalFogPipeline;
    }
    
    private static final Map<Integer, RenderPipeline> blitPipelines = new HashMap<>();
    
    /**
     * Draws a framebuffer onto the current target with a unit quad.
     * With alpha blending it uses vanilla's blit shader and treats the source as premultiplied.
     * Without it, the source is copied with the alpha forced to one.
     */
    public static RenderPipeline blit(boolean alphaBlend, boolean writeAlpha) {
        int key = (alphaBlend ? 1 : 0) | (writeAlpha ? 2 : 0);
        return blitPipelines.computeIfAbsent(key, k -> {
            RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(id("pipeline/blit_" + k))
                .withVertexShader(alphaBlend ? Identifier.withDefaultNamespace("core/blit_screen") : id("core/blit_screen_noblend"))
                .withFragmentShader(alphaBlend ? Identifier.withDefaultNamespace("core/blit_screen") : id("core/blit_screen_noblend"))
                .withSampler("InSampler")
                .withVertexFormat(DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS)
                .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
                .withCull(false)
                // The framebuffer holds premultiplied color when it contains translucent things.
                .withColorTargetState(colorState(
                    alphaBlend ? new BlendFunction(
                        SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA,
                        SourceFactor.ZERO, DestFactor.ONE
                    ) : null,
                    true, writeAlpha
                ));
            return builder.build();
        });
    }
    
    private static RenderPipeline portalOverlayPipeline;
    
    /**
     * Draws the block overlay of a breakable portal.
     * It reuses the shader, samplers and uniforms of the translucent item entity pipeline,
     * but it does not write depth and it is biased towards the camera.
     */
    public static RenderPipeline portalOverlay() {
        if (portalOverlayPipeline == null) {
            RenderPipeline base = RenderPipelines.ENTITY_TRANSLUCENT_CULL;
            RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(id("pipeline/portal_overlay"))
                .withVertexShader(base.getVertexShader())
                .withFragmentShader(base.getFragmentShader())
                .withVertexFormat(base.getVertexFormat(), base.getVertexFormatMode())
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false, -1.0f, -10.0f));
            base.getShaderDefines().values().forEach((k, v) -> builder.withShaderDefine(k, Float.parseFloat(v)));
            base.getShaderDefines().flags().forEach(builder::withShaderDefine);
            for (String sampler : base.getSamplers()) {
                builder.withSampler(sampler);
            }
            for (RenderPipeline.UniformDescription uniform : base.getUniforms()) {
                if (uniform.textureFormat() == null) {
                    builder.withUniform(uniform.name(), uniform.type());
                }
                else {
                    builder.withUniform(uniform.name(), uniform.type(), uniform.textureFormat());
                }
            }
            portalOverlayPipeline = builder.build();
        }
        return portalOverlayPipeline;
    }
    
    private static RenderPipeline solidColorPipeline;
    
    /**
     * Draws solid-colored triangles in clip space.
     */
    public static RenderPipeline solidColor() {
        if (solidColorPipeline == null) {
            solidColorPipeline = withMatrices(RenderPipeline.builder())
                .withLocation(id("pipeline/solid_color"))
                .withVertexShader(Identifier.withDefaultNamespace("core/position_color"))
                .withFragmentShader(Identifier.withDefaultNamespace("core/position_color"))
                .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES)
                .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
                .withCull(false)
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .build();
        }
        return solidColorPipeline;
    }
    
    private static final Map<Integer, RenderPipeline> screenTrianglePipelines = new HashMap<>();
    
    /**
     * Draws solid-colored triangles given in clip space, without blending.
     * The depth test uses the less-or-equal function when enabled.
     * Depth only gets written when the depth test is enabled.
     */
    public static RenderPipeline screenTriangle(boolean writeColor, boolean writeDepth, boolean depthTest) {
        int key = (writeColor ? 1 : 0) | (writeDepth ? 2 : 0) | (depthTest ? 4 : 0);
        return screenTrianglePipelines.computeIfAbsent(key, k -> withMatrices(RenderPipeline.builder())
            .withLocation(id("pipeline/screen_triangle_" + k))
            .withVertexShader(Identifier.withDefaultNamespace("core/position_color"))
            .withFragmentShader(Identifier.withDefaultNamespace("core/position_color"))
            .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES)
            .withDepthStencilState(new DepthStencilState(
                depthTest ? CompareOp.LESS_THAN_OR_EQUAL : CompareOp.ALWAYS_PASS, writeDepth
            ))
            .withCull(false)
            .withColorTargetState(colorState(null, writeColor, writeColor))
            .build()
        );
    }
}

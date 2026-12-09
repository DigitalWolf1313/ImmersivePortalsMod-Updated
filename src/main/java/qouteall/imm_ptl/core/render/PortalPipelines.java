package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The render pipelines used for drawing portal view areas, portal fog and framebuffer blits.
 * A pipeline fixes the depth, cull, blend and write-mask state, so each state combination is its own pipeline.
 * The variants are created on first use and kept for the rest of the session.
 * The depth buffer is reversed, so a nearer fragment has a greater depth and the depth test is greater-or-equal.
 */
public class PortalPipelines {
    private static final String NAMESPACE = "immersive_portals";
    
    private static final BindGroupLayout DIFFUSE_SAMPLER = BindGroupLayout.builder()
        .withUniform("DiffuseSampler", UniformType.COMBINED_IMAGE_SAMPLER).build();
    
    private static final BindGroupLayout DEST_FOG = BindGroupLayout.builder()
        .withUniform("DestFog", UniformType.UNIFORM_BUFFER).build();
    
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
            .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS);
    }
    
    private static RenderPipeline.Builder withPositionColorTriangles(RenderPipeline.Builder builder) {
        return builder
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES);
    }
    
    private static final Map<Integer, RenderPipeline> portalAreaPipelines = new HashMap<>();
    
    /**
     * Draws the portal view area as colored triangles.
     * The fragment color is the fog color when the area is used as a placeholder for a not-yet-rendered portal.
     */
    public static RenderPipeline portalArea(boolean cull, boolean writeColor, boolean writeDepth) {
        return portalArea(cull, writeColor, writeDepth, false, IPVulkanStencil.StencilMode.NONE);
    }
    
    /**
     * Draws the portal view area with a depth test that always passes and a stencil operation.
     * Both are only used on Vulkan, where they cannot be changed outside the pipeline.
     */
    public static RenderPipeline portalArea(
        boolean cull, boolean writeColor, boolean writeDepth,
        boolean depthAlways, IPVulkanStencil.StencilMode stencilMode
    ) {
        int key = (cull ? 1 : 0) | (writeColor ? 2 : 0) | (writeDepth ? 4 : 0)
            | (depthAlways ? 8 : 0) | (stencilMode.ordinal() << 4);
        return portalAreaPipelines.computeIfAbsent(key, k -> {
            Identifier location = id("pipeline/portal_area_" + k);
            IPVulkanStencil.register(location.toString(), stencilMode);
            return withPositionColorTriangles(withMatrices(RenderPipeline.builder()))
                .withLocation(location)
                .withVertexShader(id("core/portal_area"))
                .withFragmentShader(id("core/portal_area"))
                .withDepthStencilState(new DepthStencilState(
                    depthAlways ? CompareOp.ALWAYS_PASS : CompareOp.GREATER_THAN_OR_EQUAL, writeDepth
                ))
                .withCull(cull)
                .withColorTargetState(colorState(null, writeColor, writeColor))
                .build();
        });
    }
    
    private static RenderPipeline portalShadowAreaPipeline;
    
    /**
     * Draws the portal view area as white triangles into a shadow map.
     * It declares a sampler because the shader pack's shadow program samples the block atlas texture slot.
     * Iris must be told to substitute the pack's shadow program for this pipeline, otherwise the pack's shadow distortion is not applied.
     */
    public static RenderPipeline portalShadowArea() {
        if (portalShadowAreaPipeline == null) {
            portalShadowAreaPipeline = withPositionColorTriangles(withMatrices(RenderPipeline.builder()))
                .withLocation(id("pipeline/portal_shadow_area"))
                .withVertexShader(id("core/portal_area"))
                .withFragmentShader(id("core/portal_area"))
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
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
        return drawFbInAreaPipelines.computeIfAbsent(key, k -> withPositionColorTriangles(withMatrices(RenderPipeline.builder()))
            .withLocation(id("pipeline/portal_draw_fb_in_area_" + k))
            .withVertexShader(id("core/portal_draw_fb_in_area"))
            .withFragmentShader(id("core/portal_draw_fb_in_area"))
            .withBindGroupLayout(DIFFUSE_SAMPLER)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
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
            portalFogPipeline = withPositionColorTriangles(withMatrices(RenderPipeline.builder()))
                .withLocation(id("pipeline/portal_fog"))
                .withVertexShader(id("core/portal_fog"))
                .withFragmentShader(id("core/portal_fog"))
                .withBindGroupLayout(BindGroupLayouts.FOG)
                .withBindGroupLayout(DEST_FOG)
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                .withCull(false)
                // Vanilla fog changes RGB and preserves framebuffer alpha.
                .withColorTargetState(colorState(new BlendFunction(
                    BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA,
                    BlendFactor.ZERO, BlendFactor.ONE
                ), true, true))
                .build();
        }
        return portalFogPipeline;
    }
    
    private static final Map<Integer, RenderPipeline> blitPipelines = new HashMap<>();
    
    /**
     * Draws a framebuffer onto the current target with a unit quad.
     * With alpha blending it uses vanilla's blit fragment shader and treats the source as premultiplied.
     * Without it, the source is copied with the alpha forced to one.
     */
    public static RenderPipeline blit(boolean alphaBlend, boolean writeAlpha) {
        int key = (alphaBlend ? 1 : 0) | (writeAlpha ? 2 : 0);
        return blitPipelines.computeIfAbsent(key, k -> RenderPipeline.builder()
            .withLocation(id("pipeline/blit_" + k))
            .withVertexShader(id("core/blit_screen_noblend"))
            .withFragmentShader(alphaBlend ? Identifier.withDefaultNamespace("core/blit_screen") : id("core/blit_screen_noblend"))
            .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
            .withVertexBinding(0, DefaultVertexFormat.POSITION)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false)
            // The framebuffer holds premultiplied color when it contains translucent things.
            .withColorTargetState(colorState(
                alphaBlend ? new BlendFunction(
                    BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA,
                    BlendFactor.ZERO, BlendFactor.ONE
                ) : null,
                true, writeAlpha
            ))
            .build()
        );
    }
    
    private static RenderPipeline copyDepthPipeline;
    
    /**
     * Copies the depth of a sampled depth texture into the depth attachment of the target.
     * It writes no color and its depth test always passes.
     */
    public static RenderPipeline copyDepth() {
        if (copyDepthPipeline == null) {
            copyDepthPipeline = RenderPipeline.builder()
                .withLocation(id("pipeline/copy_depth"))
                .withVertexShader(id("core/blit_screen_noblend"))
                .withFragmentShader(id("core/copy_depth"))
                .withBindGroupLayout(BindGroupLayouts.GLOBALS)
                .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
                .withVertexBinding(0, DefaultVertexFormat.POSITION)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, true))
                .withCull(false)
                .withColorTargetState(colorState(null, false, false))
                .build();
        }
        return copyDepthPipeline;
    }
    
    private static RenderPipeline portalOverlayPipeline;
    
    /**
     * Draws the block overlay of a breakable portal.
     * It reuses the shaders, vertex bindings, bind groups and defines of the translucent item entity pipeline,
     * but it does not write depth and it is biased towards the camera.
     */
    public static RenderPipeline portalOverlay() {
        if (portalOverlayPipeline == null) {
            RenderPipeline base = RenderPipelines.entity(
                new RenderPipelines.EntityParameters(EntityRenderPipelineVariant.TRANSLUCENT_CULL, null)
            );
            RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(id("pipeline/portal_overlay"))
                .withVertexShader(base.getShaders().get(ShaderType.VERTEX))
                .withFragmentShader(base.getShaders().get(ShaderType.FRAGMENT))
                .withPrimitiveTopology(base.getPrimitiveTopology())
                .withPushConstantSize(base.pushConstantSize())
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false, 1.0f, 10.0f));
            List<@Nullable VertexFormat> bindings = base.getVertexFormatBindings();
            for (int i = 0; i < bindings.size(); i++) {
                if (bindings.get(i) != null) {
                    builder.withVertexBinding(i, bindings.get(i));
                }
            }
            base.getBindGroupLayouts().forEach(builder::withBindGroupLayout);
            base.getShaderDefines().values().forEach((k, v) -> builder.withShaderDefine(k, Float.parseFloat(v)));
            base.getShaderDefines().flags().forEach(builder::withShaderDefine);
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
            solidColorPipeline = withPositionColorTriangles(withMatrices(RenderPipeline.builder()))
                .withLocation(id("pipeline/solid_color"))
                .withVertexShader(Identifier.withDefaultNamespace("core/position_color"))
                .withFragmentShader(Identifier.withDefaultNamespace("core/position_color"))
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
     * The depth test uses the greater-or-equal function when enabled.
     * The depth is reversed, so the greater-or-equal function lets nearer fragments pass.
     */
    public static RenderPipeline screenTriangle(boolean writeColor, boolean writeDepth, boolean depthTest) {
        return screenTriangle(writeColor, writeDepth, depthTest, IPVulkanStencil.StencilMode.NONE);
    }
    
    /**
     * The stencil operation is only used on Vulkan.
     */
    public static RenderPipeline screenTriangle(
        boolean writeColor, boolean writeDepth, boolean depthTest, IPVulkanStencil.StencilMode stencilMode
    ) {
        int key = (writeColor ? 1 : 0) | (writeDepth ? 2 : 0) | (depthTest ? 4 : 0) | (stencilMode.ordinal() << 3);
        return screenTrianglePipelines.computeIfAbsent(key, k -> {
            Identifier location = id("pipeline/screen_triangle_" + k);
            IPVulkanStencil.register(location.toString(), stencilMode);
            return withPositionColorTriangles(withMatrices(RenderPipeline.builder()))
                .withLocation(location)
                .withVertexShader(Identifier.withDefaultNamespace("core/position_color"))
                .withFragmentShader(Identifier.withDefaultNamespace("core/position_color"))
                .withDepthStencilState(new DepthStencilState(
                    depthTest ? CompareOp.GREATER_THAN_OR_EQUAL : CompareOp.ALWAYS_PASS, writeDepth
                ))
                .withCull(false)
                .withColorTargetState(colorState(null, writeColor, writeColor))
                .build();
        });
    }
}

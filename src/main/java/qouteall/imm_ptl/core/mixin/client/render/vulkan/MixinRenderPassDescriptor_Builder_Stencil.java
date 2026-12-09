package qouteall.imm_ptl.core.mixin.client.render.vulkan;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.IPVulkanStencil;

import java.util.List;

@Mixin(RenderPassDescriptor.Builder.class)
public class MixinRenderPassDescriptor_Builder_Stencil {
    @Shadow
    @Final
    @Mutable
    private RenderPassLayout layout;
    
    @Shadow
    @Final
    private List<RenderPassDescriptor.Attachment> attachments;
    
    /**
     * Vanilla layouts only have depth-only formats, and the builder rejects an attachment with another format.
     * A depth-stencil attachment switches the builder to the stencil version of its layout.
     */
    @Inject(
        method = "withAttachment(Lcom/mojang/renderpearl/api/commands/RenderPassDescriptor$Attachment;)V",
        at = @At("HEAD")
    )
    private void ip_useStencilLayout(RenderPassDescriptor.Attachment attachment, CallbackInfo ci) {
        int index = attachments.size();
        List<GpuFormat> expectedFormats = layout.attachmentFormats();
        
        if (index < expectedFormats.size()
            && expectedFormats.get(index) == GpuFormat.D32_FLOAT
            && attachment.textureView().texture().getFormat() == GpuFormat.D32_FLOAT_S8_UINT
        ) {
            layout = IPVulkanStencil.withStencil(layout);
        }
    }
}

package qouteall.imm_ptl.core.compat.mixin.voxy;

import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL45C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.render.renderer.RendererUsingStencil;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

import static org.lwjgl.opengl.GL11C.GL_STENCIL_TEST;
import static org.lwjgl.opengl.GL11C.glEnable;
import static org.lwjgl.opengl.GL11C.glDisable;

@Pseudo
@Mixin(targets = "me.cortex.voxy.client.core.AbstractRenderPipeline", remap = false)
public abstract class MixinVoxyAbstractRenderPipeline {
    // The depth texture that failed to attach as a depth-stencil attachment.
    // It is remembered so that the failing attach is not retried every frame.
    @Unique
    private static int iPortals$unsupportedDepthTexture = 0;
    
    @Redirect(
        method = "transformBlitDepth",
        at = @At(
            value = "INVOKE",
            target = "Lorg/lwjgl/opengl/GL11C;glDisable(I)V"
        ),
        require = 1
    )
    private static void iPortals$preservePortalRenderState(int capability) {
        if (capability == GL_STENCIL_TEST
            && IPCGlobal.renderer == IPCGlobal.rendererUsingStencil) {
            glEnable(GL_STENCIL_TEST);
            RendererUsingStencil.setStencilLimitation(PortalRendering.getPortalLayer());
            return;
        }
        glDisable(capability);
    }
    
    // Voxy's output framebuffer only has a depth attachment, so the stencil test is a no-op on it.
    // Attaching the stencil plane of the same texture lets the portal stencil limit Voxy's blit.
    @Redirect(
        method = "transformBlitDepth",
        at = @At(
            value = "INVOKE",
            target = "Lorg/lwjgl/opengl/GL30C;glBindFramebuffer(II)V"
        ),
        require = 1
    )
    private static void iPortals$attachStencilToOutput(int target, int framebuffer) {
        GL30C.glBindFramebuffer(target, framebuffer);
        
        if (IPCGlobal.renderer != IPCGlobal.rendererUsingStencil) {
            return;
        }
        
        int depthTexture = GL45C.glGetNamedFramebufferAttachmentParameteri(
            framebuffer, GL30C.GL_DEPTH_ATTACHMENT,
            GL30C.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME
        );
        int stencilTexture = GL45C.glGetNamedFramebufferAttachmentParameteri(
            framebuffer, GL30C.GL_STENCIL_ATTACHMENT,
            GL30C.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME
        );
        
        if (depthTexture == 0 || depthTexture == stencilTexture
            || depthTexture == iPortals$unsupportedDepthTexture) {
            return;
        }
        
        GL45C.glNamedFramebufferTexture(framebuffer, GL30C.GL_DEPTH_STENCIL_ATTACHMENT, depthTexture, 0);
        
        boolean complete = GL45C.glCheckNamedFramebufferStatus(framebuffer, GL30C.GL_FRAMEBUFFER)
            == GL30C.GL_FRAMEBUFFER_COMPLETE;
        
        if (!complete) {
            // The texture has no stencil plane, so the original depth-only attachment is restored.
            iPortals$unsupportedDepthTexture = depthTexture;
            GL45C.glNamedFramebufferTexture(framebuffer, GL30C.GL_DEPTH_STENCIL_ATTACHMENT, 0, 0);
            GL45C.glNamedFramebufferTexture(framebuffer, GL30C.GL_DEPTH_ATTACHMENT, depthTexture, 0);
        }
    }
}

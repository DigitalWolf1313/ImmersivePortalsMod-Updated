package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.renderpearl.backend.opengl.GlCommandEncoder;
import com.mojang.renderpearl.backend.opengl.GlRenderPass;
import com.mojang.renderpearl.backend.opengl.GlRenderPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.FrontClipping;
import qouteall.imm_ptl.core.render.GlProgramTracker;
import qouteall.imm_ptl.core.render.PortalDraw;

@Mixin(GlCommandEncoder.class)
public class MixinGlCommandEncoder_Clipping {
    @Shadow
    private GlRenderPipeline lastPipeline;
    
    /**
     * Iris unbinds the program after its composite passes, which run once per portal view.
     * The encoder only binds a pipeline when it differs from the cached one.
     * Clearing the cache makes it bind again, which avoids setting uniforms with no active program.
     */
    @Inject(method = "setupDraw", at = @At("HEAD"))
    private void ip_beforeSetup(GlRenderPass renderPass, CallbackInfo ci) {
        if (lastPipeline != null && lastPipeline.program().getProgramId() != GlProgramTracker.boundProgramId) {
            lastPipeline = null;
        }
    }
    
    /**
     * Runs after the program of the pass's pipeline is set up and before each draw.
     */
    @Inject(method = "setupDraw", at = @At("TAIL"))
    private void ip_afterSetup(GlRenderPass renderPass, CallbackInfo ci) {
        FrontClipping.onProgramSetup(((IEGlRenderPass) renderPass).ip_getPipeline().program());
        PortalDraw.afterSetup();
    }
}

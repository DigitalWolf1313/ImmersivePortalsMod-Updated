package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.blaze3d.opengl.GlCommandEncoder;
import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlRenderPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.render.FrontClipping;
import qouteall.imm_ptl.core.render.GlProgramTracker;
import qouteall.imm_ptl.core.render.PortalDraw;

import java.util.Collection;

@Mixin(GlCommandEncoder.class)
public class MixinGlCommandEncoder_Clipping {
    @Shadow
    private GlProgram lastProgram;
    
    /**
     * Iris unbinds the program after its composite passes, which run once per portal view.
     * The encoder only binds a program when it differs from the cached one.
     * Clearing the cache makes it bind again, which avoids setting sampler uniforms with no active program.
     */
    @Inject(method = "trySetup", at = @At("HEAD"))
    private void ip_beforeSetup(
        GlRenderPass renderPass, Collection<String> uniforms, CallbackInfoReturnable<Boolean> cir
    ) {
        if (lastProgram != null && lastProgram.getProgramId() != GlProgramTracker.boundProgramId) {
            lastProgram = null;
        }
    }
    
    /**
     * Runs after the program of the pass's pipeline is set up and before each draw.
     */
    @Inject(method = "trySetup", at = @At("RETURN"))
    private void ip_afterSetup(
        GlRenderPass renderPass, Collection<String> uniforms, CallbackInfoReturnable<Boolean> cir
    ) {
        if (cir.getReturnValueZ()) {
            FrontClipping.onProgramSetup(((IEGlRenderPass) renderPass).ip_getPipeline().program());
            PortalDraw.afterSetup();
        }
    }
}

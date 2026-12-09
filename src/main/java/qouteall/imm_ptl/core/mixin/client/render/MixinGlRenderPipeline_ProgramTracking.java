package qouteall.imm_ptl.core.mixin.client.render;

import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlRenderPipeline;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.GlProgramTracker;

@Mixin(GlRenderPipeline.class)
public class MixinGlRenderPipeline_ProgramTracking {
    @Shadow
    @Final
    private GlProgram program;
    
    // Programs bound by other mods are not tracked.
    @Inject(method = "bind", at = @At("HEAD"))
    private void ip_trackBoundProgram(CallbackInfo ci) {
        GlProgramTracker.boundProgramId = program.getProgramId();
    }
}

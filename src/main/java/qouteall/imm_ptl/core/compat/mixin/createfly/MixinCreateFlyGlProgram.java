package qouteall.imm_ptl.core.compat.mixin.createfly;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.compat.CreateFlyPortalCompat;
import qouteall.imm_ptl.core.render.FrontClipping;

@Pseudo
@Mixin(targets = "com.zurrtum.create.client.flywheel.backend.gl.shader.GlProgram", remap = false)
public abstract class MixinCreateFlyGlProgram {
    @Shadow
    public abstract void setVec4(String name, float x, float y, float z, float w);
    
    @Inject(method = "bind", require = 0, at = @At("TAIL"))
    private void iPortals$setClipPlane(CallbackInfo ci) {
        double[] plane = FrontClipping.isClippingEnabled ?
            FrontClipping.getActiveClipPlaneEquationBeforeModelView() : null;
        if (plane == null) {
            setVec4(CreateFlyPortalCompat.CLIP_UNIFORM, 0, 0, 0, 1);
        }
        else {
            setVec4(
                CreateFlyPortalCompat.CLIP_UNIFORM,
                (float) plane[0], (float) plane[1], (float) plane[2], (float) plane[3]
            );
        }
    }
}

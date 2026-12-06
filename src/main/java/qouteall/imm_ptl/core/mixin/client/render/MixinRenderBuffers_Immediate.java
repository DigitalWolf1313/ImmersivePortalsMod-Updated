package qouteall.imm_ptl.core.mixin.client.render;

import net.minecraft.client.renderer.RenderBuffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.IPFeatureDispatcherPool;
import qouteall.imm_ptl.core.render.MyGameRenderer;

@Mixin(RenderBuffers.class)
public class MixinRenderBuffers_Immediate {
    @Inject(method = "endFrame", at = @At("RETURN"))
    private void ip_endFrameOfImmediateBuffers(CallbackInfo ci) {
        if (MyGameRenderer.endingSecondaryFrames) {
            return;
        }
        IPFeatureDispatcherPool.onEndFrame();
        MyGameRenderer.endFrameOfSecondaryRenderBuffers();
    }
}

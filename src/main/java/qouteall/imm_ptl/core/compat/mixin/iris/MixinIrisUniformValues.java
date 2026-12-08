package qouteall.imm_ptl.core.compat.mixin.iris;

import net.irisshaders.iris.uniforms.buffer.UniformValues;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.compat.iris_compatibility.IEIrisUniformUpdate;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisTemporalContext;

import java.util.Map;

@Mixin(value = UniformValues.class, remap = false)
public class MixinIrisUniformValues {
    @Shadow @Final private Map<String, UniformValues.Update> updates;
    @Unique private long ip_uniformEpoch = Long.MIN_VALUE;
    
    @Inject(method = "update", at = @At("HEAD"))
    private void ip_refreshForView(long tick, long frame, CallbackInfo ci) {
        if (IrisTemporalContext.current() != null && ip_uniformEpoch != IrisTemporalContext.uniformEpoch()) {
            ip_uniformEpoch = IrisTemporalContext.uniformEpoch();
            // Marks every value as not yet written, so the next update writes all of them again.
            // The shader-visible frame counter (used for TAA jitter) is not touched.
            for (UniformValues.Update update : updates.values()) {
                ((IEIrisUniformUpdate) update).ip_invalidate();
            }
        }
    }
}

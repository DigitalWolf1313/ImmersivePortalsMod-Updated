package qouteall.imm_ptl.core.compat.mixin.iris;

import net.irisshaders.iris.uniforms.buffer.UniformValues;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import qouteall.imm_ptl.core.compat.iris_compatibility.IEIrisUniformUpdate;

@Mixin(value = UniformValues.Update.class, remap = false)
public class MixinIrisUniformValuesUpdate implements IEIrisUniformUpdate {
    @Shadow private boolean initialized;
    
    @Override
    public void ip_invalidate() {
        initialized = false;
    }
}

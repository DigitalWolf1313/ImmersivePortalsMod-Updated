package qouteall.imm_ptl.core.compat.mixin.createfly;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.compat.CreateFlyPortalCompat;

@Pseudo
@Mixin(targets = "com.zurrtum.create.client.flywheel.backend.compile.core.Compilation", remap = false)
public class MixinCreateFlyCompilation {
    @ModifyExpressionValue(
        method = "compile",
        require = 0,
        at = @At(value = "INVOKE", target = "Ljava/lang/StringBuilder;toString()Ljava/lang/String;", ordinal = 0)
    )
    private String iPortals$addClipping(String source) {
        return CreateFlyPortalCompat.addClipping(source);
    }
}

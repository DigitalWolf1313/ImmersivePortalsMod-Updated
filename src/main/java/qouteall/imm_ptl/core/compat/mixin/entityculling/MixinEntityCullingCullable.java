package qouteall.imm_ptl.core.compat.mixin.entityculling;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.compat.IPEntityCullingCompat;

// Entity Culling adds these methods by its own mixin, so this one needs a higher priority.
@Mixin(value = {Entity.class, BlockEntity.class}, priority = 1100)
public class MixinEntityCullingCullable {
    @Inject(
        method = {"isCulled", "isOutOfCamera"},
        at = @At("HEAD"), cancellable = true, remap = false, require = 0
    )
    private void ip_ignoreCulling(CallbackInfoReturnable<Boolean> cir) {
        if (IPEntityCullingCompat.shouldIgnoreCulling(this)) {
            cir.setReturnValue(false);
        }
    }
}

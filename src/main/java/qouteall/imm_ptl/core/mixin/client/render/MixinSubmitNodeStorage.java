package qouteall.imm_ptl.core.mixin.client.render;

import it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.ducks.IESubmitNodeStorage;
import qouteall.imm_ptl.core.render.IPSubmitNodePool;

@Mixin(SubmitNodeStorage.class)
public class MixinSubmitNodeStorage implements IESubmitNodeStorage {
    @Mutable
    @Shadow
    @Final
    private Int2ObjectAVLTreeMap<SubmitNodeCollection> submitsPerOrder;
    
    @Inject(method = "endFrame", at = @At("HEAD"))
    private void ip_onEndFrame(CallbackInfo ci) {
        IPSubmitNodePool.endFrame();
    }
    
    @Override
    public Int2ObjectAVLTreeMap<SubmitNodeCollection> ip_getSubmitsPerOrder() {
        return submitsPerOrder;
    }
    
    @Override
    public void ip_setSubmitsPerOrder(Int2ObjectAVLTreeMap<SubmitNodeCollection> submitsPerOrder) {
        this.submitsPerOrder = submitsPerOrder;
    }
}

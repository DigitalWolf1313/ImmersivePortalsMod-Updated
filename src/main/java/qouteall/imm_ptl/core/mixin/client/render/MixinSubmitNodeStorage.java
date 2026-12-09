package qouteall.imm_ptl.core.mixin.client.render;

import it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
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
    
    // Other mods own storages of their own and end their frames in the middle of the main frame.
    // Iris does this for its hand storage once per level render, even when no shader pack is active.
    // Each such call would reset the pooled collections that an enclosing portal view has not drawn yet.
    // A second call removes them, and the player and other translucent entities of that view vanish.
    @Inject(method = "endFrame", at = @At("HEAD"))
    private void ip_onEndFrame(CallbackInfo ci) {
        GameRenderer gameRenderer = Minecraft.getInstance().gameRenderer;
        if (gameRenderer != null && gameRenderer.getSubmitNodeStorage() == (Object) this) {
            IPSubmitNodePool.endFrame();
        }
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

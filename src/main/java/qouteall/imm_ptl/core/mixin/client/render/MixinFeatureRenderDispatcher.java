package qouteall.imm_ptl.core.mixin.client.render;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import qouteall.imm_ptl.core.ducks.IEFeatureRenderDispatcher;

@Mixin(FeatureRenderDispatcher.class)
public class MixinFeatureRenderDispatcher implements IEFeatureRenderDispatcher {
    @Mutable
    @Shadow
    @Final
    private MultiBufferSource.BufferSource bufferSource;
    
    @Mutable
    @Shadow
    @Final
    private OutlineBufferSource outlineBufferSource;
    
    @Mutable
    @Shadow
    @Final
    private MultiBufferSource.BufferSource crumblingBufferSource;
    
    @Override
    public MultiBufferSource.BufferSource ip_getBufferSource() {
        return bufferSource;
    }
    
    @Override
    public OutlineBufferSource ip_getOutlineBufferSource() {
        return outlineBufferSource;
    }
    
    @Override
    public MultiBufferSource.BufferSource ip_getCrumblingBufferSource() {
        return crumblingBufferSource;
    }
    
    @Override
    public void ip_setBufferSources(
        MultiBufferSource.BufferSource bufferSource,
        OutlineBufferSource outlineBufferSource,
        MultiBufferSource.BufferSource crumblingBufferSource
    ) {
        this.bufferSource = bufferSource;
        this.outlineBufferSource = outlineBufferSource;
        this.crumblingBufferSource = crumblingBufferSource;
    }
}

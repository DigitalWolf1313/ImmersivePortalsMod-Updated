package qouteall.imm_ptl.core.mixin.client.render;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.resources.model.sprite.AtlasManager;
import net.minecraft.client.resources.model.ModelManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import qouteall.imm_ptl.core.ducks.IEFeatureRenderDispatcher;

@Mixin(FeatureRenderDispatcher.class)
public class MixinFeatureRenderDispatcher implements IEFeatureRenderDispatcher {
    @Shadow
    @Final
    @Mutable
    private StagedVertexBuffer stagedVertexBuffer;
    
    @Shadow
    @Final
    private ModelManager modelManager;
    
    @Shadow
    @Final
    private AtlasManager atlasManager;
    
    @Shadow
    @Final
    private Font font;
    
    @Shadow
    @Final
    private GameRenderState gameRenderState;
    
    @Override
    public StagedVertexBuffer ip_getStagedVertexBuffer() {
        return stagedVertexBuffer;
    }
    
    @Override
    public void ip_setStagedVertexBuffer(StagedVertexBuffer stagedVertexBuffer) {
        this.stagedVertexBuffer = stagedVertexBuffer;
    }
    
    @Override
    public FeatureRenderDispatcher ip_createSibling(RenderBuffers renderBuffers) {
        return new FeatureRenderDispatcher(renderBuffers, modelManager, atlasManager, font, gameRenderState);
    }
}

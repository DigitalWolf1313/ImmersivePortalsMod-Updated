package qouteall.imm_ptl.core.compat.mixin.createfly;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.compat.CreateFlyPortalCompat;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;

@Pseudo
@Mixin(targets = "com.zurrtum.create.client.flywheel.impl.event.RenderContextImpl", remap = false)
public abstract class MixinCreateFlyRenderContext implements CreateFlyPortalCompat.Context {
    @Shadow
    public LevelRenderState levelRenderState;
    
    @Shadow
    public Matrix4fc projection;
    
    @Shadow
    public abstract void updateProjection(Matrix4fc projection);
    
    @Shadow
    public abstract void afterSolid();
    
    @Inject(method = "update", require = 0, at = @At("HEAD"))
    private void iPortals$useCurrentRenderState(ClientLevel level, float partialTick, CallbackInfo ci) {
        levelRenderState = ((IEWorldRenderer) Minecraft.getInstance().levelRenderer).ip_getLevelRenderState();
    }
    
    @Inject(method = "afterSolid", require = 0, at = @At("HEAD"))
    private void iPortals$onDraw(CallbackInfo ci) {
        CreateFlyPortalCompat.onDraw(
            new CreateFlyPortalCompat.View(this, levelRenderState, new Matrix4f(projection))
        );
    }
    
    @Override
    public void iPortals$redraw(CreateFlyPortalCompat.View view) {
        levelRenderState = view.state();
        updateProjection(view.projection());
        afterSolid();
    }
}

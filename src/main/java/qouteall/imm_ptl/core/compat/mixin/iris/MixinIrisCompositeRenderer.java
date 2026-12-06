package qouteall.imm_ptl.core.compat.mixin.iris;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.irisshaders.iris.pipeline.CompositeRenderer;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.system.MemoryStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.compat.iris_compatibility.ExperimentalIrisPortalRenderer;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

import java.nio.IntBuffer;

@Mixin(value = CompositeRenderer.class, remap = false)
public class MixinIrisCompositeRenderer {
    @WrapOperation(
        method = "renderAll",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/renderpearl/backend/opengl/GlStateManager;_drawElements(IIIJ)V"
        )
    )
    private void iPortals$skipScaledPortalCompositePass(
        int mode, int count, int type, long indices,
        Operation<Void> original
    ) {
        if (IPCGlobal.renderer instanceof ExperimentalIrisPortalRenderer
            && PortalRendering.isRendering()) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                IntBuffer viewport = stack.mallocInt(4);
                GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, viewport);
                var mainTarget = Minecraft.getInstance().gameRenderer.mainRenderTarget();
                if (viewport.get(2) != mainTarget.width || viewport.get(3) != mainTarget.height) {
                    return;
                }
            }
        }
        original.call(mode, count, type, indices);
    }
}

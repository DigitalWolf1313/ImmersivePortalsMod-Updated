package qouteall.imm_ptl.core.compat.mixin.iris;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.irisshaders.iris.pathways.HandRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.render.CrossPortalEntityRenderer;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

/**
 * When rendering a same-dimension portal, Immersive Portals forces
 * {@link Camera#isDetached()} to return {@code true} so that the player's own body
 * renders through the portal (see {@code MixinCamera.onIsThirdPerson}).
 * Iris's {@link HandRenderer#canRender} however skips the hand for detached cameras,
 * so the hand disappears through same-dimension portals when a shader pack is active.
 * The override only applies to a first-person camera, because in third person the camera is really detached.
 * Cross-dimension portals are unaffected because the camera is never detached there.
 * <p>
 * Iris draws the hand itself and never goes through vanilla's {@code renderItemInHand},
 * so the hand-hiding flag of the portal view has to be checked here as well.
 */
@Mixin(value = HandRenderer.class, remap = false)
public class MixinIrisHandRenderer {
    // Returning false also makes Iris skip the translucent hand pass but still end its buffer frame.
    @Inject(method = "canRender", at = @At("HEAD"), cancellable = true)
    private void iPortals$hideHandInPortalView(
        Camera camera, GameRenderer gameRenderer, CallbackInfoReturnable<Boolean> cir
    ) {
        if (WorldRenderInfo.isRendering() && !((IEGameRenderer) gameRenderer).ip_getDoRenderHand()) {
            cir.setReturnValue(false);
        }
    }
    
    @WrapOperation(
        method = "canRender",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;isDetached()Z"
        )
    )
    private boolean iPortals$notDetachedWhenRenderingPlayerThroughPortal(
        Camera camera, Operation<Boolean> original
    ) {
        if (CrossPortalEntityRenderer.shouldRenderPlayerDefault() &&
            Minecraft.getInstance().options.getCameraType().isFirstPerson()
        ) {
            return false;
        }
        return original.call(camera);
    }
}

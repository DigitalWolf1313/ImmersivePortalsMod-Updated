package qouteall.imm_ptl.core.compat.mixin.distanthorizons;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.seibel.distanthorizons.common.render.blaze.wrappers.RenderPassWrapper;
import com.seibel.distanthorizons.common.render.blaze.wrappers.texture.BlazeTextureViewWrapper;
import com.seibel.distanthorizons.common.render.blaze.wrappers.texture.IDhBlazeTexture;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.compat.IPDistantHorizonsCompat;
import qouteall.imm_ptl.core.render.IPBackend;
import qouteall.imm_ptl.core.render.StencilTargetHelper;
import qouteall.q_misc_util.Helper;

import java.util.function.Supplier;

/**
 * The Blaze3D backend of Distant Horizons copies its LODs into Minecraft's color texture
 * with a dummy depth texture that has no stencil bits.
 * The portal renderer's stencil test is then skipped, so a portal view's LODs cover the whole screen.
 * Minecraft's own depth-stencil texture is used for the copy while the stencil test is active.
 * The copy pipeline neither tests nor writes depth, so the depth contents stay unchanged.
 */
@Pseudo
@Mixin(
    targets = "com.seibel.distanthorizons.common.render.blaze.apply.BlazeDhCopyRenderer",
    remap = false
)
public abstract class MixinDistantHorizonsBlazeCopyRenderer {
    @Unique
    private BlazeTextureViewWrapper ip$mcDepthWrapper;
    
    @Unique
    private static boolean ip$loggedVulkanStencil = false;
    
    @WrapOperation(
        method = "render",
        at = @At(
            value = "NEW",
            target = "Lcom/seibel/distanthorizons/common/render/blaze/wrappers/RenderPassWrapper;"
        ),
        remap = false,
        require = 0
    )
    private RenderPassWrapper ip$useStencilDepthForCopy(
        Supplier<String> nameGetter,
        IDhBlazeTexture colorTexture,
        IDhBlazeTexture depthTexture,
        Operation<RenderPassWrapper> original
    ) {
        IDhBlazeTexture stencilDepth = ip$getStencilDepth();
        return original.call(nameGetter, colorTexture, stencilDepth != null ? stencilDepth : depthTexture);
    }
    
    @Unique
    private IDhBlazeTexture ip$getStencilDepth() {
        // A Unique field is not set by the target's constructor, so it is created on first use.
        if (ip$mcDepthWrapper == null) {
            ip$mcDepthWrapper = new BlazeTextureViewWrapper();
        }
        
        GpuTexture vulkanDepth = IPDistantHorizonsCompat.getVulkanStencilDepth();
        if (vulkanDepth != null) {
            ip$mcDepthWrapper.tryWrap(vulkanDepth);
            if (!ip$loggedVulkanStencil) {
                ip$loggedVulkanStencil = true;
                Helper.LOGGER.info("Distant Horizons Blaze copy now uses the portal stencil on Vulkan");
            }
            return ip$mcDepthWrapper;
        }
        
        if (IPBackend.isVulkan() || !GL11.glIsEnabled(GL11.GL_STENCIL_TEST)) {
            return null;
        }
        
        if (!(Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTexture() instanceof GlTexture depthTexture)) {
            return null;
        }
        if (!StencilTargetHelper.isDepthStencilTexture(depthTexture.glId())) {
            return null;
        }
        
        ip$mcDepthWrapper.tryWrap(depthTexture);
        return ip$mcDepthWrapper;
    }
}

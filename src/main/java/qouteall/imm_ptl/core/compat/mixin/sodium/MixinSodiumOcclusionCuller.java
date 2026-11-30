package qouteall.imm_ptl.core.compat.mixin.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.GraphDirection;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.OcclusionCuller;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.OcclusionCuller.GraphOcclusionVisitor;
import net.caffeinemc.mods.sodium.client.render.chunk.occlusion.OcclusionCuller.VisibilityTestingVisitor;
import net.caffeinemc.mods.sodium.client.render.chunk.storage.SectionStorage;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.util.collections.WriteQueue;
import net.caffeinemc.mods.sodium.client.util.task.CancellationToken;
import net.minecraft.core.SectionPos;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumPortalCullInfo;

// The section search runs on Sodium's async cull thread.
// The portal state it uses comes from SodiumPortalCullInfo, which the cull task captured on the main thread.
@Mixin(OcclusionCuller.class)
public abstract class MixinSodiumOcclusionCuller {
    @Shadow(remap = false)
    @Final
    private SectionStorage sections;
    
    @Shadow(remap = false)
    private int outOfWorldRadius;
    
    @Shadow(remap = false)
    private static boolean isWithinFrustum(Viewport viewport, RenderSection section) {
        throw new RuntimeException();
    }
    
    @Shadow(remap = false)
    protected abstract void visitNode(
        WriteQueue<RenderSection> queue, RenderSection section, int outgoingDirection,
        boolean hasLocalPath, boolean hasRegularPath, boolean hasWidePath
    );
    
    @Unique
    private @Nullable SectionPos ip_modifiedStartPoint;
    
    // The packed sections that the flat portal opening passes through.
    // It is the search start when not null.
    @Unique
    private long @Nullable [] ip_openingSections;
    
    // Updates the iteration start point modification value.
    @SuppressWarnings("ConstantValue")
    @ModifyVariable(
        method = "findVisible", at = @At("HEAD"), argsOnly = true, remap = false
    )
    boolean modifyUseOcclusionCulling(
        boolean originalValue,
        GraphOcclusionVisitor visitorWide, GraphOcclusionVisitor visitorRegular,
        VisibilityTestingVisitor visitorLocal,
        Viewport viewport, float searchDistanceRegular, float searchDistanceLocal,
        boolean useOcclusionCulling, CancellationToken cancellationToken
    ) {
        ip_modifiedStartPoint = null;
        ip_openingSections = null;
        
        SodiumPortalCullInfo info = SodiumPortalCullInfo.ACTIVE.get();
        if (info == null) {
            return originalValue;
        }
        
        info.tolerantFrustumTestFail = false;
        ip_modifiedStartPoint = info.modifiedStartPoint;
        ip_openingSections = info.openingSections;
        
        if (ip_modifiedStartPoint != null) {
            RenderSection renderSection = sections.getCurrent(
                ip_modifiedStartPoint.x(), ip_modifiedStartPoint.y(), ip_modifiedStartPoint.z()
            );
            if (renderSection != null && !isWithinFrustum(viewport, renderSection)) {
                info.tolerantFrustumTestFail = true;
            }
        }
        
        return info.useOcclusionCulling;
    }
    
    // Starts the search from the opening sections.
    // The opening sections have all incoming directions, so every path out of them is considered.
    // The outward direction restriction still uses the camera section,
    // which is valid for rays from the camera.
    @Inject(method = "init", at = @At("HEAD"), cancellable = true, remap = false)
    private void onInit(WriteQueue<RenderSection> queue, CallbackInfo ci) {
        long[] openingSections = ip_openingSections;
        if (openingSections == null) {
            return;
        }
        
        // The cancelled init would have set this, and a stale value makes the out-of-world search run.
        outOfWorldRadius = -1;
        
        for (long packed : openingSections) {
            RenderSection section = sections.getCurrent(
                SectionPos.x(packed), SectionPos.y(packed), SectionPos.z(packed)
            );
            if (section == null) {
                continue;
            }
            
            // The visit resets the section on its first visit and may enqueue it.
            // Visiting from every direction gives the section all incoming directions.
            for (int direction = 0; direction < GraphDirection.COUNT; direction++) {
                visitNode(queue, section, direction, true, true, true);
            }
            
            // The angle culling treats the opening section as an origin, so it starts unrestricted.
            section.setOriginAngles();
        }
        
        ci.cancel();
    }
    
    // Applies the start point modification.
    @Redirect(
        method = "findVisible",
        at = @At(
            value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/viewport/Viewport;getChunkCoord()Lnet/minecraft/core/SectionPos;",
            remap = true
        ),
        remap = false
    )
    private SectionPos redirectGetChunkCoordInFindVisible(Viewport instance) {
        if (ip_modifiedStartPoint != null) {
            return ip_modifiedStartPoint;
        }
        
        return instance.getChunkCoord();
    }
    
    // When the iteration start point is outside of the frustum,
    // the early frustum test failures are tolerated to avoid wrongly halting the iteration.
    @Inject(
        method = "isWithinFrustum", at = @At("RETURN"), cancellable = true,
        remap = false
    )
    private static void onIsOutsideFrustum(
        Viewport viewport, RenderSection section,
        CallbackInfoReturnable<Boolean> cir
    ) {
        SodiumPortalCullInfo info = SodiumPortalCullInfo.ACTIVE.get();
        if (info != null && info.tolerantFrustumTestFail) {
            boolean withinFrustum = cir.getReturnValueZ();
            if (withinFrustum) {
                // The frustum test becomes normal once a section in the frustum is found.
                info.tolerantFrustumTestFail = false;
            }
            cir.setReturnValue(true);
        }
    }
}

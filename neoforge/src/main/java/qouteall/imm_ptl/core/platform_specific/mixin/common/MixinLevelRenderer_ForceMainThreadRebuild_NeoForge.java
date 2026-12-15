package qouteall.imm_ptl.core.platform_specific.mixin.common;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import qouteall.imm_ptl.core.render.ForceMainThreadRebuild;

import java.util.List;

/**
 * NeoForge patches the section compile calls in LevelRenderer to pass the additional renderers.
 * The vanilla one-argument overloads are no longer called there.
 */
@Mixin(LevelRenderer.class)
public class MixinLevelRenderer_ForceMainThreadRebuild_NeoForge {
    // Sections that are not rebuilt synchronously by vanilla are rebuilt on the main thread while the flag is set.
    @WrapOperation(
        method = "compileSections",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;compileAsync(Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Ljava/util/List;)V"
        )
    )
    private void ip_compileOnMainThreadWhenForced(
        SectionRenderDispatcher.RenderSection section,
        RenderSectionRegion region,
        List<AddSectionGeometryEvent.AdditionalSectionRenderer> additional,
        Operation<Void> original
    ) {
        // The view area returns null for sections outside of it.
        if (section == null) {
            return;
        }
        
        if (ForceMainThreadRebuild.isCurrentFrameForceMainThreadRebuild()) {
            section.compileSync(region, additional);
        }
        else {
            original.call(section, region, additional);
        }
    }
    
    // The synchronous compile call in the same loop has the same null section case.
    @WrapOperation(
        method = "compileSections",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;compileSync(Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Ljava/util/List;)V"
        )
    )
    private void ip_skipNullSectionSyncCompile(
        SectionRenderDispatcher.RenderSection section,
        RenderSectionRegion region,
        List<AddSectionGeometryEvent.AdditionalSectionRenderer> additional,
        Operation<Void> original
    ) {
        if (section == null) {
            return;
        }
        
        original.call(section, region, additional);
    }
}

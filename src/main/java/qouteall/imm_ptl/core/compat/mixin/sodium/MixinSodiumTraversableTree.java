package qouteall.imm_ptl.core.compat.mixin.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.lists.CoordinateSectionVisitor;
import net.caffeinemc.mods.sodium.client.render.chunk.tree.TraversableTree;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumInterface;
import qouteall.imm_ptl.core.render.FrustumCuller;

@Mixin(value = TraversableTree.class, remap = false)
public class MixinSodiumTraversableTree {
    @Shadow
    protected Viewport viewport;
    
    // The traversal tests sections with Sodium's own frustum methods, which the culler does not hook.
    // Every tree type is read through this traversal, so the culler applies the same way while the camera moves.
    // The whole padded section box is tested, so a partly visible section is kept.
    @Redirect(
        method = "traverse(IIII)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/lists/CoordinateSectionVisitor;visit(III)V"
        )
    )
    private void ip_visitIfNotCulled(CoordinateSectionVisitor visitor, int x, int y, int z) {
        FrustumCuller culler = SodiumInterface.getFrustumCullerForCurrentThread();
        if (culler != null) {
            var transform = viewport.getTransform();
            float centerX = ((x << 4) + 8) - transform.intX - transform.fracX;
            float centerY = ((y << 4) + 8) - transform.intY - transform.fracY;
            float centerZ = ((z << 4) + 8) - transform.intZ - transform.fracZ;
            float radius = Viewport.CHUNK_SECTION_PADDED_RADIUS;
            
            if (culler.canDetermineInvisibleWithCameraCoord(
                centerX - radius, centerY - radius, centerZ - radius,
                centerX + radius, centerY + radius, centerZ + radius
            )) {
                return;
            }
        }
        
        visitor.visit(x, y, z);
    }
}

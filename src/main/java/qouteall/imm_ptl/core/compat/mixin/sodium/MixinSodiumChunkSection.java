package qouteall.imm_ptl.core.compat.mixin.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.util.SodiumChunkSection;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SodiumChunkSection.class, remap = false)
public class MixinSodiumChunkSection {
    @Shadow
    @Final
    @Mutable
    private ChunkRenderMatrices matrices;
    
    // The matrices refer to the projection matrix of the game renderer, which every portal view overwrites.
    // The translucent layer of the outer view is drawn after the portal views,
    // so it would use the projection of a portal view, which has a different view bobbing.
    // Copying the matrices keeps the ones that the outer view had when its terrain was prepared.
    @Inject(method = "<init>", at = @At("RETURN"))
    private void ip_snapshotMatrices(CallbackInfo ci) {
        matrices = new ChunkRenderMatrices(
            new Matrix4f(matrices.projection()),
            new Matrix4f(matrices.modelView())
        );
    }
}

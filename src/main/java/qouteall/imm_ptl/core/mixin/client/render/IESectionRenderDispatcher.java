package qouteall.imm_ptl.core.mixin.client.render;

import net.minecraft.client.renderer.ChunkBufferBuilderPack;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkRenderDispatcher.class)
public interface IESectionRenderDispatcher {
    @Accessor("fixedBuffers")
    ChunkBufferBuilderPack ip_getFixedBuffers();
    
    @Mutable
    @Accessor("fixedBuffers")
    void ip_setFixedBuffers(ChunkBufferBuilderPack arg);
}

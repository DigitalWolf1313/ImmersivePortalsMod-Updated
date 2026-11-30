package qouteall.imm_ptl.core.compat.mixin.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = UniformBufferManager.class, remap = false)
public interface IESodiumUniformBufferManager {
    @Accessor("hasUpdatedThisFrame")
    void ip_setHasUpdatedThisFrame(boolean value);
}

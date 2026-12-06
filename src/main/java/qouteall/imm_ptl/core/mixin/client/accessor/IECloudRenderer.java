package qouteall.imm_ptl.core.mixin.client.accessor;

import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;

@Mixin(CloudRenderer.class)
public interface IECloudRenderer {
    @Invoker("prepare")
    Optional<CloudRenderer.TextureData> ip_prepare(ResourceManager manager, ProfilerFiller profiler);
    
    @Invoker("apply")
    void ip_apply(Optional<CloudRenderer.TextureData> data, ResourceManager manager, ProfilerFiller profiler);
}

package qouteall.imm_ptl.peripheral.mixin.common.alternate_dimension;

import net.minecraft.core.HolderGetter;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseRouterData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(NoiseRouterData.class)
public interface IENoiseRouterData {
    @Invoker("end")
    public static NoiseRouter ip_end(HolderGetter<DensityFunction> holderGetter){
        throw new RuntimeException();
    }
    
    @Invoker("simpleRouter")
    public static NoiseRouter ip_simpleRouter(DensityFunction fullNoise) {
        throw new RuntimeException();
    }
    
    @Invoker("postProcess")
    public static DensityFunction ip_postProcess(DensityFunction slide, int cellSizeXz, int cellSizeY) {
        throw new RuntimeException();
    }
    
    @Invoker("slideEndLike")
    public static DensityFunction ip_slideEndLike(DensityFunction densityFunction, int i, int j) {
        throw new RuntimeException();
    }
    
    @Invoker("getFunction")
    public static DensityFunction ip_getFunction(HolderGetter<DensityFunction> holderGetter, ResourceKey<DensityFunction> resourceKey) {
        throw new RuntimeException();
    }
    
    @Accessor("BASE_3D_NOISE_END")
    public static ResourceKey<DensityFunction> get_BASE_3D_NOISE_END(){throw new RuntimeException();}
    
    
    
}

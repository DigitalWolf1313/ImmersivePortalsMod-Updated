package qouteall.imm_ptl.core.mixin.common.miscellaneous;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;

@Mixin(StructureTemplate.Palette.class)
public class MixinStructureTemplatePalette {
    // Templates are shared by all dimensions, so dimensions generating structures on different worker threads
    // can fill the same unsynchronized cache at once and throw ConcurrentModificationException.
    @WrapMethod(method = "blocks(Lnet/minecraft/world/level/block/Block;)Ljava/util/List;")
    private List<StructureTemplate.StructureBlockInfo> ip_synchronizedBlocks(
        Block filter, Operation<List<StructureTemplate.StructureBlockInfo>> original
    ) {
        synchronized (this) {
            return original.call(filter);
        }
    }
}

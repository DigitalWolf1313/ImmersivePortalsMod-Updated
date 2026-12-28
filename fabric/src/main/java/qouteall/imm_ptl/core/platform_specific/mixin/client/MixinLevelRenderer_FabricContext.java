package qouteall.imm_ptl.core.platform_specific.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.fabricmc.fabric.impl.client.rendering.level.LevelRenderContextImpl;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import qouteall.imm_ptl.core.platform_specific.IEFabricRenderContextHolder;

@Mixin(LevelRenderer.class)
public class MixinLevelRenderer_FabricContext implements IEFabricRenderContextHolder {
    @Unique
    private LevelRenderContextImpl ip_fabricRenderContext;

    @Override
    public void ip_setFabricRenderContext(LevelRenderContextImpl context) {
        ip_fabricRenderContext = context;
    }

    // A portal view of the same dimension overwrites the context while the outer view is still rendering.
    @WrapMethod(method = "render")
    private void ip_keepOuterRenderContext(
        GraphicsResourceAllocator resourceAllocator, boolean renderOutline, CameraRenderState cameraState,
        GpuBufferSlice terrainFog, boolean shouldRenderSky, Operation<Void> original
    ) {
        LevelRenderContextImpl context = ip_fabricRenderContext;
        if (context == null) {
            original.call(resourceAllocator, renderOutline, cameraState, terrainFog, shouldRenderSky);
            return;
        }

        GameRenderer gameRenderer = context.gameRenderer();
        LevelRenderer levelRenderer = context.levelRenderer();
        LevelRenderState levelState = context.levelState();
        ChunkSectionsToRender sections = context.sectionsToRender();
        SubmitNodeCollector nodeCollector = context.submitNodeCollector();
        PoseStack poseStack = context.poseStack();

        RenderPass renderPass = context.renderPass();
        OitStage oitStage = context.oitStage();

        original.call(resourceAllocator, renderOutline, cameraState, terrainFog, shouldRenderSky);

        context.prepare(gameRenderer, levelRenderer, levelState, nodeCollector);
        context.setSectionsToRender(sections);
        context.setPoseStack(poseStack);
        context.setRenderPass(renderPass);
        context.setOitStage(oitStage);
    }
}

package qouteall.imm_ptl.core.platform_specific.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.impl.client.rendering.LevelRendererExtensions;
import net.fabricmc.fabric.impl.client.rendering.level.LevelRenderContextImpl;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.platform_specific.IEFabricRenderContextHolder;

@Mixin(LevelRenderer.class)
public class MixinLevelRenderer_FabricContext implements IEFabricRenderContextHolder {
    @Unique
    private LevelRenderContextImpl ip_fabricRenderContext;

    @Override
    public void ip_setFabricRenderContext(LevelRenderContextImpl context) {
        ip_fabricRenderContext = context;
    }

    // Fabric only prepares the extraction context of the main level renderer.
    // Portal views also extract with other renderers, and their context would have a null camera.
    @Inject(method = "extractLevel", at = @At("HEAD"))
    private void ip_prepareExtractionContext(
        DeltaTracker deltaTracker, Camera camera, float partialTick, CallbackInfo ci
    ) {
        ((LevelRendererExtensions) this).fabric_prepareLevelExtractionContext(deltaTracker);
    }

    // A portal view of the same dimension overwrites the context while the outer view is still rendering.
    @WrapMethod(method = "renderLevel")
    private void ip_keepOuterRenderContext(
        GraphicsResourceAllocator resourceAllocator, DeltaTracker deltaTracker, boolean renderOutline,
        CameraRenderState cameraState, Matrix4fc modelViewMatrix, GpuBufferSlice terrainFog,
        Vector4f fogColor, boolean shouldRenderSky, ChunkSectionsToRender chunkSectionsToRender,
        Operation<Void> original
    ) {
        LevelRenderContextImpl context = ip_fabricRenderContext;
        if (context == null) {
            original.call(
                resourceAllocator, deltaTracker, renderOutline, cameraState, modelViewMatrix,
                terrainFog, fogColor, shouldRenderSky, chunkSectionsToRender
            );
            return;
        }

        GameRenderer gameRenderer = context.gameRenderer();
        LevelRenderer levelRenderer = context.levelRenderer();
        LevelRenderState levelState = context.levelState();
        ChunkSectionsToRender sections = context.sectionsToRender();
        SubmitNodeCollector nodeCollector = context.submitNodeCollector();
        MultiBufferSource.BufferSource bufferSource = context.bufferSource();
        PoseStack poseStack = context.poseStack();

        original.call(
            resourceAllocator, deltaTracker, renderOutline, cameraState, modelViewMatrix,
            terrainFog, fogColor, shouldRenderSky, chunkSectionsToRender
        );

        context.prepare(gameRenderer, levelRenderer, levelState, sections, nodeCollector, bufferSource);
        context.setPoseStack(poseStack);
    }
}

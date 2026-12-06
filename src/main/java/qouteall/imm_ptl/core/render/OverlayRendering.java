package qouteall.imm_ptl.core.render;

import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.renderer.texture.AbstractTexture;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.util.ARGB;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.compat.iris_compatibility.IrisInterface;
import qouteall.imm_ptl.core.compat.sodium_compatibility.SodiumInterface;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.nether_portal.BlockPortalShape;
import qouteall.imm_ptl.core.portal.nether_portal.BreakablePortalEntity;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class OverlayRendering {
    private static final RandomSource random = RandomSource.create();
    
    /**
     * The pose is captured during the entity pass and the overlay is drawn later by {@link #flushPendingOverlays()}.
     * The layer is the portal layer of the world render that the entity pass belongs to.
     */
    private record PendingOverlay(BreakablePortalEntity portal, Matrix4f pose, Matrix3f normal, int layer) {}
    
    private static final List<PendingOverlay> pending = new ArrayList<>();
    
    @Nullable
    private static ByteBufferBuilder byteBuffer;
    
    public static boolean shouldRenderOverlay(Portal portal) {
        if (portal instanceof BreakablePortalEntity breakablePortalEntity) {
            if (breakablePortalEntity.getActualOverlay() != null) {
                return breakablePortalEntity.isInFrontOfPortal(CHelper.getCurrentCameraPos());
            }
        }
        return false;
    }
    
    private static boolean shaderOverlayWarned = false;
    
    public static void onRenderPortalEntity(
        Portal portal,
        PoseStack matrixStack
    ) {
        if (IrisInterface.invoker.isShaders()) {
            if (!shaderOverlayWarned) {
                shaderOverlayWarned = true;
                CHelper.printChat("[Immersive Portals] Portal overlay cannot be rendered with shaders");
            }
            
            return;
        }
        
        if (portal instanceof BreakablePortalEntity breakablePortal) {
            PoseStack.Pose last = matrixStack.last();
            pending.add(new PendingOverlay(
                breakablePortal,
                new Matrix4f(last.pose()),
                new Matrix3f(last.normal()),
                PortalRendering.getPortalLayer()
            ));
        }
    }
    
    public static List<BakedQuad> getQuads(BlockStateModel model, BlockState blockState, Vec3 portalNormal) {
        Direction facing = Direction.getApproximateNearest(portalNormal.x, portalNormal.y, portalNormal.z);
        
        List<BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(random, parts);
        
        List<BakedQuad> result = new ArrayList<>();
        
        for (BlockStateModelPart part : parts) {
            result.addAll(part.getQuads(facing));
            result.addAll(part.getQuads(null));
        }
        
        if (result.isEmpty()) {
            for (BlockStateModelPart part : parts) {
                for (Direction direction : Direction.values()) {
                    result.addAll(part.getQuads(direction));
                }
            }
        }
        
        return result;
    }
    
    /**
     * Draws the overlays queued by the entity pass of the current world render.
     * It must be called after the portal views are rendered, because the portal view area restores depth at the portal plane.
     * The overlay does not write depth, so the translucent terrain behind it is still drawn.
     * The polygon offset keeps the overlay from z-fighting with the portal plane.
     */
    public static void flushPendingOverlays() {
        if (pending.isEmpty()) {
            return;
        }
        
        int layer = PortalRendering.getPortalLayer();
        
        List<PendingOverlay> toRender = new ArrayList<>();
        for (PendingOverlay overlay : pending) {
            if (overlay.layer() == layer) {
                toRender.add(overlay);
            }
        }
        
        // Entries of other layers are stale when the outermost world render reaches here.
        if (layer == 0) {
            pending.clear();
        }
        else {
            pending.removeAll(toRender);
        }
        
        if (toRender.isEmpty()) {
            return;
        }
        
        if (byteBuffer == null) {
            byteBuffer = new ByteBufferBuilder(262144);
        }
        
        BufferBuilder buffer = new BufferBuilder(
            byteBuffer, PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY
        );
        
        for (PendingOverlay overlay : toRender) {
            buildOverlay(overlay, buffer);
        }
        
        MeshData mesh = buffer.build();
        if (mesh == null) {
            return;
        }
        
        Minecraft client = Minecraft.getInstance();
        
        PortalDraw.drawMesh(
            "portal overlay", PortalPipelines.portalOverlay(),
            mesh, client.gameRenderer.mainRenderTarget(),
            new Matrix4f(RenderSystem.getModelViewStack()), null,
            pass -> {
                AbstractTexture atlas = client.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
                pass.setUniform("Sampler0", atlas.getTextureView(), atlas.getSampler());
                pass.setUniform(
                    "Sampler1", client.gameRenderer.overlayTexture().getTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)
                );
                pass.setUniform(
                    "Sampler2", client.gameRenderer.lightmap(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)
                );
            },
            false, false
        );
    }
    
    /**
     * {@link net.minecraft.client.renderer.entity.FallingBlockRenderer}
     */
    private static void buildOverlay(PendingOverlay pendingOverlay, BufferBuilder buffer) {
        BreakablePortalEntity portal = pendingOverlay.portal();
        
        BreakablePortalEntity.OverlayInfo overlay = portal.getActualOverlay();
        
        if (overlay == null) {
            return;
        }
        
        BlockState blockState = overlay.blockState();
        
        if (blockState == null) {
            return;
        }
        
        BlockPortalShape blockPortalShape = portal.blockPortalShape;
        if (blockPortalShape == null) {
            return;
        }
        
        BlockStateModelSet blockRenderManager = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        
        PoseStack matrixStack = new PoseStack();
        matrixStack.last().pose().set(pendingOverlay.pose());
        matrixStack.last().normal().set(pendingOverlay.normal());
        
        Vec3 offset = portal.getNormal().scale(overlay.offset());
        
        Vec3 pos = portal.position();
        
        matrixStack.translate(offset.x, offset.y, offset.z);
        
        BlockStateModel model = blockRenderManager.get(blockState);
        
        List<BakedQuad> quads = getQuads(model, blockState, portal.getNormal());
        
        random.setSeed(0);
        
        for (BlockPos blockPos : blockPortalShape.area) {
            matrixStack.pushPose();
            matrixStack.translate(
                blockPos.getX() - pos.x, blockPos.getY() - pos.y, blockPos.getZ() - pos.z
            );
            
            if (overlay.rotation() != null) {
                matrixStack.rotate(overlay.rotation().toMcQuaternion());
            }
            
            for (BakedQuad quad : quads) {
                SodiumInterface.invoker.markSpriteActive(quad.materialInfo().sprite());
                QuadInstance instance = new QuadInstance();
                instance.setColor(ARGB.colorFromFloat((float) overlay.opacity(), 1.0F, 1.0F, 1.0F));
                instance.setLightCoords(14680304);
                instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);
                buffer.putBakedQuad(matrixStack.last(), quad, instance);
            }
            
            matrixStack.popPose();
        }
    }
}

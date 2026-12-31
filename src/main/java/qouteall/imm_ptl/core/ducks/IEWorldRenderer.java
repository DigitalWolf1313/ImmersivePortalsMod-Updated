package qouteall.imm_ptl.core.ducks;

import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

public interface IEWorldRenderer {
    EntityRenderDispatcher ip_getEntityRenderDispatcher();
    
    ViewArea ip_getBuiltChunkStorage();
    
    void ip_myRenderEntity(
        Entity entity,
        double cameraX,
        double cameraY,
        double cameraZ,
        float partialTick,
        PoseStack matrixStack
    );
    
    /**
     * Submits the entity into a scratch set of nodes and measures the geometry that it submits.
     * Returns the bounds in world space, or null when the entity submits nothing measurable.
     */
    @Nullable
    AABB ip_measureEntityBounds(Entity entity, float partialTick);
    
    LevelRenderState ip_getLevelRenderState();
    
    void ip_setLevelRenderState(LevelRenderState state);
    
    SimpleGizmoCollector ip_getCollectedGizmos();
    
    void ip_setCollectedGizmos(SimpleGizmoCollector collector);
    
    RenderBuffers ip_getRenderBuffers();
    
    SubmitNodeStorage ip_getSubmitNodeStorage();
    
    FeatureRenderDispatcher ip_getFeatureRenderDispatcher();
    
    void ip_setFeatureRenderDispatcher(FeatureRenderDispatcher dispatcher);
    
    void ip_setRenderBuffers(RenderBuffers arg);
    
    Frustum portal_getFrustum();
    
    void portal_setFrustum(Frustum arg);
    
    void portal_fullyDispose();
    
    void portal_setChunkInfoList(ObjectArrayList<SectionRenderDispatcher.RenderSection> arg);
    
    ObjectArrayList<SectionRenderDispatcher.RenderSection> portal_getChunkInfoList();
}

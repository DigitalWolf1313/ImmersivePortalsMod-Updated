package qouteall.imm_ptl.core.compat.sodium_compatibility;

import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkStatus;
import net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTrackerHolder;
import net.caffeinemc.mods.sodium.client.render.texture.SpriteUtil;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.caffeinemc.mods.sodium.client.world.LevelRendererExtension;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.compat.mixin.sodium.IESodiumWorldRenderer;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalManipulation;
import qouteall.imm_ptl.core.render.FrustumCuller;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Environment(EnvType.CLIENT)
public class SodiumInterface {
    
    @Nullable
    public static FrustumCuller frustumCuller = null;
    
    // Stands for a cull task that was created while no culler existed.
    // It never culls, and it stops the task from falling back to the shared culler.
    private static final FrustumCuller EMPTY_CULLER = new FrustumCuller();
    
    // The culler of the cull task that is running on the current thread.
    // It is null on threads that are not running a task.
    private static final ThreadLocal<FrustumCuller> TASK_FRUSTUM_CULLER = new ThreadLocal<>();
    
    // The shared culler is replaced by every view's terrain setup on the main thread.
    // A cull task takes longer than that, so it must keep the culler of the view it was created for.
    public static void enterCullTask(@Nullable FrustumCuller culler) {
        TASK_FRUSTUM_CULLER.set(culler != null ? culler : EMPTY_CULLER);
    }
    
    public static void exitCullTask() {
        TASK_FRUSTUM_CULLER.remove();
    }
    
    /**
     * Returns the culler of the running cull task when the current thread has one.
     * Otherwise returns the culler of the view that is being set up.
     */
    public static @Nullable FrustumCuller getFrustumCullerForCurrentThread() {
        FrustumCuller taskCuller = TASK_FRUSTUM_CULLER.get();
        return taskCuller != null ? taskCuller : frustumCuller;
    }
    
    /**
     * Whether the latest Sodium visible section search was started for a portal view.
     * Vanilla collects visible entities before Sodium updates the terrain in a frame,
     * so entity culling then reads the section visibility left by the previous frame's last portal view.
     */
    public static boolean lastSectionSearchWasForPortal = false;
    
    public static class Invoker {
        public boolean isSodiumPresent() {
            return false;
        }
        
        public Object createNewContext(int renderDistance) {
            return null;
        }
        
        public void switchContextWithCurrentWorldRenderer(Object context) {
        
        }
        
        public void onTeleportedThroughPortal(Portal portal) {
        
        }
        
        public int getVisibleSectionCount() {
            return 0;
        }
        
        public void markSpriteActive(TextureAtlasSprite sprite) {
        
        }
        
        public void onClientChunkLoaded(ClientLevel world, int chunkX, int chunkZ) {
        
        }
        
        public void onClientChunkUnloaded(ClientLevel world, int chunkX, int chunkZ) {
        
        }
    }
    
    public static Invoker invoker = new Invoker();
    
    public static class OnSodiumPresent extends Invoker {
        @Override
        public boolean isSodiumPresent() {
            return true;
        }
        
        // The context belongs to the portal path that is being rendered, and it is reused in later frames.
        // Must be called after the level renderer of the portal view is set.
        @Override
        public Object createNewContext(int renderDistance) {
            SodiumWorldRenderer swr =
                ((LevelRendererExtension) Minecraft.getInstance().levelRenderer).sodium$getWorldRenderer();
            RenderSectionManager renderSectionManager =
                ((IESodiumWorldRenderer) swr).ip_getRenderSectionManager();
            
            List<UUID> portalPath = new ArrayList<>();
            for (Portal portal : PortalRendering.getPortalPath()) {
                portalPath.add(portal.getUUID());
            }
            
            return ((IESodiumRenderSectionManager) renderSectionManager)
                .ip_acquireContext(List.copyOf(portalPath), renderDistance);
        }
        
        @Override
        public void switchContextWithCurrentWorldRenderer(Object context) {
            SodiumWorldRenderer swr =
                ((LevelRendererExtension) Minecraft.getInstance().levelRenderer).sodium$getWorldRenderer();
            
            RenderSectionManager renderSectionManager =
                ((IESodiumWorldRenderer) swr).ip_getRenderSectionManager();
            
            SodiumRenderingContext ctx = (SodiumRenderingContext) context;
            if (!ctx.inside) {
                ctx.owner = renderSectionManager;
            }
            
            // Sodium reloads when the render distance option differs from the one it was set up with.
            // That can replace the manager while a portal view is rendered.
            // The new manager holds no state of the view, so swapping the old state into it would corrupt it.
            if (ctx.owner == renderSectionManager) {
                ((IESodiumRenderSectionManager) renderSectionManager).ip_swapContext(ctx);
            }
            else {
                ctx.inside = false;
                ctx.owner = null;
            }
            
            IESodiumWorldRenderer ieSwr = (IESodiumWorldRenderer) swr;
            
            // Sodium compares the camera state with the last one to detect movement.
            // Each context keeps its own, so the jump between the outer view and a portal view
            // is not treated as camera movement, which would corrupt the translucent sorting triggers
            // and discard the frustum-tested culling results of the view.
            var tmpCameraPos = ieSwr.ip_getLastCameraPos();
            ieSwr.ip_setLastCameraPos(ctx.lastCameraPos);
            ctx.lastCameraPos = tmpCameraPos;
            
            double tmpPitch = ieSwr.ip_getLastCameraPitch();
            ieSwr.ip_setLastCameraPitch(ctx.lastCameraPitch);
            ctx.lastCameraPitch = tmpPitch;
            
            double tmpYaw = ieSwr.ip_getLastCameraYaw();
            ieSwr.ip_setLastCameraYaw(ctx.lastCameraYaw);
            ctx.lastCameraYaw = tmpYaw;
            
            Matrix4f tmpCullMatrix = ieSwr.ip_getCullMatrix();
            ieSwr.ip_setCullMatrix(ctx.cullMatrix);
            ctx.cullMatrix = tmpCullMatrix;
            
            // The terrain update of a portal view replaces the fog parameters of the world renderer.
            // They are swapped as well, so the translucent terrain of the outer view keeps its own fog.
            FogParameters tmpFogParameters = ieSwr.ip_getLastFogParameters();
            FogParameters contextFogParameters = ctx.lastFogParameters;
            ieSwr.ip_setLastFogParameters(
                contextFogParameters != null ? contextFogParameters : tmpFogParameters
            );
            ctx.lastFogParameters = tmpFogParameters;
        }
        
        // The destination dimension was drawn through the portal before the teleportation.
        // Its sections that were loaded in that time are known only to that portal view.
        @Override
        public void onTeleportedThroughPortal(Portal portal) {
            IESodiumRenderSectionManager destManager =
                getRenderSectionManager(ClientWorldLoader.getWorldRenderer(portal.getDestDim()));
            if (destManager != null) {
                destManager.ip_adoptPortalViewResults(List.of(portal.getUUID()));
            }
            
            // The dimension that was left is drawn through the reverse portal from now on.
            Portal reversePortal = PortalManipulation.findReversePortal(portal);
            if (reversePortal == null) {
                return;
            }
            
            IESodiumRenderSectionManager originManager =
                getRenderSectionManager(ClientWorldLoader.getWorldRenderer(portal.level().dimension()));
            if (originManager != null) {
                originManager.ip_stashMainViewAsPortalView(List.of(reversePortal.getUUID()));
            }
        }
        
        private static @Nullable IESodiumRenderSectionManager getRenderSectionManager(
            @Nullable LevelRenderer levelRenderer
        ) {
            if (levelRenderer == null) {
                return null;
            }
            
            SodiumWorldRenderer swr = ((LevelRendererExtension) levelRenderer).sodium$getWorldRenderer();
            if (swr == null) {
                return null;
            }
            
            return (IESodiumRenderSectionManager) ((IESodiumWorldRenderer) swr).ip_getRenderSectionManager();
        }
        
        @Override
        public int getVisibleSectionCount() {
            SodiumWorldRenderer swr =
                ((LevelRendererExtension) Minecraft.getInstance().levelRenderer).sodium$getWorldRenderer();
            return swr.getVisibleChunkCount();
        }
        
        @Override
        public void markSpriteActive(TextureAtlasSprite sprite) {
            SpriteUtil.markSpriteActive(sprite);
        }
        
        @Override
        public void onClientChunkLoaded(ClientLevel world, int chunkX, int chunkZ) {
            ChunkTrackerHolder.get(world)
                .onChunkStatusAdded(chunkX, chunkZ, ChunkStatus.FLAG_HAS_BLOCK_DATA);
        }
        
        @Override
        public void onClientChunkUnloaded(ClientLevel world, int chunkX, int chunkZ) {
            ChunkTrackerHolder.get(world)
                .onChunkStatusRemoved(chunkX, chunkZ, ChunkStatus.FLAG_HAS_BLOCK_DATA);
        }
    }
    
}

package qouteall.imm_ptl.core.render.context_management;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.ducks.IECamera;
import qouteall.imm_ptl.core.ducks.IEGameRenderer;
import qouteall.imm_ptl.core.mixin.client.multiworld_awareness.MixinFogRenderer;
import qouteall.imm_ptl.core.portal.Portal;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * {@link FogRenderer}
 * {@link qouteall.imm_ptl.core.mixin.client.multiworld_awareness.MixinFogRenderer}
 */
@SuppressWarnings("SpellCheckingInspection")
public class FogRendererContext {
    public static Consumer<FogRendererContext> copyContextFromObject;
    public static Consumer<FogRendererContext> copyContextToObject;
    public static Supplier<Vec3> getCurrentFogColor;
    
    public static StaticFieldsSwappingManager<FogRendererContext> swappingManager;
    
    /**
     * True while the fog setup only serves to read the fog color.
     * Such a setup must not change the smoothed rain fog of any view.
     */
    public static boolean colorOnlyQuery = false;
    
    public static void init() {
        // The fog environments hold no per-dimension state, so there is nothing to copy.
        copyContextFromObject = context -> {
        };

        copyContextToObject = context -> {
        };

        getCurrentFogColor = FogRendererContext::getFogColorForCurrentView;
        
        swappingManager = new StaticFieldsSwappingManager<>(
            copyContextFromObject, copyContextToObject, false,
            FogRendererContext::new
        );
        
        
    }
    
    public static void update() {
        if (swappingManager == null) {
            init();
        }

        swappingManager.setOuterDimension(RenderStates.originalPlayerDimension);
        swappingManager.resetChecks();
        if (ClientWorldLoader.getIsInitialized()) {
            ClientWorldLoader.getClientWorlds().forEach(world -> {
                ResourceKey<Level> dimension = world.dimension();
                swappingManager.contextMap.computeIfAbsent(
                    dimension,
                    k -> new StaticFieldsSwappingManager.ContextRecord<>(
                        dimension,
                        new FogRendererContext(),
                        dimension != RenderStates.originalPlayerDimension
                    )
                );
            });
        }
    }
    
    /**
     * Returns the rendering portal's destination, so that biome-based colors
     * do not change when the virtual camera moves.
     * Returns the given position when no portal is rendering.
     */
    public static Vec3 getBiomeSamplingPos(Vec3 cameraPos) {
        if (PortalRendering.isRendering()) {
            Portal portal = PortalRendering.getRenderingPortal();
            if (portal != null) {
                return portal.getDestPos();
            }
        }
        return cameraPos;
    }
    
    public static Vec3 getFogColorOf(
        ClientLevel destWorld, Vec3 pos
    ) {
        Minecraft client = Minecraft.getInstance();
        
        
        ClientLevel oldWorld = client.level;
        
        ResourceKey<Level> newWorldKey = destWorld.dimension();
        
        swappingManager.contextMap.computeIfAbsent(
            newWorldKey,
            k -> new StaticFieldsSwappingManager.ContextRecord<>(
                k, new FogRendererContext(), true
            )
        );
        
        swappingManager.pushSwapping(newWorldKey);
        client.level = destWorld;
        
        Camera newCamera = new Camera();
        ((IECamera) newCamera).ip_resetState(pos, destWorld);
        ((IECamera) newCamera).portal_setFocusedEntity(client.getCameraEntity());
        
        Profiler.get().push("get_fog_color");
        try {
            return computeFogColor(newCamera, destWorld);
        }
        finally {
            swappingManager.popSwapping();
            client.level = oldWorld;
            Profiler.get().pop();
            
        }
    }

    public static Vec3 getFogColorForCurrentView() {
        Minecraft client = Minecraft.getInstance();
        ClientLevel world = client.level;
        if (world == null) {
            throw new IllegalStateException("Cannot compute fog color without a client world");
        }
        return computeFogColor(client.gameRenderer.mainCamera(), world);
    }

    private static Vec3 computeFogColor(Camera camera, ClientLevel world) {
        boolean oldColorOnlyQuery = colorOnlyQuery;
        colorOnlyQuery = true;
        try {
            return computeFogColorInternal(camera, world);
        }
        finally {
            colorOnlyQuery = oldColorOnlyQuery;
        }
    }
    
    private static Vec3 computeFogColorInternal(Camera camera, ClientLevel world) {
        Minecraft client = Minecraft.getInstance();
        float partialTick = RenderStates.getPartialTick();
        FogRenderer fogRenderer = ((IEGameRenderer) client.gameRenderer).ip_getFogRenderer();
        Vector4f color = fogRenderer.setupFog(
            camera,
            client.options.getEffectiveRenderDistance(),
            client.getDeltaTracker(),
            client.gameRenderer.bossOverlayWorldDarkening(partialTick),
            world,
            false
        ).color;
        return new Vec3(color.x(), color.y(), color.z());
    }
    
    public static void onPlayerTeleport(ResourceKey<Level> from, ResourceKey<Level> to) {
        swappingManager.updateOuterDimensionAndChangeContext(to);
        
    }
    
}

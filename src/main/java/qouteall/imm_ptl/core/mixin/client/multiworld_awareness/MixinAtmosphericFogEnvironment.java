package qouteall.imm_ptl.core.mixin.client.multiworld_awareness;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qouteall.imm_ptl.core.render.context_management.FogRendererContext;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Mixin(AtmosphericFogEnvironment.class)
public class MixinAtmosphericFogEnvironment {
    @Shadow
    private float rainFogMultiplier;
    
    // Vanilla keeps one smoothed rain fog value in this shared environment object.
    // The value is stored per view, because a portal view samples the sky light and biome at its own virtual camera.
    // Keying by dimension would let a portal into a cave or another biome of the same dimension change the outer view's fog.
    @Unique
    private Map<List<Object>, Float> ip_rainFogMultipliers;
    
    // The rain fog value that was in the field before a query that only reads the fog color.
    @Unique
    private float ip_rainFogBeforeColorQuery;
    
    // Mixin does not run field initializers for the target class, so the map is created on first use.
    @Unique
    private Map<List<Object>, Float> ip_getRainFogMultipliers() {
        if (ip_rainFogMultipliers == null) {
            ip_rainFogMultipliers = new HashMap<>();
        }
        return ip_rainFogMultipliers;
    }
    
    @Unique
    private static List<Object> ip_keyOfView(ClientLevel level) {
        return List.of(level.dimension(), WorldRenderInfo.getRenderingDescription());
    }
    
    @Inject(method = "setupFog", at = @At("HEAD"))
    private void ip_loadRainFogOfView(
        FogData fog, Camera camera, ClientLevel level, float renderDistance, DeltaTracker deltaTracker,
        CallbackInfo ci
    ) {
        if (FogRendererContext.colorOnlyQuery) {
            ip_rainFogBeforeColorQuery = rainFogMultiplier;
            return;
        }
        
        Map<List<Object>, Float> map = ip_getRainFogMultipliers();
        Float stored = map.get(ip_keyOfView(level));
        if (stored == null) {
            // A view that appears for the first time starts from the outer view of its dimension.
            stored = map.getOrDefault(List.of(level.dimension(), List.of()), 0.0F);
        }
        rainFogMultiplier = stored;
    }
    
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void ip_storeRainFogOfView(
        FogData fog, Camera camera, ClientLevel level, float renderDistance, DeltaTracker deltaTracker,
        CallbackInfo ci
    ) {
        if (FogRendererContext.colorOnlyQuery) {
            rainFogMultiplier = ip_rainFogBeforeColorQuery;
            return;
        }
        
        Map<List<Object>, Float> map = ip_getRainFogMultipliers();
        if (map.size() > 256) {
            map.clear();
        }
        map.put(ip_keyOfView(level), rainFogMultiplier);
    }
}

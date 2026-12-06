package qouteall.imm_ptl.core.mixin.client.render;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LevelHeightAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.ducks.IESectionUpdateTracker;

import java.lang.reflect.Constructor;

/**
 * The vanilla tracker keeps the dirty states in a storage that is centered on the camera.
 * Repositioning it marks the states whose sections changed as dirty and loses the others.
 * A same-dimension portal view shares the extractor with the outer view, so the two cameras would reposition it every frame.
 * This replaces the storage with a map that does not depend on the camera.
 */
@Mixin(SectionUpdateTracker.class)
public class MixinSectionUpdateTracker implements IESectionUpdateTracker {
    @Unique
    private final Long2ObjectOpenHashMap<SectionUpdateTracker.SectionDirtyState> ip_states =
        new Long2ObjectOpenHashMap<>();
    
    @Unique
    private int ip_minSectionY;
    
    @Unique
    private int ip_maxSectionY;
    
    @Unique
    private static Constructor<SectionUpdateTracker.SectionDirtyState> ip_stateConstructor;
    
    @Inject(method = "<init>", at = @At("TAIL"))
    private void ip_onInit(LevelHeightAccessor levelHeightAccessor, int renderDistance, CallbackInfo ci) {
        ip_minSectionY = levelHeightAccessor.getMinSectionY();
        ip_maxSectionY = levelHeightAccessor.getMaxSectionY();
    }
    
    @Unique
    private SectionUpdateTracker.SectionDirtyState ip_getOrCreate(long sectionNode) {
        int sectionY = SectionPos.y(sectionNode);
        if (sectionY < ip_minSectionY || sectionY > ip_maxSectionY) {
            return null;
        }
        
        SectionUpdateTracker.SectionDirtyState state = ip_states.get(sectionNode);
        if (state == null) {
            // A new state starts dirty.
            state = ip_createState(sectionNode);
            ip_states.put(sectionNode, state);
        }
        return state;
    }
    
    @Unique
    private static SectionUpdateTracker.SectionDirtyState ip_createState(long sectionNode) {
        try {
            if (ip_stateConstructor == null) {
                ip_stateConstructor = SectionUpdateTracker.SectionDirtyState.class
                    .getDeclaredConstructor(boolean.class, boolean.class, long.class);
                ip_stateConstructor.setAccessible(true);
            }
            return ip_stateConstructor.newInstance(true, false, sectionNode);
        }
        catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
    
    @Inject(method = "setDirty", at = @At("HEAD"), cancellable = true)
    private void ip_setDirty(
        int sectionX, int sectionY, int sectionZ, boolean playerChanged, CallbackInfo ci
    ) {
        SectionUpdateTracker.SectionDirtyState state =
            ip_getOrCreate(SectionPos.asLong(sectionX, sectionY, sectionZ));
        if (state != null) {
            state.setDirty(playerChanged);
        }
        ci.cancel();
    }
    
    @Inject(method = "repositionCamera", at = @At("HEAD"), cancellable = true)
    private void ip_skipReposition(SectionPos cameraSectionPos, CallbackInfo ci) {
        ci.cancel();
    }
    
    @Inject(method = "getDirtyState", at = @At("HEAD"), cancellable = true)
    private void ip_getDirtyState(
        long sectionNode, CallbackInfoReturnable<SectionUpdateTracker.SectionDirtyState> cir
    ) {
        cir.setReturnValue(ip_getOrCreate(sectionNode));
    }
    
    @Override
    public void ip_removeColumn(int chunkX, int chunkZ) {
        for (int y = ip_minSectionY; y <= ip_maxSectionY; y++) {
            ip_states.remove(SectionPos.asLong(chunkX, y, chunkZ));
        }
    }
}

package qouteall.imm_ptl.core.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.entity.EntityTickList;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.ducks.IEClientWorld;
import qouteall.imm_ptl.core.ducks.IEEntity;
import qouteall.imm_ptl.core.ducks.IELevelExtractor;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.ImmPtlViewArea;
import qouteall.imm_ptl.core.teleportation.ClientEntityPortalHandoff;
import qouteall.q_misc_util.my_util.LimitedLogger;

import java.util.List;
import java.util.Map;

@Mixin(ClientLevel.class)
public abstract class MixinClientLevel implements IEClientWorld {
    
    private List<Portal> portal_globalPortals;
    
    private static final LimitedLogger limitedLogger = new LimitedLogger(100);
    
    @Shadow
    @Final
    @Mutable
    private ClientPacketListener connection;
    
    @Shadow
    @Final
    private ClientChunkCache chunkSource;
    
    @Shadow
    public abstract Entity getEntity(int id);
    
    @Shadow
    @Final
    private Minecraft minecraft;
    
    @Mutable
    @Shadow
    @Final
    private LevelExtractor levelExtractor;
    
    @Shadow
    @Final
    private EntityTickList tickingEntities;
    
    @Shadow
    protected abstract Map<String, MapItemSavedData> getAllMapData();
    
    @Shadow
    protected abstract void addMapData(Map<String, MapItemSavedData> map);
    
    @Shadow
    @Final
    private BlockStatePredictionHandler blockStatePredictionHandler;
    
    @Shadow
    @Final
    @Mutable
    private TickRateManager tickRateManager;
    
    @Override
    public List<Portal> ip_getGlobalPortals() {
        return portal_globalPortals;
    }
    
    @Override
    public void ip_setGlobalPortals(List<Portal> arg) {
        portal_globalPortals = arg;
    }
    
    // avoid entity duplicate when an entity travels
    @Inject(
        method = "addEntity",
        at = @At("TAIL")
    )
    private void onOnEntityAdded(Entity entityIn, CallbackInfo ci) {
        if (ClientWorldLoader.getIsInitialized()) {
            for (ClientLevel world : ClientWorldLoader.getClientWorlds()) {
                if (world != (Object) this) {
                    ClientEntityPortalHandoff.discardDuplicateEntity(world, entityIn.getId());
                }
            }
        }
    }
    
    /**
     * If the player goes into a portal when the other side chunk is not yet loaded
     * freeze the player so the player won't drop
     * {@link net.minecraft.client.player.LocalPlayer#tick()}
     */
    @Inject(
        method = "Lnet/minecraft/client/multiplayer/ClientLevel;hasChunk(II)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private void onHasChunk(int chunkX, int chunkZ, CallbackInfoReturnable<Boolean> cir) {
        if (IPGlobal.tickOnlyIfChunkLoaded) {
            LevelChunk chunk = chunkSource.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
            if (chunk == null || chunk instanceof EmptyLevelChunk) {
                cir.setReturnValue(false);
            }
        }
    }
    
    @Inject(method = "unload", at = @At("TAIL"))
    private void onChunkUnloaded(LevelChunk chunk, CallbackInfo ci) {
        ImmPtlViewArea.onClientChunkUnloaded(chunk);
        
        LevelExtractor extractor = ClientWorldLoader.WORLD_EXTRACTOR_MAP.get(chunk.getLevel().dimension());
        if (extractor != null) {
            ((IELevelExtractor) extractor).ip_onChunkUnloaded(chunk.getPos().x(), chunk.getPos().z());
        }
    }
    
    // Vanilla only animates deaths within simulation distance of the player,
    // which excludes entities that are seen through portals leading far away.
    @Inject(method = "shouldTickDeath", at = @At("HEAD"), cancellable = true)
    private void onShouldTickDeath(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(true);
    }
    
    // for debug
    @Inject(method = "Lnet/minecraft/client/multiplayer/ClientLevel;toString()Ljava/lang/String;", at = @At("HEAD"), cancellable = true)
    private void onToString(CallbackInfoReturnable<String> cir) {
        ClientLevel this_ = (ClientLevel) (Object) this;
        cir.setReturnValue("ClientWorld " + this_.dimension().identifier());
    }
    
    @Inject(
        method = "tickNonPassenger",
        at = @At("HEAD")
    )
    private void onTickNonPassenger(Entity entity, CallbackInfo ci) {
        // this should be done right before setting last tick pos to this tick pos
        ((IEEntity) entity).ip_tickCollidingPortal();
    }
    
    @Override
    public void ip_resetWorldRendererRef() {
        levelExtractor = null;
    }
    
    @Override
    public EntityTickList ip_getEntityList() {
        return tickingEntities;
    }
    
    @Override
    public Map<String, MapItemSavedData> ip_getAllMapData() {
        return getAllMapData();
    }
    
    @Override
    public void ip_addMapData(Map<String, MapItemSavedData> map) {
        addMapData(map);
    }
    
    @Override
    public BlockStatePredictionHandler ip_getBlockStatePredictionHandler() {
        return blockStatePredictionHandler;
    }
    
    @Override
    public void ip_setTickRateManager(TickRateManager cond) {
        tickRateManager = cond;
    }
}

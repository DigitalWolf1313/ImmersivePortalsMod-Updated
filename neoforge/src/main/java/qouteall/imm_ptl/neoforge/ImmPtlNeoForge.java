package qouteall.imm_ptl.neoforge;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.NewDatapackRegistryEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import qouteall.imm_ptl.core.compat.IPModInfoChecking;
import qouteall.imm_ptl.core.platform_specific.IPModEntry;
import qouteall.imm_ptl.core.portal.custom_portal_gen.CustomPortalGeneration;
import qouteall.imm_ptl.peripheral.platform_specific.PeripheralModEntry;
import qouteall.q_misc_util.MiscUtilModEntry;
import qouteall.q_misc_util.platform.Platform;

@Mod(Platform.IMM_PTL_MOD_ID)
public class ImmPtlNeoForge {
    private final Dist dist;
    private boolean initialized = false;
    
    public ImmPtlNeoForge(IEventBus modBus, ModContainer container, Dist dist) {
        this.dist = dist;
        
        modBus.addListener(EventPriority.HIGHEST, (RegisterEvent event) -> initOnce());
        modBus.addListener((NewDatapackRegistryEvent event) -> {
            event.<CustomPortalGeneration>worldRegistry(
                b -> b.key(CustomPortalGeneration.REGISTRY_KEY).codec(CustomPortalGeneration.CODEC)
            );
            event.<CustomPortalGeneration>worldRegistry(
                b -> b.key(CustomPortalGeneration.LEGACY_REGISTRY_KEY).codec(CustomPortalGeneration.CODEC)
            );
        });
        
        NeoForgeGlue.register(modBus);
        
        if (dist == Dist.CLIENT) {
            NeoForgeClientGlue.register(modBus, container);
        }
    }
    
    /**
     * The common initialization creates blocks, items and entity types,
     * which NeoForge only allows while its registries are unfrozen.
     * It therefore runs at the first registry event instead of in the constructor.
     */
    private void initOnce() {
        if (initialized) {
            return;
        }
        initialized = true;
        
        PeripheralModEntry.init();
        IPModEntry.init();
        MiscUtilModEntry.init();
        
        if (dist != Dist.CLIENT) {
            IPModInfoChecking.initDedicatedServer();
        }
    }
}

package qouteall.imm_ptl.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import qouteall.imm_ptl.core.compat.GravityChangerInterface;
import qouteall.imm_ptl.core.compat.IPModInfoChecking;
import qouteall.q_misc_util.platform.Platform;
import qouteall.imm_ptl.core.platform_specific.IPModEntry;
import qouteall.imm_ptl.core.platform_specific.IPModEntryClient;
import qouteall.imm_ptl.core.portal.custom_portal_gen.CustomPortalGeneration;
import qouteall.imm_ptl.peripheral.platform_specific.PeripheralModEntry;
import qouteall.imm_ptl.peripheral.platform_specific.PeripheralModEntryClient;
import qouteall.q_misc_util.MiscUtilModEntry;
import qouteall.q_misc_util.MiscUtilModEntryClient;

public class ImmPtlFabric implements ModInitializer, ClientModInitializer, DedicatedServerModInitializer {
    @Override
    public void onInitialize() {
        DynamicRegistries.register(CustomPortalGeneration.REGISTRY_KEY, CustomPortalGeneration.CODEC);
        DynamicRegistries.register(CustomPortalGeneration.LEGACY_REGISTRY_KEY, CustomPortalGeneration.CODEC);
        
        PeripheralModEntry.init();
        IPModEntry.init();
        if (Platform.get().isModLoaded("gravity_changer")) {
            GravityChangerInterface.invoker = new GravityChangerPresent();
        }
        MiscUtilModEntry.init();
        
        FabricGlue.init();
    }
    
    @Override
    public void onInitializeClient() {
        PeripheralModEntryClient.initClient();
        IPModEntryClient.initClient();
        IPModEntryClient.initPortalRenderers();
        MiscUtilModEntryClient.initClient();
        
        FabricClientGlue.init();
    }
    
    @Override
    public void onInitializeServer() {
        IPModInfoChecking.initDedicatedServer();
    }
}

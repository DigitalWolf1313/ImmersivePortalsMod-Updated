package qouteall.imm_ptl.peripheral.platform_specific;

import net.minecraft.client.renderer.RenderType;
import qouteall.imm_ptl.peripheral.PeripheralModMain;
import qouteall.q_misc_util.platform.PlatformClient;

public class PeripheralModEntryClient {
    public static void registerBlockRenderLayers() {
        PlatformClient.get().setBlockRenderLayer(
            PeripheralModMain.portalHelperBlock,
            RenderType.cutout()
        );
    }
    
    public static void initClient() {
        PeripheralModEntryClient.registerBlockRenderLayers();
        
        PeripheralModMain.initClient();
    }
}

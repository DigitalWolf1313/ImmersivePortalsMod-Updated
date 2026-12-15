package qouteall.imm_ptl.peripheral.platform_specific;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import qouteall.imm_ptl.peripheral.PeripheralModMain;

public class PeripheralModEntryClient {
    public static void registerBlockRenderLayers() {
        // The block render layer is now decided by the block model in 26.1.
    }
    
    public static void initClient() {
        PeripheralModEntryClient.registerBlockRenderLayers();
        
        PeripheralModMain.initClient();
    }
}

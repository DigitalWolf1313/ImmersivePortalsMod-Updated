package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * Replaces the vanilla tesselator, which no longer exists.
 * All builders share one buffer, so only one builder may be in use at a time.
 */
@Environment(EnvType.CLIENT)
public class IPTesselator {
    public static final IPTesselator INSTANCE = new IPTesselator();
    
    private ByteBufferBuilder buffer;
    
    public static IPTesselator getInstance() {
        return INSTANCE;
    }
    
    public BufferBuilder begin(PrimitiveTopology topology, VertexFormat format) {
        if (buffer == null) {
            buffer = new ByteBufferBuilder(786432);
        }
        return new BufferBuilder(buffer, topology, format);
    }
}

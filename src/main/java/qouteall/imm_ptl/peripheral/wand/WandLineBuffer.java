package qouteall.imm_ptl.peripheral.wand;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.ARGB;

import java.util.ArrayList;

/**
 * Records line vertices so that they can be submitted as custom geometry afterwards.
 * The vanilla buffer sources no longer exist, and custom geometry is only written inside a submit callback.
 */
@Environment(EnvType.CLIENT)
public class WandLineBuffer implements VertexConsumer {
    private static class Vertex {
        float x, y, z;
        int color = -1;
        float nx, ny, nz;
        float lineWidth = 1.0F;
    }
    
    private final ArrayList<Vertex> vertices = new ArrayList<>();
    private Vertex current = null;
    
    public VertexConsumer getBuffer() {
        return this;
    }
    
    public boolean isEmpty() {
        return vertices.isEmpty();
    }
    
    public void replay(VertexConsumer consumer) {
        for (Vertex v : vertices) {
            consumer.addVertex(v.x, v.y, v.z)
                .setColor(v.color)
                .setNormal(v.nx, v.ny, v.nz)
                .setLineWidth(v.lineWidth);
        }
    }
    
    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        current = new Vertex();
        current.x = x;
        current.y = y;
        current.z = z;
        vertices.add(current);
        return this;
    }
    
    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        current.color = ARGB.color(a, r, g, b);
        return this;
    }
    
    @Override
    public VertexConsumer setColor(int color) {
        current.color = color;
        return this;
    }
    
    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        current.nx = x;
        current.ny = y;
        current.nz = z;
        return this;
    }
    
    @Override
    public VertexConsumer setLineWidth(float width) {
        current.lineWidth = width;
        return this;
    }
    
    @Override
    public VertexConsumer setUv(float u, float v) {
        return this;
    }
    
    @Override
    public VertexConsumer setUv1(int u, int v) {
        return this;
    }
    
    @Override
    public VertexConsumer setUv2(int u, int v) {
        return this;
    }
    
    @Override
    public VertexConsumer setUv3(float u, float v) {
        return this;
    }
}

package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * Measures the bounds of the geometry that an entity renders, by rendering it into buffers that are never drawn.
 * Text and lines are ignored, so name tags and leashes do not extend the bounds.
 */
@Environment(EnvType.CLIENT)
public class EntityRenderBoundsRecorder {
    private static class Recorder implements VertexConsumer {
        private double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        private double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
            maxZ = Math.max(maxZ, z);
            return this;
        }
        
        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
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
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }
    
    private static final Recorder IGNORED = new Recorder();
    
    /**
     * Returns the bounds in world space, or null when the entity renders nothing measurable.
     */
    @Nullable
    public static AABB measure(Entity entity, float partialTick) {
        Recorder recorder = new Recorder();
        MultiBufferSource buffers = renderType -> {
            VertexFormat format = renderType.format();
            return format == DefaultVertexFormat.NEW_ENTITY || format == DefaultVertexFormat.BLOCK ?
                recorder : IGNORED;
        };
        
        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        boolean oldHitBoxes = dispatcher.shouldRenderHitBoxes();
        dispatcher.setRenderShadow(false);
        dispatcher.setRenderHitBoxes(false);
        try {
            // The entity is rendered at the origin, so the points stay precise far from the world origin.
            dispatcher.render(
                entity, 0, 0, 0,
                Mth.lerp(partialTick, entity.yRotO, entity.getYRot()), partialTick,
                new PoseStack(), buffers,
                dispatcher.getPackedLightCoords(entity, partialTick)
            );
        }
        finally {
            dispatcher.setRenderShadow(true);
            dispatcher.setRenderHitBoxes(oldHitBoxes);
        }
        
        if (recorder.minX > recorder.maxX) {
            return null;
        }
        return new AABB(
            recorder.minX, recorder.minY, recorder.minZ, recorder.maxX, recorder.maxY, recorder.maxZ
        ).move(
            Mth.lerp(partialTick, entity.xOld, entity.getX()),
            Mth.lerp(partialTick, entity.yOld, entity.getY()),
            Mth.lerp(partialTick, entity.zOld, entity.getZ())
        );
    }
}

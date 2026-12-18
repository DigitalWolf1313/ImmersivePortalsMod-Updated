package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.List;

/**
 * Measures the bounds of the geometry that an entity submits.
 * The submit hooks feed it while a measurement is active, and they do nothing otherwise.
 * The measured points are in the space of the pose stack that the entity was submitted with.
 */
@Environment(EnvType.CLIENT)
public class EntityRenderBoundsRecorder {
    private static boolean isRecording = false;
    
    private static boolean hasPoint = false;
    private static double minX, minY, minZ, maxX, maxY, maxZ;
    
    private static final Vector3f scratch = new Vector3f();
    
    /**
     * Starts a measurement. Every call must be paired with {@link #end}.
     */
    public static void begin() {
        isRecording = true;
        hasPoint = false;
    }
    
    /**
     * Stops the measurement.
     * Returns null when nothing measurable was submitted.
     */
    @Nullable
    public static AABB end() {
        isRecording = false;
        if (!hasPoint) {
            return null;
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }
    
    public static boolean isRecording() {
        return isRecording;
    }
    
    /**
     * The model is posed here because the vanilla renderers pose it only when the submitted nodes are drawn.
     */
    public static <S> void recordModel(Model<? super S> model, S state, PoseStack poseStack) {
        model.setupAnim(state);
        model.root().getExtentsForGui(poseStack, EntityRenderBoundsRecorder::include);
    }
    
    public static void recordModelPart(ModelPart modelPart, PoseStack poseStack) {
        modelPart.getExtentsForGui(poseStack, EntityRenderBoundsRecorder::include);
    }
    
    public static void recordQuads(PoseStack poseStack, List<BakedQuad> quads) {
        Matrix4f pose = poseStack.last().pose();
        for (BakedQuad quad : quads) {
            for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
                Vector3fc position = quad.position(i);
                include(pose.transformPosition(position.x(), position.y(), position.z(), scratch));
            }
        }
    }
    
    /**
     * Block models are bounded by the unit cube of their block.
     */
    public static void recordUnitCube(PoseStack poseStack) {
        Matrix4f pose = poseStack.last().pose();
        for (int i = 0; i < 8; i++) {
            include(pose.transformPosition(i & 1, (i >> 1) & 1, (i >> 2) & 1, scratch));
        }
    }
    
    private static void include(Vector3fc point) {
        double x = point.x();
        double y = point.y();
        double z = point.z();
        
        if (!hasPoint) {
            hasPoint = true;
            minX = maxX = x;
            minY = maxY = y;
            minZ = maxZ = z;
            return;
        }
        
        minX = Math.min(minX, x);
        minY = Math.min(minY, y);
        minZ = Math.min(minZ, z);
        maxX = Math.max(maxX, x);
        maxY = Math.max(maxY, y);
        maxZ = Math.max(maxZ, z);
    }
}

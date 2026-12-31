package qouteall.imm_ptl.core.compat.iris_compatibility;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.PipelineManager;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.irisshaders.iris.uniforms.SystemTimeUniforms;
import net.minecraft.client.renderer.LevelRenderer;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalManipulation;
import qouteall.q_misc_util.Helper;

import java.lang.reflect.Field;

public class IrisInterface {
    
    /** Stops Iris from destroying its cached per-dimension pipelines. */
    public static boolean keepPipelines;
    
    public static class Invoker {
        public boolean isIrisPresent() {
            return false;
        }
        
        public boolean isShaders() {
            return false;
        }
        
        public boolean isRenderingShadowMap() {
            return false;
        }
        
        // Whether the level renderer's pipeline is a shader pack pipeline, which fails to be created for some packs.
        public boolean isShaderPipeline(Object pipeline) {
            return false;
        }
        
        public Object getPipeline(LevelRenderer worldRenderer) {
            return null;
        }
        
        public void setPipeline(LevelRenderer worldRenderer, Object pipeline) {
        
        }
        
        // Iris's current pipeline (switched per dimension by preparePipeline)
        public Object getCurrentPipeline() {
            return null;
        }
        
        public void setCurrentPipeline(Object pipeline) {
        
        }
        
        public void reloadPipelines() {

        }
    
        public void updatePerFrameUniforms() {
            
        }
        
        public void onTeleportedThroughPortal(Portal portal) {
        
        }
        
        @Nullable
        public String getShaderpackName() {
            return null;
        }
    }
    
    public static class OnIrisPresent extends Invoker {
        
        @Override
        public void onTeleportedThroughPortal(Portal portal) {
            Portal reversePortal = PortalManipulation.findReversePortal(portal);
            IrisTemporalHistory.onTeleported(
                portal.getDiscriminator(),
                reversePortal == null ? null : reversePortal.getDiscriminator()
            );
        }
        
        private Field worldRendererPipelineField = Helper.noError(() -> {
            Field field = LevelRenderer.class.getDeclaredField("pipeline");
            field.setAccessible(true);
            return field;
        });
        
        private Field pipelineManagerPipelineField = Helper.noError(() -> {
            Field field = PipelineManager.class.getDeclaredField("pipeline");
            field.setAccessible(true);
            return field;
        });
        
        @Override
        public boolean isIrisPresent() {
            return true;
        }
        
        @Override
        public boolean isShaders() {
            return Iris.getCurrentPack().isPresent();
        }
        
        @Override
        public boolean isRenderingShadowMap() {
            return ShadowRenderer.ACTIVE;
        }
        
        @Override
        public boolean isShaderPipeline(Object pipeline) {
            return pipeline instanceof IrisRenderingPipeline;
        }
        
        @Override
        public Object getPipeline(LevelRenderer worldRenderer) {
            return Helper.noError(() ->
                ((WorldRenderingPipeline) worldRendererPipelineField.get(worldRenderer))
            );
        }
        
        // the pipeline switching is unnecessary when using shaders
        // but still necessary with shaders disabled
        @Override
        public void setPipeline(LevelRenderer worldRenderer, Object pipeline) {
            Helper.noError(() -> {
                worldRendererPipelineField.set(worldRenderer, pipeline);
                return null;
            });
        }
        
        @Override
        public Object getCurrentPipeline() {
            return Helper.noError(() ->
                (WorldRenderingPipeline) pipelineManagerPipelineField.get(Iris.getPipelineManager())
            );
        }
        
        @Override
        public void setCurrentPipeline(Object pipeline) {
            Helper.noError(() -> {
                pipelineManagerPipelineField.set(Iris.getPipelineManager(), pipeline);
                return null;
            });
        }
        
        @Override
        public void reloadPipelines() {
            Iris.getPipelineManager().destroyPipeline();
        }
    
        @Override
        public void updatePerFrameUniforms() {
            // Skip the updates if the player disables it (Didn't Break any shaderpacks In my testing but just incase)
            if (!IPCGlobal.irisUniformUpdate) {
                return;
            }
            SystemTimeUniforms.COUNTER.beginFrame();
        }
    
        @Nullable
        @Override
        public String getShaderpackName() {
            return Iris.getCurrentPackName();
        }
    }
    
    public static Invoker invoker = new Invoker();
}

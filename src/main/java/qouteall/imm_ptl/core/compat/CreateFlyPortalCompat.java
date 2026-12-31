package qouteall.imm_ptl.core.compat;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import qouteall.imm_ptl.core.render.FrontClipping;

import java.util.Optional;
import java.util.OptionalDouble;

@Environment(EnvType.CLIENT)
public class CreateFlyPortalCompat {
    public static final String CLIP_UNIFORM = "iportal_ClippingEquation";
    
    public static final Vector4f clipPlane = new Vector4f(0, 0, 0, 1);
    
    @Nullable
    private static View lastView;
    
    public interface Context {
        void iPortals$redraw(View view);
    }
    
    public record View(Context context, LevelRenderState state, Matrix4f projection) {}
    
    public static void onDraw(View view) {
        lastView = view;
        double[] plane = FrontClipping.isClippingEnabled ?
            FrontClipping.getActiveClipPlaneEquationBeforeModelView() : null;
        if (plane == null) {
            clipPlane.set(0, 0, 0, 1);
        }
        else {
            clipPlane.set((float) plane[0], (float) plane[1], (float) plane[2], (float) plane[3]);
        }
    }
    
    @Nullable
    public static View getLastView() {
        return lastView;
    }
    
    public static void restoreAfterPortals(@Nullable View view) {
        if (view != null && view != lastView) {
            RenderTarget mainTarget = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            try (RenderPass renderPass = RenderSystem.getDevice()
                .createCommandEncoder()
                .createRenderPass(
                    () -> "ip_create_fly_after_portals",
                    mainTarget.getColorTextureView(),
                    Optional.empty(),
                    mainTarget.getDepthTextureView(),
                    OptionalDouble.empty()
                )) {
                RenderSystem.bindDefaultUniforms(renderPass);
                view.context().iPortals$redraw(view);
            }
        }
        lastView = null;
    }
    
    public static String addClipping(String source) {
        String fullscreen = "gl_Position = vec4(vertices[gl_VertexID], 0, 1);";
        if (source.contains(fullscreen)) {
            return source.replace(fullscreen, fullscreen + " gl_ClipDistance[0] = 1.0;");
        }
        
        String main = "void _flw_main(";
        String position = "gl_Position = flw_viewProjection * flw_vertexPos;";
        if (!source.contains(main) || !source.contains(position)) {
            return source;
        }
        return source
            .replace(main, "uniform vec4 " + CLIP_UNIFORM + ";\n" + main)
            .replace(position, position
                + " gl_ClipDistance[0] = dot(vec4(flw_vertexPos.xyz - flw_cameraPos, 1.0), " + CLIP_UNIFORM + ");"
            );
    }
}

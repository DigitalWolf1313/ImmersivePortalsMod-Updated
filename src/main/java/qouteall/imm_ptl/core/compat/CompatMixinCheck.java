package qouteall.imm_ptl.core.compat;

import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.service.MixinService;

import java.util.Set;
import java.util.stream.Collectors;

public class CompatMixinCheck {
    private static final Logger LOGGER = LoggerFactory.getLogger(CompatMixinCheck.class);
    
    private static final String LEVEL_FIELD = "levelLnet/minecraft/server/level/ServerLevel;";
    private static final String CREATE_FLYWHEEL = "com.zurrtum.create.client.flywheel.";
    
    private static Boolean sampPhysics;
    private static Boolean createFly;
    
    public static boolean matchesSampPhysics() {
        if (sampPhysics == null) {
            sampPhysics = has("dev.samp.sampphysics.grid.PodSync", Set.of(
                LEVEL_FIELD,
                "tick(Ldev/samp/sampphysics/grid/PodGrid;)V",
                "removed(Ldev/samp/sampphysics/pod/LivePod;)V",
                "followPlayers(Ldev/samp/sampphysics/pod/LivePod;)V",
                "introduce(Ldev/samp/sampphysics/pod/LivePod;Ldev/samp/sampphysics/grid/PodGrid;)V",
                "inRange(Lnet/minecraft/world/entity/player/Player;Lorg/joml/Vector3dc;)Z"
            )) && has("dev.samp.sampphysics.grid.Audience", Set.of(
                LEVEL_FIELD,
                "send(Lnet/minecraft/network/protocol/Packet;)V"
            ));
            if (!sampPhysics) {
                LOGGER.warn("This SampPhysics version is not recognized, its pods will not show through far portals");
            }
        }
        return sampPhysics;
    }
    
    public static boolean matchesCreateFly() {
        if (createFly == null) {
            createFly = has(CREATE_FLYWHEEL + "impl.event.RenderContextImpl", Set.of(
                "levelRenderStateLnet/minecraft/client/renderer/state/level/LevelRenderState;",
                "projectionLorg/joml/Matrix4fc;",
                "update(Lnet/minecraft/client/multiplayer/ClientLevel;F)V",
                "updateProjection(Lorg/joml/Matrix4fc;)V",
                "afterSolid()V"
            )) && has(CREATE_FLYWHEEL + "backend.engine.EngineImpl", Set.of(
                "renderOriginLnet/minecraft/core/BlockPos;",
                "updateRenderOrigin(Lnet/minecraft/client/renderer/state/level/CameraRenderState;)Z"
            )) && has(CREATE_FLYWHEEL + "backend.gl.shader.GlProgram", Set.of(
                "bind()V",
                "setVec4(Ljava/lang/String;FFFF)V"
            ));
            if (!createFly) {
                LOGGER.warn("This Create version is not recognized, some of its blocks may not show through portals");
            }
        }
        return createFly;
    }
    
    private static boolean has(String className, Set<String> members) {
        try {
            ClassNode node = MixinService.getService().getBytecodeProvider().getClassNode(className);
            Set<String> found = node.methods.stream().map(m -> m.name + m.desc).collect(Collectors.toSet());
            node.fields.forEach(f -> found.add(f.name + f.desc));
            return found.containsAll(members);
        }
        catch (Exception e) {
            return false;
        }
    }
}

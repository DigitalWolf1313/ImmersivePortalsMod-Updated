package qouteall.imm_ptl.core.compat;

import qouteall.q_misc_util.platform.Platform;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public class IPCompatMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {
    
    }
    
    @Override
    public String getRefMapperConfig() {
        return null;
    }
    
    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        
        
        Platform platform = Platform.get();
        if (mixinClassName.contains("IrisSodium")) {
            boolean sodiumLoaded = platform.isModLoaded("sodium");
            boolean irisLoaded = platform.isModLoaded("iris");
            return sodiumLoaded && irisLoaded;
        }
        
        if (mixinClassName.contains("Iris")) {
            boolean irisLoaded = platform.isModLoaded("iris");
            return irisLoaded;
        }
        
        if (mixinClassName.contains("Sodium")) {
            boolean sodiumLoaded = platform.isModLoaded("sodium");
            return sodiumLoaded;
        }
        
        if (mixinClassName.contains("Flywheel")) {
            boolean flywheelLoaded = platform.isModLoaded("flywheel");
            return flywheelLoaded;
        }
        
        if (mixinClassName.contains("CardinalComp")) {
            boolean cardinalCompLoaded = platform.isModLoaded("cardinal-components-base");
            return cardinalCompLoaded;
        }
        
        if (mixinClassName.contains("Voxy")) {
            boolean voxyLoaded = platform.isModLoaded("voxy");
            return voxyLoaded;
        }
        
        if (mixinClassName.contains("EntityModelFeatures")) {
            return platform.isModLoaded("entity_model_features");
        }
        
        if (mixinClassName.contains("EntityCulling")) {
            return platform.isModLoaded("entityculling");
        }
        
        if (mixinClassName.contains("Punchy")) {
            return platform.isModLoaded("punchy");
        }
        
        if (mixinClassName.contains("ParkourReborn")) {
            return platform.isModLoaded("parkour_reborn");
        }
        
        if (mixinClassName.contains("DistantHorizons")) {
            return platform.isModLoaded("distanthorizons");
        }
        
        if (mixinClassName.contains("Xaero")) {
            return platform.isModLoaded("xaeroworldmap");
        }
        
        if (mixinClassName.contains("CreateFly")) {
            return isVersionInRange("create", "6.0.9-3", "6.0.9-4");
        }
        
        if (mixinClassName.contains("SampPhysics")) {
            return isSampPhysicsSupported();
        }
        
        return false;
    }
    
    public static boolean isSampPhysicsSupported() {
        return isVersionInRange("sampphysics", "1.3.0", "2.0.0");
    }
    
    private static boolean isVersionInRange(String modId, String minVersion, String maxVersionExclusive) {
        Platform platform = Platform.get();
        String version = platform.getModVersion(modId);
        if (version == null) {
            return false;
        }
        
        try {
            return platform.compareVersions(version, minVersion) >= 0
                && platform.compareVersions(version, maxVersionExclusive) < 0;
        }
        catch (IllegalArgumentException e) {
            return false;
        }
    }
    
    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    
    }
    
    @Override
    public List<String> getMixins() {
        return null;
    }
    
    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    
    }
    
    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    
    }
}

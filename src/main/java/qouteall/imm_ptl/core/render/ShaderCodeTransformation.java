package qouteall.imm_ptl.core.render;

import com.mojang.logging.LogUtils;
import me.shedaniel.cloth.clothconfig.shadowed.org.yaml.snakeyaml.Yaml;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.McHelper;
import qouteall.q_misc_util.Helper;

import java.util.List;
import java.util.Set;

public class ShaderCodeTransformation {
    private static final Logger LOGGER = LogUtils.getLogger();
    
    public static enum ShaderType {
        vs, fs
    }
    
    private static boolean matches(ShaderType me, com.mojang.renderpearl.api.pipeline.ShaderType type) {
        if (type == com.mojang.renderpearl.api.pipeline.ShaderType.FRAGMENT) {
            return me == ShaderType.fs;
        }
        else if (type == com.mojang.renderpearl.api.pipeline.ShaderType.VERTEX) {
            return me == ShaderType.vs;
        }
        return false;
    }
    
    // snakeyaml does not allow passing generic type
    // so use another wrapper type to make list generic type work
    public static class ConfigsObj {
        public List<Config> configs;
    }
    
    public static class TransformationEntry {
        public String comment;
        public String pattern;
        public String replacement;
    }
    
    public static class Config {
        public String comment;
        public ShaderType type;
        public Set<String> affectedShaders;
        public List<TransformationEntry> transformations;
        public boolean debugOutput;
    }
    
    private static List<Config> configs;
    
    public static void init() {
        if (IPGlobal.enableClippingMechanism) {
            Yaml yaml = new Yaml();
            
            String yamlStr = McHelper.readTextResource(McHelper.newResourceLocation(
                "immersive_portals:shaders/shader_transformation.yaml"
            ));
            ConfigsObj configsObj = yaml.loadAs(yamlStr, ConfigsObj.class);
            
            configs = configsObj.configs;
            
            LOGGER.info("Loaded Shader Code Transformation");
        }
        else {
            LOGGER.info("Shader Transformation Disabled");
        }
    }
    
    public static String transform(com.mojang.renderpearl.api.pipeline.ShaderType type, String shaderId, String inputCode) {
        if (configs == null) {
            LOGGER.info("Shader Transform Skipping {}", shaderId);
            return inputCode;
        }
        
        if (inputCode.contains("iportal_ClippingEquation")) {
            return inputCode;
        }
        
        Config selected = getConfig(type, shaderId);
        
        if (selected == null) {
            return inputCode;
        }
        
        String result = inputCode;
        
        for (TransformationEntry entry : selected.transformations) {
            String replacement = String.join("\n", entry.replacement);
            result = result.replaceAll(entry.pattern, replacement);
        }
        
        // Temporary debug logging.
        if (result.contains("ip_ModelOffset") && !result.contains("#define ip_ModelOffset")) {
            LOGGER.error("ip_ModelOffset is not defined after transforming {}, input head: [{}]",
                shaderId, inputCode.substring(0, Math.min(200, inputCode.length())).replace("\n", "\\n"));
        }
        
        if (shaderId.endsWith("crumbling")) {
            LOGGER.error("Temporary debug: transformed {}, input head [{}], result head [{}], ip_ModelOffset lines {}",
                shaderId,
                inputCode.substring(0, Math.min(300, inputCode.length())).replace("\n", "\\n"),
                result.substring(0, Math.min(500, result.length())).replace("\n", "\\n"),
                result.lines().filter(l -> l.contains("ip_ModelOffset")).toList());
        }
        
        if (selected.debugOutput) {
            LOGGER.info("Shader Transformed {}\n{}", shaderId, result);
        }
        
        return result;
    }
    
    /**
     * Core shader ids look like "minecraft:core/rendertype_solid".
     * The config lists them by file name only, such as "rendertype_solid".
     * Iris program ids are prefixed, such as "iris_entities_solid", and the config lists some of them without the prefix.
     * Other ids, such as "sodium:blocks/block_layer_opaque.vsh", are returned unchanged.
     */
    private static String getShortShaderId(String shaderId) {
        int colonIndex = shaderId.indexOf(':');
        if (colonIndex != -1) {
            String path = shaderId.substring(colonIndex + 1);
            if (path.startsWith("core/")) {
                return path.substring("core/".length());
            }
        }
        if (shaderId.startsWith("iris_")) {
            return shaderId.substring("iris_".length());
        }
        return shaderId;
    }
    
    @Nullable
    private static Config getConfig(com.mojang.renderpearl.api.pipeline.ShaderType type, String shaderId) {
        String shortId = getShortShaderId(shaderId);
        return configs.stream().filter(
            config -> matches(config.type, type) &&
                (config.affectedShaders.contains(shaderId) || config.affectedShaders.contains(shortId))
        ).findFirst().orElse(null);
    }
    
    public static boolean shouldAddUniform(String shaderName) {
        if (configs == null) {
            LOGGER.info("Shader Transform Skipping {} in shouldAddUniform", shaderName);
            return false;
        }
        
        return configs.stream().anyMatch(config -> config.affectedShaders.contains(shaderName));
    }
}

package qouteall.imm_ptl.core.render;

import com.mojang.logging.LogUtils;
import me.shedaniel.cloth.clothconfig.shadowed.org.yaml.snakeyaml.Yaml;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.McHelper;
import qouteall.q_misc_util.Helper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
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
    
    private static boolean loadAttempted = false;
    
    /**
     * Loads the transformation config.
     * Pipelines are compiled during the first resource reload, which can happen before any mod client init.
     * {@link #transform} therefore calls this too.
     * The file is read from the mod jar, because the resource manager may not exist yet.
     */
    public static synchronized void init() {
        if (loadAttempted) {
            return;
        }
        loadAttempted = true;
        
        if (IPGlobal.enableClippingMechanism) {
            String path = "/assets/immersive_portals/shaders/shader_transformation.yaml";
            try (InputStream stream = ShaderCodeTransformation.class.getResourceAsStream(path)) {
                if (stream == null) {
                    throw new IOException("Missing " + path);
                }
                String yamlStr = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                
                ConfigsObj configsObj = new Yaml().loadAs(yamlStr, ConfigsObj.class);
                configs = configsObj.configs;
                
                LOGGER.info("Loaded Shader Code Transformation");
            }
            catch (IOException e) {
                throw new RuntimeException("Failed to load the shader transformation config", e);
            }
        }
        else {
            LOGGER.info("Shader Transformation Disabled");
        }
    }
    
    public static String transform(com.mojang.renderpearl.api.pipeline.ShaderType type, String shaderId, String inputCode) {
        init();
        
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

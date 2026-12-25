package qouteall.q_misc_util.platform;

import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.List;

public class PlatformClientImpl implements PlatformClient {
    /**
     * The entry point registers these when NeoForge asks for the key mappings.
     */
    public static final List<KeyMapping> KEY_MAPPINGS = new ArrayList<>();
    
    @Override
    public KeyMapping registerKeyMapping(KeyMapping keyMapping) {
        KEY_MAPPINGS.add(keyMapping);
        return keyMapping;
    }

}

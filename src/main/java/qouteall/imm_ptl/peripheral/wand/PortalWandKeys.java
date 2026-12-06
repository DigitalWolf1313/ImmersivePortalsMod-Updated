package qouteall.imm_ptl.peripheral.wand;

import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

/**
 * The configurable key bindings of the animation recording mode of the portal wand.
 * The alternative bindings keep both the main row and the keypad working by default.
 */
@Environment(EnvType.CLIENT)
public class PortalWandKeys {
    public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("imm_ptl", "main"));
    
    public static final KeyMapping TOGGLE_PREVIEW = create("preview", InputConstants.KEY_Y);
    public static final KeyMapping DURATION_UP = create("duration_up", InputConstants.KEY_EQUALS);
    public static final KeyMapping DURATION_UP_ALT = create("duration_up_alt", 87);
    public static final KeyMapping DURATION_DOWN = create("duration_down", InputConstants.KEY_MINUS);
    public static final KeyMapping DURATION_DOWN_ALT = create("duration_down_alt", 86);
    public static final KeyMapping CYCLE_EASING = create("cycle_easing", InputConstants.KEY_G);
    public static final KeyMapping TOGGLE_LOOP = create("toggle_loop", InputConstants.KEY_N);
    public static final KeyMapping UPDATE_KEYFRAME = create("update_keyframe", InputConstants.KEY_U);
    public static final KeyMapping PREVIOUS = create("previous", InputConstants.KEY_DOWN);
    public static final KeyMapping NEXT = create("next", InputConstants.KEY_UP);
    public static final KeyMapping DELETE = create("delete", InputConstants.KEY_DELETE);
    public static final KeyMapping LINK_PORTAL = create("link_portal", InputConstants.KEY_J);
    
    private static KeyMapping create(String name, int defaultKey) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.imm_ptl.animate_wand." + name, InputConstants.Type.KEYBOARD, defaultKey, CATEGORY
        ));
    }
    
    /**
     * Loads the class so that the bindings are registered before the options file is read.
     * Reading the fields lazily from the tick would register them too late to be saved.
     */
    public static void init() {
    }
}

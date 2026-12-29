package qouteall.imm_ptl.peripheral;

import qouteall.q_misc_util.platform.Platform;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import qouteall.imm_ptl.core.CHelper;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.platform_specific.IPConfig;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.peripheral.dim_stack.DimStackInfo;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.List;

@Environment(EnvType.CLIENT)
public class IPOuterClientMisc {
    private static final Logger LOGGER = LogUtils.getLogger();
    
    public static class OuterConfig {
        public boolean wikiInformed = false;
        public boolean portalHelperInformed = false;
        public boolean lagInformed = false;
        
        // the dimension stack preset has been moved into IPConfig
        // this is still here for deserialization for upgrade
        @Nullable
        public DimStackInfo dimensionStackDefault = null;
        
        public OuterConfig() {}
    }
    
    private static OuterConfig readFromFile() {
        File storageFile = getStorageFile();
        
        if (storageFile.exists()) {
            
            OuterConfig result = null;
            try (FileReader fileReader = new FileReader(storageFile)) {
                result = IPGlobal.gson.fromJson(fileReader, OuterConfig.class);
            } catch (Throwable e) {
                e.printStackTrace();
                return new OuterConfig();
            }
            
            if (result == null) {
                return new OuterConfig();
            }
            
            return result;
        }
        
        return new OuterConfig();
    }
    
    private static File getStorageFile() {
        return Platform.get().getGameDir().resolve("imm_ptl_state.json").toFile();
    }
    
    private static void writeToFile(OuterConfig outerConfig) {
        try (FileWriter fileWriter = new FileWriter(getStorageFile())) {
            
            IPGlobal.gson.toJson(outerConfig, fileWriter);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
    
    private static OuterConfig outerConfig = new OuterConfig();
    
    // The order matches the overrides in models/item/command_stick.json.
    private static final List<String> ICONS = List.of(
        "portal_light_off",
        "portal_light_1",
        "portal_light_2",
        "portal_light_3",
        "portal_light_4",
        "portal_light_5",
        "portal_light_6",
        "portal_light_7",
        "portal_light_8",
        "portal_light_9",
        "portal_light_10",
        "portal_light_11",
        "portal_light_12",
        "portal_light_13",
        "portal_light_14",
        "portal_light_15",
        "copy_light_to_destination",
        "fade_when_close",
        "fade_partly_when_close",
        "disable_close_fade",
        "appear_when_close",
        "appear_partly_when_close",
        "increase_view_fade_distance",
        "decrease_view_fade_distance",
        "make_invisible",
        "make_visible",
        "delete_portal",
        "remove_connected_portals",
        "complete_bi_way_portal",
        "complete_bi_way_bi_faced_portal"
    );
    
    private static void registerCommandStickIcons() {
        ItemProperties.register(
            CommandStickItem.instance,
            McHelper.newResourceLocation("immersive_portals:command_icon"),
            (stack, level, entity, seed) -> {
                CommandStickItem.Data data = stack.get(CommandStickItem.COMPONENT_TYPE);
                if (data == null) {
                    return 0;
                }
                String key = data.nameTranslationKey();
                return (ICONS.indexOf(key.substring(key.lastIndexOf('.') + 1)) + 1) / 64f;
            }
        );
    }
    
    public static void initClient() {
        outerConfig = readFromFile();
        registerCommandStickIcons();
        
        // upgrade dimension stack preset
        DimStackInfo dimStackPreset = outerConfig.dimensionStackDefault;
        if (dimStackPreset != null) {
            try {
                IPConfig config = IPConfig.getConfig();
                config.dimStackPreset = ((JsonObject) IPGlobal.gson.toJsonTree(dimStackPreset));
                config.saveConfigFile();
                outerConfig.dimensionStackDefault = null;
                writeToFile(outerConfig);
                LOGGER.info("Successfully upgraded dimension stack preset");
            }
            catch (Exception e) {
                LOGGER.info("Failed to upgrade dimension stack preset", e);
            }
        }
        
        Portal.CLIENT_PORTAL_SPAWN_EVENT.register(p -> {
            LocalPlayer player = Minecraft.getInstance().player;
            
            if (!outerConfig.wikiInformed) {
                if (player != null && player.isCreative()) {
                    outerConfig.wikiInformed = true;
                    writeToFile(outerConfig);
                    informWithURL(
                        "https://qouteall.fun/immptl/wiki/Portal-Customization",
                        Component.translatable("imm_ptl.inform_wiki")
                    );
                }
            }
            
        });
    }
    
    private static void informWithURL(String link, MutableComponent text) {
        CHelper.printChat(
            text.append(
                McHelper.getLinkText(link)
            )
        );
    }
}

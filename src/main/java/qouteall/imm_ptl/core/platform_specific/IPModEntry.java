package qouteall.imm_ptl.core.platform_specific;

import qouteall.q_misc_util.platform.Platform;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import qouteall.imm_ptl.core.IPModMain;
import qouteall.imm_ptl.core.compat.GravityChangerInterface;
import qouteall.imm_ptl.core.compat.IPCompatMixinPlugin;
import qouteall.imm_ptl.core.compat.SampPhysicsInterface;
import qouteall.q_misc_util.Helper;

public class IPModEntry {
    
    public static void init() {
        IPModMain.init();
        RequiemCompat.init();
        
        IPModMain.registerEntityTypes(
            (id, entityType) -> Registry.register(BuiltInRegistries.ENTITY_TYPE, id, entityType)
        );
        
        IPModMain.registerBlocks((id, obj) -> Registry.register(BuiltInRegistries.BLOCK, id, obj));
        
        if (Platform.get().isModLoaded("dimthread")) {
            O_O.isDimensionalThreadingPresent = true;
            Helper.log("Dimensional Threading is present");
        }
        else {
            Helper.log("Dimensional Threading is not present");
        }
        
        if (Platform.get().isModLoaded("gravity_changer")) {
            Helper.log("Gravity Changer is present");
            GravityChangerInterface.invoker = new GravityChangerInterface.OnGravityChangerPresent();
        }
        else {
            Helper.log("Gravity Changer is not present");
        }
        
        if (IPCompatMixinPlugin.isSampPhysicsSupported()) {
            Helper.log("SampPhysics is present");
            SampPhysicsInterface.invoker = new SampPhysicsInterface.OnSampPhysicsPresent();
        }
    }
    
}

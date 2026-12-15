package traben.flowing_fluids.mixin.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import traben.flowing_fluids.FFRiverFlowClient;
import traben.flowing_fluids.FlowingFluids;

/**
 * On leaving a world or server, reloads the local config in place of the one the server sent, and forgets the
 * server's river flow data.
 */
@Mixin(Minecraft.class)
public class MixinDisconnect {

    //#if MC >= 12111
    //$$ @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("TAIL"))
    //#elseif MC > 12105
    @Inject(method = "disconnect", at = @At("TAIL"))
    //#elseif MC > 12001
    //$$ @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At("TAIL"))
    //#else
    //$$ @Inject(method = "clearLevel(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At("TAIL"))
    //#endif
    private void ff$disconnect(CallbackInfo ci) {
        //reset config to remove possible external server config data
        FlowingFluids.loadConfig();
        FFRiverFlowClient.clear();
    }
}

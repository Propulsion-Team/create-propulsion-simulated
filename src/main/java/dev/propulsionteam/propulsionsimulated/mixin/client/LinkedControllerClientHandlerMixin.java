package dev.propulsionteam.propulsionsimulated.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.simibubi.create.content.redstone.link.controller.LinkedControllerClientHandler;
import dev.propulsionteam.propulsionsimulated.client.render.GForceEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LinkedControllerClientHandler.class, remap = false)
public abstract class LinkedControllerClientHandlerMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/foundation/utility/ControlsUtil;isActuallyPressed(Lnet/minecraft/client/KeyMapping;)Z"))
    private static boolean createpropulsion$allowControl(boolean pressed) {
        return pressed && (LinkedControllerClientHandler.MODE != LinkedControllerClientHandler.Mode.ACTIVE
                || !GForceEffects.controlsBlocked());
    }
}

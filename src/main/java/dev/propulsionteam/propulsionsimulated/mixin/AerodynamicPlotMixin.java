package dev.propulsionteam.propulsionsimulated.mixin;

import dev.propulsionteam.propulsionsimulated.content.aerodynamics.AerodynamicsHandler;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LevelPlot.class, remap = false)
public abstract class AerodynamicPlotMixin {
    @Inject(method = "onBlockChange", at = @At("TAIL"), remap = false)
    private void createpropulsion$invalidateHull(CallbackInfo ci) {
        if (((LevelPlot) (Object) this).getSubLevel() instanceof ServerSubLevel ship) {
            AerodynamicsHandler.invalidate(ship);
        }
    }

    @Inject(method = "onRemove", at = @At("HEAD"), remap = false)
    private void createpropulsion$removeHull(CallbackInfo ci) {
        if (((LevelPlot) (Object) this).getSubLevel() instanceof ServerSubLevel ship) {
            AerodynamicsHandler.remove(ship);
        }
    }
}

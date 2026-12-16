package dev.propulsionteam.propulsionsimulated.mixin.client;

import dev.propulsionteam.propulsionsimulated.content.aerodynamics.AerodynamicsDebugRenderer;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LevelPlot.class, remap = false)
public abstract class AerodynamicPlotMixin {
    @Inject(method = "onBlockChange", at = @At("TAIL"), remap = false)
    private void createpropulsion$invalidateDebugHull(CallbackInfo ci) {
        LevelPlot plot = (LevelPlot) (Object) this;
        if (plot.getSubLevel().getLevel().isClientSide) AerodynamicsDebugRenderer.invalidate(plot);
    }
}

package dev.propulsionteam.propulsionsimulated.mixin;

import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import dev.propulsionteam.propulsionsimulated.content.aerodynamics.VelocitySensorAirData;
import dev.propulsionteam.propulsionsimulated.mixin.plugin.MixinIf;
import dev.simulated_team.simulated.content.blocks.velocity_sensor.VelocitySensorBlockEntity;
import dev.simulated_team.simulated.content.display_sources.AbstractNumericDisplaysource;
import dev.simulated_team.simulated.content.display_sources.VelocitySensorDisplaySource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@MixinIf("is_simulated_loaded")
@Mixin(value = VelocitySensorDisplaySource.class, remap = false)
public abstract class VelocitySensorDisplaySourceMixin extends AbstractNumericDisplaysource {
    @Shadow
    abstract String getSelectionKey();

    @Override
    public int getPassiveRefreshTicks() {
        return 5;
    }

    @Inject(method = "getOptions", at = @At("RETURN"), cancellable = true)
    private void createpropulsion$airOptions(CallbackInfoReturnable<List<Component>> cir) {
        var options = new ArrayList<>(cir.getReturnValue());
        options.add(Component.translatable(VelocitySensorAirData.AIRSPEED));
        options.add(Component.translatable(VelocitySensorAirData.DYNAMIC_PRESSURE));
        options.add(Component.translatable(VelocitySensorAirData.MACH));
        options.add(Component.translatable(VelocitySensorAirData.SPEED_OF_SOUND));
        cir.setReturnValue(options);
    }

    @Inject(method = "provideLine", at = @At("HEAD"), cancellable = true)
    private void createpropulsion$displayAirData(DisplayLinkContext context, DisplayTargetStats stats,
                                                CallbackInfoReturnable<MutableComponent> cir) {
        int selection = context.sourceConfig().getInt(getSelectionKey());
        if (selection < 1 || selection > 4) return;
        if (!(context.getSourceBlockEntity() instanceof VelocitySensorBlockEntity sensor)) return;
        var data = VelocitySensorAirData.sample(sensor);
        cir.setReturnValue(switch (selection) {
            case 1 -> data.airspeedText();
            case 2 -> data.pressureText();
            case 3 -> data.machText();
            default -> data.soundSpeedText();
        });
    }
}

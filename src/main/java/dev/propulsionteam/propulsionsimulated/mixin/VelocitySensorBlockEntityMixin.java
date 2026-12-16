package dev.propulsionteam.propulsionsimulated.mixin;

import com.simibubi.create.foundation.utility.CreateLang;
import dev.propulsionteam.propulsionsimulated.content.aerodynamics.AtmosphericEnvironment;
import dev.propulsionteam.propulsionsimulated.content.aerodynamics.VelocitySensorAirData;
import dev.propulsionteam.propulsionsimulated.mixin.plugin.MixinIf;
import dev.simulated_team.simulated.content.blocks.velocity_sensor.VelocitySensorBlockEntity;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@MixinIf("is_simulated_loaded")
@Mixin(value = VelocitySensorBlockEntity.class, remap = false)
public abstract class VelocitySensorBlockEntityMixin {
    @Unique
    private VelocitySensorAirData createpropulsion$airData;

    @Inject(method = "write", at = @At("TAIL"))
    private void createpropulsion$writeAirData(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        if (!clientPacket) return;
        var sensor = (VelocitySensorBlockEntity) (Object) this;
        if (sensor.getLevel() == null || sensor.getLevel().isClientSide) return;
        var data = VelocitySensorAirData.sample(sensor).air();
        tag.putDouble("PropulsionAirspeed", data.airspeed());
        tag.putDouble("PropulsionAirPressure", data.pressure());
        tag.putDouble("PropulsionSoundSpeed", data.speedOfSound());
    }

    @Inject(method = "read", at = @At("TAIL"))
    private void createpropulsion$readAirData(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        if (clientPacket && tag.contains("PropulsionAirspeed")) {
            createpropulsion$airData = new VelocitySensorAirData(new AtmosphericEnvironment(
                    tag.getDouble("PropulsionAirPressure"), tag.getDouble("PropulsionAirspeed"), tag.getDouble("PropulsionSoundSpeed")));
        }
    }

    @Inject(method = "addToGoggleTooltip", at = @At("RETURN"), cancellable = true)
    private void createpropulsion$showAirData(List<Component> tooltip, boolean sneaking, CallbackInfoReturnable<Boolean> cir) {
        if (createpropulsion$airData == null) return;
        CreateLang.builder().add(Component.translatable(VelocitySensorAirData.AIRSPEED))
                .text(": ").add(createpropulsion$airData.airspeedText()).forGoggles(tooltip);
        CreateLang.builder().add(Component.translatable(VelocitySensorAirData.DYNAMIC_PRESSURE))
                .text(": ").add(createpropulsion$airData.pressureText()).forGoggles(tooltip);
        CreateLang.builder().add(Component.translatable(VelocitySensorAirData.MACH))
                .text(": ").add(createpropulsion$airData.machText()).forGoggles(tooltip);
        CreateLang.builder().add(Component.translatable(VelocitySensorAirData.SPEED_OF_SOUND))
                .text(": ").add(createpropulsion$airData.soundSpeedText()).forGoggles(tooltip);
        cir.setReturnValue(true);
    }
}

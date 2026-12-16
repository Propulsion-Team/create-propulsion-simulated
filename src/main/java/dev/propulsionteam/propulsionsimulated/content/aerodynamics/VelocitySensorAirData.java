package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import dev.ryanhcode.sable.Sable;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Vector3d;

import java.util.Locale;

public record VelocitySensorAirData(AtmosphericEnvironment air) {
    public static final String AIRSPEED = "createpropulsion.velocity_sensor.airspeed";
    public static final String DYNAMIC_PRESSURE = "createpropulsion.velocity_sensor.dynamic_pressure";
    public static final String MACH = "createpropulsion.velocity_sensor.mach";
    public static final String SPEED_OF_SOUND = "createpropulsion.velocity_sensor.speed_of_sound";

    public static VelocitySensorAirData sample(BlockEntity sensor) {
        var level = sensor.getLevel();
        if (level == null) return new VelocitySensorAirData(new AtmosphericEnvironment(0, 0, 0));
        var center = sensor.getBlockPos().getCenter();
        var local = new Vector3d(center.x, center.y, center.z);
        var velocity = AtmosphericEnvironment.relativeVelocity(level, local, new Vector3d());
        var world = Sable.HELPER.projectOutOfSubLevel(level, center);
        return new VelocitySensorAirData(AtmosphericEnvironment.at(level, new Vector3d(world.x, world.y, world.z), velocity.length()));
    }

    public MutableComponent airspeedText() {
        return Component.literal(String.format(Locale.ROOT, "%.2f m/s", air.airspeed()));
    }

    public MutableComponent pressureText() {
        return Component.literal(String.format(Locale.ROOT, "%.2f Pa", air.dynamicPressure()));
    }

    public MutableComponent machText() {
        return Component.literal(air.speedOfSound() > 0 ? String.format(Locale.ROOT, "%.2f", air.mach()) : "--");
    }

    public MutableComponent soundSpeedText() {
        return Component.literal(air.speedOfSound() > 0 ? String.format(Locale.ROOT, "%.2f m/s", air.speedOfSound()) : "--");
    }
}

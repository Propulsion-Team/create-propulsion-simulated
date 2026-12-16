package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import dev.propulsionteam.propulsionsimulated.PropulsionConfig;
import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData;
import net.minecraft.world.level.Level;
import org.joml.Vector3d;
import org.joml.Vector3dc;

public record AtmosphericEnvironment(double pressure, double airspeed, double speedOfSound) {
    public AtmosphericEnvironment {
        pressure = Double.isFinite(pressure) ? Math.max(0, pressure) : 0;
        airspeed = Double.isFinite(airspeed) ? Math.max(0, airspeed) : 0;
        if (pressure == 0 || !Double.isFinite(speedOfSound) || speedOfSound <= 0) speedOfSound = 0;
    }

    public static Vector3d relativeVelocity(Level level, Vector3dc plotPosition, Vector3d result) {
        return SubLevelHelper.getVelocityRelativeToAir(level, plotPosition, result);
    }

    public static double pressureAt(Level level, Vector3dc worldPosition) {
        double value = DimensionPhysicsData.getAirPressure(level, worldPosition);
        return Double.isFinite(value) ? Math.max(0, value) : 0;
    }

    public static AtmosphericEnvironment at(Level level, Vector3dc worldPosition, double airspeed) {
        return new AtmosphericEnvironment(pressureAt(level, worldPosition), airspeed, PropulsionConfig.SPEED_OF_SOUND.get());
    }

    public double density() {
        return 1.225 * pressure;
    }

    public double dynamicPressure() {
        return 0.5 * density() * airspeed * airspeed;
    }

    public double mach() {
        return speedOfSound > 0 ? airspeed / speedOfSound : Double.NaN;
    }

    public String flightRegime() {
        if (speedOfSound == 0) return "vacuum";
        double mach = mach();
        if (mach < 0.8) return "subsonic";
        if (mach < 1.2) return "transonic";
        if (mach < 5) return "supersonic";
        return "hypersonic";
    }
}

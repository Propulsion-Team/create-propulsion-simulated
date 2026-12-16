package dev.propulsionteam.propulsionsimulated.compat.computercraft;

import dan200.computercraft.api.lua.IComputerSystem;
import dan200.computercraft.api.lua.ILuaAPI;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dev.propulsionteam.propulsionsimulated.PropulsionConfig;
import dev.propulsionteam.propulsionsimulated.compat.computercraft.LuaValues.Frame;
import dev.propulsionteam.propulsionsimulated.content.aerodynamics.AerodynamicsHandler;
import dev.propulsionteam.propulsionsimulated.content.aerodynamics.AtmosphericEnvironment;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public final class AerodynamicsAPI implements ILuaAPI {
    private final IComputerSystem computer;

    public AerodynamicsAPI(IComputerSystem computer) {
        this.computer = computer;
    }

    @Override
    public String[] getNames() {
        return new String[] {"aerodynamics"};
    }

    private ShipContext ship() throws LuaException {
        ShipContext ship = ShipContext.of(computer);
        if (ship == null) throw new LuaException("This computer is not on a ship");
        return ship;
    }

    private static AtmosphericEnvironment air(ShipContext ship) {
        return AtmosphericEnvironment.at(ship.subLevel.getLevel(), ship.centerOfMassWorld(), ship.airVelocityWorld().length());
    }

    private static Map<String, Object> load(ShipContext ship, Vector3d local, Frame frame) {
        local.div(PropulsionConfig.getThrustUnitsPerPnOrDefault());
        return LuaValues.vector(frame == Frame.LOCAL ? local : ship.rotateToWorld(local));
    }

    @LuaFunction(mainThread = true)
    public final boolean isEnabled() {
        return PropulsionConfig.AERODYNAMICS.get();
    }

    @LuaFunction(mainThread = true)
    public final boolean isReady() throws LuaException {
        return AerodynamicsHandler.reading(ship().subLevel).ready();
    }

    @LuaFunction(mainThread = true)
    public final double getAirPressure() throws LuaException {
        ShipContext ship = ship();
        return AtmosphericEnvironment.pressureAt(ship.subLevel.getLevel(), ship.centerOfMassWorld());
    }

    @LuaFunction(mainThread = true)
    public final double getAirSpeed() throws LuaException {
        return ship().airVelocityWorld().length();
    }

    @LuaFunction(mainThread = true)
    public final Object getMach() throws LuaException {
        var air = air(ship());
        return air.speedOfSound() > 0 ? air.mach() : null;
    }

    @LuaFunction(mainThread = true)
    public final Object getSpeedOfSound() throws LuaException {
        var air = air(ship());
        return air.speedOfSound() > 0 ? air.speedOfSound() : null;
    }

    @LuaFunction(mainThread = true)
    public final double getDynamicPressure() throws LuaException {
        return air(ship()).dynamicPressure();
    }

    @LuaFunction(mainThread = true)
    public final double getAirDensity() throws LuaException {
        return air(ship()).density();
    }

    @LuaFunction(mainThread = true)
    public final double getWaveDrag() throws LuaException {
        return AerodynamicsHandler.reading(ship().subLevel).waveDrag() / PropulsionConfig.getThrustUnitsPerPnOrDefault();
    }

    @LuaFunction(mainThread = true)
    public final String getFlightRegime() throws LuaException {
        return air(ship()).flightRegime();
    }

    @LuaFunction(mainThread = true)
    public final Map<String, Object> getForce(Optional<String> frame) throws LuaException {
        ShipContext ship = ship();
        return load(ship, AerodynamicsHandler.reading(ship.subLevel).force(), LuaValues.frame(frame, Frame.WORLD));
    }

    @LuaFunction(mainThread = true)
    public final Map<String, Object> getTorque(Optional<String> frame) throws LuaException {
        ShipContext ship = ship();
        return load(ship, AerodynamicsHandler.reading(ship.subLevel).torque(), LuaValues.frame(frame, Frame.WORLD));
    }

    @LuaFunction(mainThread = true)
    public final int getPanelCount() throws LuaException {
        return AerodynamicsHandler.reading(ship().subLevel).panels();
    }

    @LuaFunction(mainThread = true)
    public final Map<String, Object> getState(Optional<String> frame) throws LuaException {
        ShipContext ship = ship();
        Frame axes = LuaValues.frame(frame, Frame.WORLD);
        var reading = AerodynamicsHandler.reading(ship.subLevel);
        var air = air(ship);
        Map<String, Object> state = new HashMap<>();
        state.put("enabled", reading.enabled());
        state.put("hullEnabled", reading.hullEnabled());
        state.put("ready", reading.ready());
        state.put("panels", reading.panels());
        state.put("airPressure", air.pressure());
        state.put("airSpeed", air.airspeed());
        state.put("airDensity", air.density());
        state.put("dynamicPressure", air.dynamicPressure());
        state.put("flightRegime", air.flightRegime());
        if (air.speedOfSound() > 0) {
            state.put("mach", air.mach());
            state.put("speedOfSound", air.speedOfSound());
        }
        state.put("waveDrag", reading.waveDrag() / PropulsionConfig.getThrustUnitsPerPnOrDefault());
        state.put("force", load(ship, reading.force(), axes));
        state.put("torque", load(ship, reading.torque(), axes));
        return state;
    }
}

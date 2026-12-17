package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import dev.propulsionteam.propulsionsimulated.PropulsionConfig;

record MachDrag(double pressure, double multiplier, double wavePressure) {
    private static final double[] HULL_DRAG_BY_AIRSPEED = {40, 0.01, 160, 1};
    private static final double[] PRESSURE = {
            0.5, 1, 0.7, 1.02, 0.8, 1.08, 0.9, 1.2, 1, 1.35, 1.1, 1.4,
            1.2, 1.35, 1.5, 1.2, 2, 1.1, 3, 1
    };
    private static final double[] WAVE = {
            0.75, 0, 0.8, 0.05, 0.9, 0.35, 1, 0.8, 1.1, 1, 1.2, 1,
            1.5, 0.85, 2, 0.7, 3, 0.55, 5, 0.4
    };

    static MachDrag configured(AtmosphericEnvironment air) {
        return of(air, PropulsionConfig.MACH_DEPENDENT_DRAG.get(), PropulsionConfig.WAVE_DRAG.get());
    }

    static MachDrag of(AtmosphericEnvironment air, boolean compressibility, boolean waves) {
        double mach = air.mach();
        double multiplier = compressibility && mach > 0.5 ? interpolate(PRESSURE, mach) : 1;
        double wave = waves && mach > 0.75 ? air.dynamicPressure() * interpolate(WAVE, mach) : 0;
        double panelPressure = air.pressure() * interpolate(HULL_DRAG_BY_AIRSPEED, air.airspeed());
        return new MachDrag(panelPressure, multiplier, wave);
    }

    private static double interpolate(double[] curve, double value) {
        if (value <= curve[0]) return curve[1];
        for (int i = 2; i < curve.length; i += 2) {
            if (value > curve[i]) continue;
            double t = (value - curve[i - 2]) / (curve[i] - curve[i - 2]);
            return curve[i - 1] + (curve[i + 1] - curve[i - 1]) * t * t * (3 - 2 * t);
        }
        return curve[curve.length - 1];
    }
}

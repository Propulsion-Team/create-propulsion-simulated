package dev.propulsionteam.propulsionsimulated.content.thruster;

final class AtmosphericThrustMath {
    private AtmosphericThrustMath() {
    }

    static double calculateFactor(boolean ionThruster, double airPressure) {
        if (!Double.isFinite(airPressure)) return 1.0;
        double pressure = Math.clamp(airPressure, 0.0, 1.0);
        return ionThruster ? 1.0 - 0.8 * pressure : 1.0 + 0.15 * (1.0 - pressure);
    }
}

package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import org.joml.Vector3d;
import org.joml.Vector3dc;

final class GForcePhysiology {
    private static final double DT = 1.0 / 20;
    private final Vector3d lastLinear = new Vector3d();
    private final Vector3d lastAngular = new Vector3d();
    private boolean initialized;
    private double previous, older;
    private boolean unconscious;
    double load, strain, positive, negative, blackout;

    double measure(Vector3dc linear, Vector3dc angular, Vector3dc arm, Vector3dc up, Vector3dc gravity, double reference) {
        if (!initialized) {
            lastLinear.set(linear);
            lastAngular.set(angular);
            initialized = true;
        }
        Vector3d acceleration = linear.sub(lastLinear, new Vector3d()).div(DT);
        Vector3d alpha = angular.sub(lastAngular, new Vector3d()).div(DT);
        Vector3d tangent = angular.cross(arm, new Vector3d());
        acceleration.add(alpha.cross(arm)).add(angular.cross(tangent, tangent)).sub(gravity).div(reference);
        lastLinear.set(linear);
        lastAngular.set(angular);
        load = acceleration.dot(up);
        double transverse = acceleration.fma(-load, up).length();
        return -load > transverse * 0.5 ? load : Math.hypot(Math.max(0, load), transverse * 0.5);
    }

    void update(double g, double positiveTolerance, double negativeTolerance, double recovery, boolean allowBlackout) {
        double filtered = Math.clamp(g, Math.min(previous, older), Math.max(previous, older));
        older = previous;
        previous = g;
        double push = Math.max(0, -filtered) / negativeTolerance;
        double pull = 1 + Math.max(0, filtered - 1) / positiveTolerance;
        double overload = Math.max(pull - 4, 2 * (push - 1));
        double rate = overload > 0 ? Math.min(0.8, 0.02 * overload + 0.015 * overload * overload)
                : -0.2 * recovery * Math.clamp(-overload, 0.25, 1);
        strain = Math.clamp(strain + rate * DT, 0, 1);
        unconscious = allowBlackout && (strain >= 1 || unconscious && strain > 0.65);
        blackout = Math.clamp(blackout + (unconscious ? 5 : -1.5 * recovery) * DT, 0, 1);
        double fatigue = strain * 0.88;
        boolean redout = push > 0 || pull <= 2 && negative > positive;
        positive = approach(positive, Math.max((pull - 2) / 7, redout ? 0 : fatigue), recovery);
        negative = approach(negative, Math.max(push / 4, redout ? fatigue : 0), recovery);
    }

    private static double approach(double value, double target, double recovery) {
        return Math.clamp(target, Math.max(0, value - 0.035 * recovery), Math.min(1, value + 0.12));
    }

    double resistance() {
        if (unconscious) return 1;
        double amount = Math.max(positive, negative);
        return Math.max(blackout, Math.min(0.9, amount * (0.4 + 0.55 * amount)));
    }
}

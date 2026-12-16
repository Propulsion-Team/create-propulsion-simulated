package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.Arrays;
import java.util.List;

final class WaveProfile {
    private static final double DIRECTION_THRESHOLD = Math.cos(Math.toRadians(3));
    private static final int SLICES = 24;
    private final Vector3d direction = new Vector3d();
    private List<HullBuilder.Panel> geometry;
    private final double[] changes = new double[SLICES + 1];
    final double[] areas = new double[SLICES];
    double peak;
    double waveArea;

    void update(List<HullBuilder.Panel> panels, Vector3dc velocity) {
        double speed = velocity.length();
        if (geometry == panels && speed > 0 && direction.dot(velocity) >= speed * DIRECTION_THRESHOLD) return;
        geometry = panels;
        peak = waveArea = 0;
        Arrays.fill(areas, 0);
        direction.zero();
        if (!(speed > 0) || !Double.isFinite(speed) || panels.isEmpty()) return;
        direction.set(velocity).div(speed);
        double front = Double.NEGATIVE_INFINITY, back = Double.POSITIVE_INFINITY;
        for (var panel : panels) {
            double position = panel.position().dot(direction);
            front = Math.max(front, position);
            back = Math.min(back, position);
        }
        if (front - back < 1e-8) return;

        Arrays.fill(changes, 0);
        for (var panel : panels) {
            double station = (front - panel.position().dot(direction)) * SLICES / (front - back);
            int i = Math.clamp((int) station, 0, SLICES - 1);
            double projected = panel.area() * direction.get(panel.axis()) * Math.signum(panel.normal().get(panel.axis()));
            changes[i] += projected * (1 - (station - i));
            changes[i + 1] += projected * (station - i);
        }
        double area = 0;
        for (int i = 0; i < SLICES; i++) {
            area += changes[i];
            areas[i] = Math.max(0, area);
            peak = Math.max(peak, areas[i]);
        }
        if (peak <= 1e-8) return;
        double previous = 0, variation = 0;
        for (double section : areas) {
            double delta = section - previous;
            variation += delta * delta;
            previous = section;
        }
        variation += previous * previous;
        waveArea = 0.24 * peak * Math.min(1, variation / (2 * peak * peak));
    }
}

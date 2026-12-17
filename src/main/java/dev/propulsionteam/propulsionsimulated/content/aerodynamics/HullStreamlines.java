package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import net.minecraft.world.phys.Vec3;

import java.util.List;

final class HullStreamlines {
    private static final int STEPS = 40;
    static final int MAX_PATHS = 12;

    private final Vec3 origin;
    private final Vec3 forward;
    private final Vec3 right;
    final Vec3 up;
    private final double[] along, horizontal, vertical;
    private final double front, rear, left, rightEdge, bottom, top;

    HullStreamlines(List<HullBuilder.Panel> panels, Vec3 direction, Vec3 previousUp) {
        var center = panels.getFirst().position();
        origin = new Vec3(center.x(), center.y(), center.z());
        forward = direction.normalize();
        Vec3 reference = Math.abs(forward.dot(previousUp)) < 0.98 ? previousUp
                : Math.abs(forward.x) < 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 0, 1);
        right = forward.cross(reference).normalize();
        up = right.cross(forward).normalize();
        along = new double[panels.size()];
        horizontal = new double[panels.size()];
        vertical = new double[panels.size()];
        double x0 = 0, x1 = 0, y0 = 0, y1 = 0, z0 = 0, z1 = 0;
        for (int i = 0; i < panels.size(); i++) {
            var p = panels.get(i).position();
            Vec3 offset = new Vec3(p.x(), p.y(), p.z()).subtract(origin);
            along[i] = offset.dot(forward);
            horizontal[i] = offset.dot(right);
            vertical[i] = offset.dot(up);
            x0 = Math.min(x0, along[i]);
            x1 = Math.max(x1, along[i]);
            y0 = Math.min(y0, horizontal[i]);
            y1 = Math.max(y1, horizontal[i]);
            z0 = Math.min(z0, vertical[i]);
            z1 = Math.max(z1, vertical[i]);
        }
        front = x0;
        rear = x1;
        left = y0;
        rightEdge = y1;
        bottom = z0;
        top = z1;
    }

    Vec3[][] flight() {
        Vec3[][] paths = new Vec3[MAX_PATHS][];
        flightPair(paths, 0, true, left, rightEdge, bottom, top);
        flightPair(paths, 2, false, bottom, top, left, rightEdge);
        return paths;
    }

    private void flightPair(Vec3[][] paths, int index, boolean over, double low, double high, double inner, double outer) {
        double width = high - low;
        double depth = outer - inner;
        double center = (low + high) / 2;
        double start = front - Math.clamp(depth, 2, 8);
        for (int sign : new int[]{1, -1}) {
            double base = sign * (inner + outer) / 2 + depth * 0.2;
            paths[index] = curve(over, sign, center, base, start);
            if (width >= 4) {
                paths[index + 4] = curve(over, sign, center - width / 3, base, start);
                paths[index + 8] = curve(over, sign, center + width / 3, base, start);
            }
            index++;
        }
    }

    Vec3[] fan(Vec3 start) {
        Vec3 offset = start.subtract(origin);
        double y = offset.dot(right), z = offset.dot(up);
        boolean over = Math.min(z - bottom, top - z) <= Math.min(y - left, rightEdge - y);
        double height = over ? z : y;
        int sign = height >= (over ? top + bottom : rightEdge + left) / 2 ? 1 : -1;
        return curve(over, sign, over ? y : z, sign * height, offset.dot(forward));
    }

    private Vec3[] curve(boolean over, int sign, double lane, double base, double start) {
        Vec3 outward = (over ? up : right).scale(sign);
        Vec3 axis = origin.add((over ? right : up).scale(lane));
        double[] heights = over ? vertical : horizontal;
        double[] offsets = over ? horizontal : vertical;
        double width = over ? rightEdge - left : top - bottom;
        double depth = over ? top - bottom : rightEdge - left;
        double clearance = Math.clamp(0.16 + depth * 0.055, 0.2, 0.85);
        double end = rear + Math.clamp(depth * 1.6, 3, 12);
        double step = (end - start) / STEPS;
        double bend = Math.max(Math.max(1.3, depth * 0.7), (rear - front) / 5);
        double halfLane = Math.max(0.3, width / 9);
        double[] profile = new double[STEPS + 1];
        for (int i = 0; i < along.length; i++) {
            double side = Math.max(0, Math.abs(offsets[i] - lane) - halfLane);
            double rise = sign * heights[i] + clearance - base - side * side / halfLane;
            if (rise <= 0) continue;
            for (int j = 1; j < STEPS; j++) {
                double distance = start + j * step - along[i];
                double gap = Math.max(0, Math.abs(distance) - (rear - front) / 10);
                double value = rise - gap * gap / (distance > 0 ? bend * 1.8 : bend);
                profile[j] = Math.max(profile[j], value);
            }
        }
        smooth(profile);
        Vec3[] points = new Vec3[STEPS + 1];
        for (int i = 0; i <= STEPS; i++) {
            double x = start + i * step;
            points[i] = axis.add(forward.scale(x)).add(outward.scale(base + profile[i]));
        }
        return points;
    }

    private static void smooth(double[] values) {
        for (int pass = 0; pass < 3; pass++) {
            double previous = values[0];
            for (int i = 1; i < STEPS; i++) {
                double current = values[i];
                values[i] = (previous + 2 * current + values[i + 1]) * 0.25;
                previous = current;
            }
        }
    }
}

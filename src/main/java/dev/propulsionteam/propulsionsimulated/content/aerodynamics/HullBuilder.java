package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import net.minecraft.world.phys.AABB;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class HullBuilder {
    record Box(AABB bounds, boolean liftProvider) {}
    record Panel(Vector3dc position, Vector3dc normal, int axis, double area) {}

    private static final int MAX_SAMPLES = 384;
    private static final int MAX_BINS = 6;

    static List<Panel> build(List<Box> boxes) {
        if (boxes.isEmpty()) return List.of();
        Vector3d min = new Vector3d(Double.POSITIVE_INFINITY);
        Vector3d max = new Vector3d(Double.NEGATIVE_INFINITY);
        for (Box box : boxes) {
            AABB b = box.bounds;
            min.set(Math.min(min.x, b.minX), Math.min(min.y, b.minY), Math.min(min.z, b.minZ));
            max.set(Math.max(max.x, b.maxX), Math.max(max.y, b.maxY), Math.max(max.z, b.maxZ));
        }
        Grid[] grids = new Grid[3];
        for (int i = 0; i < 3; i++) grids[i] = new Grid(min.get(i), max.get(i));
        List<Panel> panels = new ArrayList<>();
        for (int axis = 0; axis < 3; axis++) {
            Grid u = grids[(axis + 1) % 3], v = grids[(axis + 2) % 3];
            project(boxes, panels, axis, -1, u, v);
            project(boxes, panels, axis, 1, u, v);
        }
        return List.copyOf(panels);
    }

    private static void project(List<Box> boxes, List<Panel> panels, int axis, int sign, Grid u, Grid v) {
        int a = (axis + 1) % 3, b = (axis + 2) % 3;
        double[] depth = new double[u.count * v.count];
        Arrays.fill(depth, Double.NEGATIVE_INFINITY);
        double[] area = new double[depth.length];
        for (Box box : boxes) {
            AABB bounds = box.bounds;
            double face = sign > 0 ? high(bounds, axis) : -low(bounds, axis);
            double left = low(bounds, a), right = high(bounds, a);
            double bottom = low(bounds, b), top = high(bounds, b);
            int x0 = u.index(left), x1 = u.index(right), y0 = v.index(bottom), y1 = v.index(top);
            for (int y = y0; y <= y1; y++) {
                double height = v.overlap(y, bottom, top);
                for (int x = x0; x <= x1; x++) {
                    int index = y * u.count + x;
                    if (face < depth[index]) continue;
                    double coverage = height * u.overlap(x, left, right);
                    if (coverage <= 1e-12) continue;
                    if (face > depth[index]) area[index] = 0;
                    depth[index] = face;
                    if (!box.liftProvider) area[index] = Math.min(u.step * v.step, area[index] + coverage);
                }
            }
        }
        for (int row = 0; row < v.count; row += v.binSize) {
            for (int col = 0; col < u.count; col += u.binSize) {
                double total = 0, distance = 0, centerU = 0, centerV = 0, slopeU = 0, slopeV = 0;
                for (int y = row; y < row + v.binSize; y++) {
                    for (int x = col; x < col + u.binSize; x++) {
                        int index = y * u.count + x;
                        double weight = area[index];
                        if (weight == 0) continue;
                        total += weight;
                        distance += weight * depth[index];
                        centerU += weight * u.center(x);
                        centerV += weight * v.center(y);
                        slopeU += weight * u.slope(depth, index, x, 1);
                        slopeV += weight * v.slope(depth, index, y, u.count);
                    }
                }
                if (total == 0) continue;
                Vector3d position = new Vector3d().setComponent(axis, sign * distance / total)
                        .setComponent(a, centerU / total).setComponent(b, centerV / total);
                Vector3d normal = new Vector3d().setComponent(axis, sign)
                        .setComponent(a, -slopeU / total).setComponent(b, -slopeV / total).normalize();
                panels.add(new Panel(position, normal, axis, total));
            }
        }
    }

    private static double low(AABB box, int axis) {
        return axis == 0 ? box.minX : axis == 1 ? box.minY : box.minZ;
    }

    private static double high(AABB box, int axis) {
        return axis == 0 ? box.maxX : axis == 1 ? box.maxY : box.maxZ;
    }

    private static final class Grid {
        final double origin, step;
        final int count, binSize, radius;

        Grid(double min, double max) {
            origin = min;
            double span = max - min;
            int bins = Math.clamp((int) Math.ceil(span) * 2, 2, MAX_BINS);
            binSize = Math.clamp((int) Math.ceil(span * 8 / bins), 1, MAX_SAMPLES / bins);
            count = bins * binSize;
            step = span / count;
            radius = Math.clamp((int) Math.round(1 / step), 1, count / 2);
        }

        int index(double coordinate) {
            return Math.clamp((int) ((coordinate - origin) / step), 0, count - 1);
        }

        double center(int index) {
            return origin + (index + 0.5) * step;
        }

        double overlap(int index, double min, double max) {
            return Math.max(0, Math.min(max, origin + (index + 1) * step) - Math.max(min, origin + index * step));
        }

        double slope(double[] depth, int index, int cell, int stride) {
            int before = Math.min(cell, radius), after = Math.min(count - cell - 1, radius);
            double delta = depth[index + after * stride] - depth[index - before * stride];
            double gradient = delta / ((before + after) * step);
            return Math.abs(gradient) <= 2 ? gradient : 0;
        }
    }
}

package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import dev.ryanhcode.sable.companion.math.Pose3d;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HullStreamlinesTest {
    private static final AABB BODY = new AABB(-2, -1, -1, 2, 1, 1);
    private static final List<HullBuilder.Panel> PANELS = HullBuilder.build(List.of(new HullBuilder.Box(BODY, false)));
    private static final Vec3 UP = new Vec3(0, 1, 0);

    @Test
    void flightCurvesClearTheHullAndAdvanceDownstream() {
        for (var axis : List.of(new Vec3(1, 0, 0), UP, new Vec3(-1, 0, 1).normalize())) {
            var starts = new HashSet<Vec3>();
            for (var points : new HullStreamlines(PANELS, axis, UP).flight()) {
                if (points == null) continue;
                assertTrue(starts.add(points[0]));
                assertTrue(points[0].dot(axis) < 0);
                assertTrue(points[points.length - 1].dot(axis) > 0);
                for (int i = 1; i < points.length; i++) {
                    assertTrue(points[i].subtract(points[i - 1]).dot(axis) > 0);
                    assertTrue(BODY.clip(points[i - 1], points[i]).isEmpty(), points[i - 1] + " to " + points[i]);
                }
            }
            assertTrue(starts.size() >= 4);
            if (axis == UP) assertTrue(starts.size() > 4);
        }
    }

    @Test
    void mountedFanProjectsAllFourRaysOntoTheTargetHull() {
        var pose = new Pose3d();
        pose.rotationPoint().set(20000000.5, 15.5, 20000000.5);
        pose.position().set(10, 20, 30);
        pose.orientation().rotateZ(Math.PI / 2);
        var fan = AerodynamicsDebugRenderer.FanOutlet.at(new Vec3(20000002.5, 15.5, 20000000.5), new Vec3(1, 0, 0), pose);
        assertEquals(0, fan.center().distanceTo(new Vec3(10, 22, 30)), 1e-7);
        assertEquals(0, fan.facing().distanceTo(UP), 1e-7);
        var target = BODY.move(10, 28, 30);
        var hits = new HashSet<Vec3>();
        for (int lane = 0; lane < 4; lane++) {
            Vec3 start = fan.start(lane);
            assertEquals(22.5, start.y, 1e-7);
            assertEquals(0.25, Math.abs(start.x - 10), 1e-7);
            assertEquals(0.25, Math.abs(start.z - 30), 1e-7);
            hits.add(target.clip(start, start.add(fan.facing().scale(8))).orElseThrow());
        }
        assertEquals(4, hits.size());
    }

    @Test
    void fanCurveReturnsToTheNozzleAxis() {
        var lines = new HullStreamlines(PANELS, new Vec3(1, 0, 0), UP);
        for (double offset : new double[]{-0.25, 0, 0.25}) {
            Vec3 nozzle = new Vec3(-6, offset, 0);
            var points = lines.fan(nozzle);
            assertEquals(0, nozzle.distanceTo(points[0]), 1e-7);
            assertTrue(Math.abs(points[points.length / 2].y) > 1);
            assertEquals(nozzle.y, points[points.length - 1].y, 1e-7);
        }
    }
}

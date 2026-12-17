package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import net.minecraft.world.phys.AABB;
import org.joml.Matrix3d;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AerodynamicsTest {
    private static final double EPS = 1e-8;
    private static final Vector3d ZERO = new Vector3d();
    private static final List<HullBuilder.Panel> CUBE = HullBuilder.build(List.of(
            new HullBuilder.Box(new AABB(-1, -1, -1, 1, 1, 1), false)));

    @Test
    void velocitySensorDistinguishesAirspeedFromDynamicPressure() {
        assertEquals(61.25, new AtmosphericEnvironment(1, 10, 343).dynamicPressure(), EPS);
        assertEquals(245, new AtmosphericEnvironment(1, 20, 343).dynamicPressure(), EPS);
        assertEquals(122.5, new AtmosphericEnvironment(0.5, 20, 343).dynamicPressure(), EPS);
        var vacuum = new AtmosphericEnvironment(0, 20, 343);
        assertEquals(20, vacuum.airspeed(), EPS);
        assertEquals(0, vacuum.dynamicPressure(), EPS);
        assertTrue(Double.isNaN(vacuum.mach()));
        assertEquals("vacuum", vacuum.flightRegime());
        assertEquals("--", new VelocitySensorAirData(vacuum).machText().getString());
        assertEquals("--", new VelocitySensorAirData(vacuum).soundSpeedText().getString());
    }

    @Test
    void velocitySensorUsesFixedDecimalsAcrossDisplayRanges() {
        var data = new VelocitySensorAirData(new AtmosphericEnvironment(1, 1.2e-8, 343));
        assertEquals("0.00 m/s", data.airspeedText().getString());
        var fast = new VelocitySensorAirData(new AtmosphericEnvironment(1, 10000, 343));
        assertEquals("61250000.00 Pa", fast.pressureText().getString());
        assertEquals("29.15", fast.machText().getString());
        assertEquals("343.00 m/s", fast.soundSpeedText().getString());
        assertEquals("12.35 m/s", new VelocitySensorAirData(new AtmosphericEnvironment(1, 12.349, 343)).airspeedText().getString());
    }

    @Test
    void unpoweredDragScalesWithPressureAndSpeedSquared() {
        double force = translate(CUBE, 10, 1).force.x;
        assertTrue(force < 0);
        assertEquals(force * 4, translate(CUBE, 20, 1).force.x, EPS);
        assertEquals(force / 2, translate(CUBE, 10, 0.5).force.x, EPS);
        assertEquals(-force, translate(CUBE, -10, 1).force.x, EPS);
        assertEquals(0, translate(CUBE, 10, 0).force.length(), EPS);
        assertEquals(0, translate(CUBE, 10, 1).torque.length(), EPS);
    }

    @Test
    void fallingBlocksRetainImpactSpeedAndRespondToMass() {
        var block = HullBuilder.build(List.of(new HullBuilder.Box(new AABB(-0.5, -0.5, -0.5, 0.5, 0.5, 0.5), false)));
        double freeFall = Math.sqrt(2 * 11 * 64);
        double normal = dropSpeed(block, 1);
        double heavy = dropSpeed(block, 4);
        assertTrue(normal > freeFall * 0.85, "1 kpg impact speed: " + normal);
        assertTrue(heavy > freeFall * 0.95, "4 kpg impact speed: " + heavy);
        assertTrue(normal < heavy && heavy < freeFall);
    }

    private static double dropSpeed(List<HullBuilder.Panel> panels, double mass) {
        var loads = new AerodynamicForces();
        var velocity = new Vector3d();
        var inverseInertia = new Matrix3d().scaling(6 / mass);
        double dt = 0.01;
        double height = 64;
        for (int i = 0; i < 2000 && height > 0; i++) {
            loads.solve(panels, ZERO, velocity, ZERO, model(velocity.y, 1), dt, 1 / mass, inverseInertia, null);
            velocity.y += (loads.force.y / mass - 11) * dt;
            height += velocity.y * dt;
        }
        assertTrue(height <= 0);
        return -velocity.y;
    }

    @Test
    void movingCenterOfMassChangesTorqueButNotTranslationalDrag() {
        var loads = new AerodynamicForces();
        var center = new Vector3d(0, 0.5, 0);
        loads.solve(CUBE, center, new Vector3d(10, 0, 0), ZERO, model(10, 1), 0.005, 0.001, new Matrix3d().scaling(0.0015), null);
        assertEquals(translate(CUBE, 10, 1).force.x, loads.force.x, EPS);
        assertEquals(0.5 * loads.force.x, loads.torque.z, EPS);
    }

    @Test
    void spinningWithoutTranslationProducesRestoringTorque() {
        AerodynamicForces loads = new AerodynamicForces();
        loads.solve(CUBE, ZERO, ZERO, new Vector3d(0, 1, 0), model(0, 1), 0.01, 0.01, new Matrix3d(), null);
        assertEquals(0, loads.force.length(), EPS);
        assertTrue(loads.torque.y < 0);
        assertEquals(0, loads.torque.x, EPS);
        assertEquals(0, loads.torque.z, EPS);
    }

    @Test
    void slabAndWingCastShadowsWithoutCountingHiddenFaces() {
        var slab = new HullBuilder.Box(new AABB(0, 0, 0, 1, 0.5, 1), false);
        var wing = new HullBuilder.Box(new AABB(1, 0, 0, 2, 0.5, 1), true);
        var panels = HullBuilder.build(List.of(slab, wing));
        assertEquals(0.5, panels.stream().filter(p -> p.normal().x() < 0).mapToDouble(HullBuilder.Panel::area).sum(), EPS);
        assertEquals(0, panels.stream().filter(p -> p.normal().x() > 0).mapToDouble(HullBuilder.Panel::area).sum(), EPS);
        assertTrue(translate(panels, 10, 1).force.length() < translate(panels, -10, 1).force.length());
    }

    @Test
    void steppedNoseReducesDragWithoutSteeringSymmetricCraft() {
        var blunt = new HullBuilder.Box(new AABB(-2, -2, -2, 0, 2, 2), false);
        var nose = new HullBuilder.Box(new AABB(0, -1, -1, 1, 1, 1), false);
        var flat = translate(HullBuilder.build(List.of(blunt)), 10, 1);
        var tapered = translate(HullBuilder.build(List.of(blunt, nose)), 10, 1);
        assertTrue(tapered.force.x > flat.force.x);
        assertEquals(0, tapered.force.y, EPS);
        assertEquals(0, tapered.force.z, EPS);
        assertEquals(0, tapered.torque.length(), EPS);
    }

    @Test
    void largeHullKeepsProjectedAreaAndBoundedPanelCount() {
        var outer = new HullBuilder.Box(new AABB(1000000, 0, 0, 1000200, 100, 300), false);
        var inner = new HullBuilder.Box(new AABB(1000001, 1, 1, 1000002, 2, 2), false);
        var panels = HullBuilder.build(List.of(outer, inner));
        assertTrue(panels.size() <= 256);
        assertEquals(30000, panels.stream().filter(p -> p.normal().x() > 0)
                .mapToDouble(HullBuilder.Panel::area).sum(), 1e-5);
    }

    @Test
    void extremeLoadsLoseEnergyAndRecordedImpulsesMatchAppliedTotals() {
        var velocity = new Vector3d(8000, 30, -50);
        var spin = new Vector3d(1, -4, 3);
        var center = new Vector3d(0, 0.5, 0);
        var impulse = new Vector3d();
        var angular = new Vector3d();
        double dt = 0.05;
        var loads = new AerodynamicForces();
        loads.solve(CUBE, center, velocity, spin, model(velocity.length(), 1), dt, 1, new Matrix3d(), (point, value) -> {
            impulse.add(value);
            angular.add(new Vector3d(point).sub(center).cross(value));
        });
        assertTrue(impulse.x < 0);
        assertEquals(0, impulse.distance(new Vector3d(loads.force).mul(dt)), EPS);
        assertEquals(0, angular.distance(new Vector3d(loads.torque).mul(dt)), EPS);
        double before = velocity.lengthSquared() + spin.lengthSquared();
        assertTrue(velocity.add(impulse).lengthSquared() + spin.add(angular).lengthSquared() < before);
    }

    @Test
    void configuredSoundSpeedSetsRegimeIndependentlyOfDensity() {
        assertEquals("subsonic", new AtmosphericEnvironment(1, 79.9, 100).flightRegime());
        assertEquals("transonic", new AtmosphericEnvironment(0.2, 80, 100).flightRegime());
        assertEquals("supersonic", new AtmosphericEnvironment(1, 120, 100).flightRegime());
        assertEquals("hypersonic", new AtmosphericEnvironment(0.2, 500, 100).flightRegime());
        assertEquals(1, new AtmosphericEnvironment(0.2, 343, 343).mach(), EPS);
    }

    @Test
    void independentMachEffectsLeaveSkinFrictionAndTorqueAlone() {
        var air = new AtmosphericEnvironment(1, 343, 343);
        var off = MachDrag.of(air, false, false);
        var pressureOnly = MachDrag.of(air, true, false);
        var wavesOnly = MachDrag.of(air, false, true);
        var loads = new AerodynamicForces();
        var velocity = new Vector3d(343, 0, 0);
        var center = new Vector3d(0, 0.3, 0);
        var inertia = new Matrix3d().scaling(1e-7);
        loads.solve(CUBE, center, velocity, ZERO, off, 0.01, 1e-6, inertia, null);
        double baseline = loads.force.x, torque = loads.torque.z;
        loads.solve(CUBE, center, velocity, ZERO, pressureOnly, 0.01, 1e-6, inertia, null);
        assertEquals(0, loads.waveDrag, EPS);
        assertEquals(baseline - 0.35 * 0.35 * 4 * 343 * 343, loads.force.x, EPS);
        loads.solve(CUBE, center, velocity, ZERO, wavesOnly, 0.01, 1e-6, inertia, null);
        assertTrue(loads.waveDrag > 0);
        assertEquals(baseline - loads.waveDrag, loads.force.x, EPS);
        assertEquals(torque, loads.torque.z, EPS);
        loads.solve(CUBE, center, velocity, ZERO, model(343, 0), 0.01, 1e-6, inertia, null);
        assertEquals(0, loads.waveDrag, EPS);
        assertEquals(0, loads.force.length(), EPS);
    }

    @Test
    void profileTracksOrientationAndHullEditsAndRewardsTapers() {
        var body = new HullBuilder.Box(new AABB(-4, -2, -2, 4, 2, 2), false);
        var flat = HullBuilder.build(List.of(body));
        var profile = new WaveProfile();
        var forward = new Vector3d(1, 0, 0);
        profile.update(flat, forward);
        assertEquals(16, profile.peak, EPS);
        double blunt = profile.waveArea;
        profile.update(flat, new Vector3d(0, 0, 1));
        assertEquals(32, profile.peak, EPS);
        profile.update(flat, forward);
        var nose = new HullBuilder.Box(new AABB(4, -1, -1, 6, 1, 1), false);
        var tail = new HullBuilder.Box(new AABB(-6, -1, -1, -4, 1, 1), false);
        profile.update(HullBuilder.build(List.of(body, nose, tail)), forward);
        assertEquals(16, profile.peak, EPS);
        assertTrue(profile.waveArea > 0 && profile.waveArea < blunt);
    }

    @Test
    void equalThrustFavorsTapersAcrossSubstepRates() {
        var flat = HullBuilder.build(List.of(new HullBuilder.Box(new AABB(-6, -2, -2, 6, 2, 2), false)));
        var tapered = HullBuilder.build(List.of(
                new HullBuilder.Box(new AABB(-4, -2, -2, 4, 2, 2), false),
                new HullBuilder.Box(new AABB(4, -1, -1, 6, 1, 1), false),
                new HullBuilder.Box(new AABB(-6, -1, -1, -4, 1, 1), false)));
        double bluntSpeed = cruise(flat, 0.01);
        double taperedSpeed = cruise(tapered, 0.01);
        assertTrue(bluntSpeed > 0.8 * 343 && bluntSpeed < 343);
        assertTrue(taperedSpeed > bluntSpeed);
        assertEquals(bluntSpeed, cruise(flat, 0.025), 0.01);
        assertEquals(taperedSpeed, cruise(tapered, 0.025), 0.01);
    }

    private static double cruise(List<HullBuilder.Panel> panels, double dt) {
        var loads = new AerodynamicForces();
        var velocity = new Vector3d();
        var inverseInertia = new Matrix3d().scaling(1e-5);
        for (int step = 0; step < 30 / dt; step++) {
            loads.solve(panels, ZERO, velocity, ZERO, model(velocity.x, 1), dt, 1.0 / 5000, inverseInertia, null);
            velocity.x += (800000 + loads.force.x) * dt / 5000;
        }
        return velocity.x;
    }

    @Test
    void speedSweepHasNoBarrierOrDragReversal() {
        double previous = 0;
        for (int speed = 1; speed <= 2000; speed++) {
            var loads = translate(CUBE, speed, 1);
            double resistance = -loads.force.x;
            assertTrue(resistance > previous, "speed " + speed);
            assertEquals(0, loads.torque.length(), EPS);
            if (speed <= 257) assertEquals(0, loads.waveDrag, EPS);
            previous = resistance;
        }
        assertEquals(1.4, model(343 * 1.1, 1).multiplier(), EPS);
        assertEquals(1, model(343 * 3, 1).multiplier(), EPS);
        assertEquals(0.5 * translate(CUBE, 350, 1).waveDrag, translate(CUBE, 350, 0.5).waveDrag, EPS);
        assertEquals(-translate(CUBE, 350, 1).force.x, translate(CUBE, -350, 1).force.x, EPS);
    }

    private static MachDrag model(double speed, double pressure) {
        return MachDrag.of(new AtmosphericEnvironment(pressure, Math.abs(speed), 343), true, true);
    }

    private static AerodynamicForces translate(List<HullBuilder.Panel> panels, double speed, double pressure) {
        var loads = new AerodynamicForces();
        loads.solve(panels, ZERO, new Vector3d(speed, 0, 0), ZERO, model(speed, pressure), 0.01,
                0.001, new Matrix3d().scaling(0.0015), null);
        return loads;
    }
}

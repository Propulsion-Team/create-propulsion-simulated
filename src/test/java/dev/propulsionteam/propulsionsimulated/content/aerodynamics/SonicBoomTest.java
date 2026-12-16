package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SonicBoomTest {
    private static final double EPS = 1e-7;

    @Test
    void machOneReferenceGainScalesWithAreaAndDistance() {
        var crossing = new AtmosphericEnvironment(1, 343, 343);
        var medium = SonicBoom.of(crossing, 16);
        assertEquals(1.2, medium.volume(), EPS);
        assertTrue(SonicBoom.of(crossing, 1).volume() < medium.volume());
        var wave = new SonicBoom.Wave(Vec3.ZERO, 0, medium);
        assertEquals(1.2, wave.volume(Vec3.ZERO), EPS);
        assertTrue(wave.volume(new Vec3(100, 0, 0)) < medium.volume());
        assertEquals(0, SonicBoom.of(new AtmosphericEnvironment(0, 343, 343), 16).volume(), EPS);
    }

    @Test
    void sizeAndPressureAffectSoundButMachOnlyCapsAudio() {
        var air = new AtmosphericEnvironment(1, 600, 200);
        var small = SonicBoom.of(air, 1);
        var medium = SonicBoom.of(air, 16);
        var large = SonicBoom.of(air, 256);
        assertEquals(96, small.range(), EPS);
        assertEquals(256, medium.range(), EPS);
        assertEquals(512, large.range(), EPS);
        assertEquals(4 * medium.radius(), large.radius(), EPS);
        assertTrue(small.volume() < medium.volume() && medium.volume() < large.volume());
        var fast = SonicBoom.of(new AtmosphericEnvironment(1, 1200, 200), 16);
        assertEquals(6, fast.mach(), EPS);
        assertEquals(medium.pitch(), fast.pitch(), EPS);
        assertEquals(medium.volume(), fast.volume(), EPS);
        var thin = SonicBoom.of(new AtmosphericEnvironment(0.25, 600, 200), 16);
        assertEquals(medium.volume() / 2, thin.volume(), EPS);
        assertEquals(medium.strength() / 2, thin.strength(), EPS);
    }

    @Test
    void thresholdJitterAndLoadingSupersonicDoNotReplayTransition() {
        var transition = new SonicBoom.Transition();
        assertFalse(transition.update(1.3));
        assertFalse(transition.update(0.8));
        assertTrue(transition.update(1));
        assertFalse(transition.update(0.97));
        assertFalse(transition.update(1.1));
        assertFalse(transition.update(0.94));
        assertTrue(transition.update(1.1));
        assertFalse(transition.update(Double.NaN));
        assertFalse(transition.update(1.4));
    }

    @Test
    void straightPassArrivesAtMachConeOnceAndFromEmissionPoint() {
        var boom = SonicBoom.of(new AtmosphericEnvironment(1, 400, 200), 16);
        var listener = new Vec3(0, 100, 0);
        var flyby = new SonicBoom.Flyby();
        int heard = 0;
        for (int tick = 1; tick <= 40; tick++) {
            double x = (tick - 15) * 20;
            var wave = boom.earliest(new Vec3(x - 20, 0, 0), new Vec3(x, 0, 0), listener, tick, 0);
            if (wave != null) flyby.observe(wave, listener, x < 0, tick);
            var result = flyby.poll(listener, tick);
            if (result != null) {
                heard++;
                assertEquals(24, tick);
                assertEquals(-100 / Math.sqrt(3), result.origin().x, EPS);
                assertEquals(15 + 5 * Math.sqrt(3), result.arrival(listener), EPS);
                assertTrue(result.volume(listener) > 0 && result.volume(listener) < boom.volume());
            }
        }
        assertEquals(1, heard);
        assertTrue(flyby.expired(40));
    }

    @Test
    void crossingPartwayThroughTickDoesNotEmitBeforeMachOne() {
        var boom = SonicBoom.of(new AtmosphericEnvironment(1, 400, 200), 16);
        var listener = new Vec3(5, 0, 0);
        var wave = boom.earliest(Vec3.ZERO, new Vec3(20, 0, 0), listener, 10, 0.75);
        assertEquals(15, wave.origin().x, EPS);
        assertEquals(9.75, wave.emitted(), EPS);
        assertEquals(10.75, wave.arrival(listener), EPS);
    }

    @Test
    void sweptPassReachesObserverEvenAfterAircraftLeavesRange() {
        var boom = SonicBoom.of(new AtmosphericEnvironment(1, 12000, 200), 1);
        var start = new Vec3(-300, 0, 0);
        var end = new Vec3(300, 0, 0);
        assertNull(boom.earliest(start, end, new Vec3(0, 97, 0), 1, 0));
        var listener = new Vec3(0, 30, 0);
        var wave = boom.earliest(start, end, listener, 1, 0);
        assertNotNull(wave);
        var flyby = new SonicBoom.Flyby();
        flyby.observe(wave, listener, false, 1);
        assertNull(flyby.poll(listener, 3));
        assertEquals(wave, flyby.poll(listener, 4));
        assertNull(flyby.poll(listener, 5));
        assertEquals(0, wave.volume(new Vec3(0, 120, 0)), EPS);
        var returning = boom.earliest(end, start, listener, 12, 0);
        flyby.observe(returning, listener, false, 12);
        assertEquals(returning, flyby.poll(listener, 15));
    }
}

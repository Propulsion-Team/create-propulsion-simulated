package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GForcePhysiologyTest {
    private static final Vector3d ZERO = new Vector3d();
    private static final Vector3d UP = new Vector3d(0, 1, 0);
    private static final Vector3d GRAVITY = new Vector3d(0, -11, 0);

    @Test
    void measuresSpecificForceRatherThanSpeedOrAirPressure() {
        var state = new GForcePhysiology();
        var cruise = new Vector3d(500, 0, 0);
        assertEquals(1, state.measure(cruise, ZERO, ZERO, UP, GRAVITY, 11), 1e-8);
        assertEquals(-1, state.measure(cruise, ZERO, ZERO, new Vector3d(0, -1, 0), GRAVITY, 11), 1e-8);
        assertEquals(0, state.measure(cruise.add(0, -0.55, 0), ZERO, ZERO, UP, GRAVITY, 11), 1e-8);
        assertEquals(6, state.measure(cruise.add(0, 3.3, 0), ZERO, ZERO, UP, ZERO, 11), 1e-8);
    }

    @Test
    void pitchAccelerationAndRotationDependOnSeatPosition() {
        var state = new GForcePhysiology();
        var spin = new Vector3d(0, 0, 1);
        var seat = new Vector3d(5.5, 0, 0);
        state.measure(ZERO, ZERO, seat, UP, GRAVITY, 11);
        state.measure(ZERO, spin, seat, UP, GRAVITY, 11);
        assertEquals(11, state.load, 1e-8);
        assertEquals(3, state.measure(ZERO, spin, new Vector3d(0, -22, 0), UP, GRAVITY, 11), 1e-8);
        assertEquals(1, state.measure(ZERO, spin, ZERO, UP, GRAVITY, 11), 1e-8);
    }

    @Test
    void filtersSingleTickImpactsButRepeatedPullsAccumulate() {
        var state = new GForcePhysiology();
        hold(state, 1, 5);
        hold(state, 80, 1);
        hold(state, 1, 5);
        assertEquals(0, state.strain);
        assertEquals(0, state.resistance());
        hold(state, 6, 120);
        assertEquals(0.6, state.strain, 0.01);
        hold(state, 1, 10);
        hold(state, 6, 110);
        assertEquals(1, state.blackout);
        assertEquals(1, state.resistance());
        hold(state, 1, 50);
        assertTrue(state.blackout < 1 && state.positive > 0);
        hold(state, 1, 65);
        assertEquals(0, state.strain);
        assertEquals(0, state.resistance());
    }

    @Test
    void exposureTimingAndRedoutAreSignDependent() {
        for (int g : new int[]{6, 8, 10, -4}) {
            var state = new GForcePhysiology();
            int ticks = 0;
            while (state.resistance() < 1 && ticks < 300) {
                hold(state, g, 1);
                ticks++;
            }
            double seconds = ticks / 20.0;
            if (g == 6) assertTrue(seconds >= 8 && seconds <= 12);
            else if (g == 8) assertTrue(seconds >= 3 && seconds <= 5);
            else assertTrue(seconds >= 1 && seconds <= 2);
            assertEquals(g < 0, state.negative > 0);
            assertEquals(g > 0, state.positive > 0);
        }
    }

    @Test
    void toleranceAndBlackoutSettingsAreIndependent() {
        var state = new GForcePhysiology();
        for (int i = 0; i < 300; i++) state.update(6, 2, 1, 1, true);
        assertEquals(0, state.strain);
        for (int i = 0; i < 100; i++) state.update(-4, 2, 1, 1, false);
        assertEquals(1, state.strain);
        assertEquals(0, state.blackout);
        assertTrue(state.resistance() < 1);
        for (int i = 0; i < 55; i++) state.update(1, 1, 1, 2, true);
        assertEquals(0, state.strain);
    }

    private static void hold(GForcePhysiology state, double g, int ticks) {
        for (int i = 0; i < ticks; i++) state.update(g, 1, 1, 1, true);
    }
}

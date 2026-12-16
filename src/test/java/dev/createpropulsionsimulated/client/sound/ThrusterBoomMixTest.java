package dev.createpropulsionsimulated.client.sound;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThrusterBoomMixTest {
    @Test
    void nearbyImpactCutsThroughEnginesThenRestoresTheirVolume() {
        ThrusterLoopSoundController.duckForBoom(100, 1.2f);
        float impact = ThrusterLoopSoundController.boomGain(100);
        assertTrue(impact > 0 && impact < 0.2f);
        ThrusterLoopSoundController.duckForBoom(103, 0.03f);
        assertEquals(impact, ThrusterLoopSoundController.boomGain(107));
        float recovering = ThrusterLoopSoundController.boomGain(115);
        assertTrue(recovering > impact && recovering < 1);
        assertEquals(1, ThrusterLoopSoundController.boomGain(120));
        ThrusterLoopSoundController.duckForBoom(130, 0.03f);
        assertTrue(ThrusterLoopSoundController.boomGain(130) > 0.9f);
    }
}

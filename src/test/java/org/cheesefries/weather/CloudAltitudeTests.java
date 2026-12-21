package org.cheesefries.weather;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.planet.atmosphere.WeatherSample;

import static org.junit.jupiter.api.Assertions.*;

class CloudAltitudeTests {
    @Test void monotoneWithRoomAtThePackedCeiling() {
        assertEquals(251, CloudAltitude.display(123));
        assertEquals(832, CloudAltitude.display(704));
        assertEquals(960, CloudAltitude.display(960));
        for (int y = -64; y <= 1200; y++) {
            double shown = CloudAltitude.display(y);
            assertTrue(shown < CloudAltitude.display(y + .125));
            assertEquals(y, CloudAltitude.physical(shown), 1e-6);
        }
    }

    @Test void lowDeckShiftsAsOneEvenWhenTerrainIsUnknown() {
        var s = new LayerStack().clear(63);
        s.lowType = LayerStack.STRATUS;
        s.nimbostratus = true;
        s.lowCover = s.midCover = .5f;
        s.lowBaseY = s.midBaseY = 135;
        s.lowTopY = 143;
        s.midTopY = 211;
        CloudAltitude.raise(s, Double.NaN);
        assertEquals(263, s.lowBaseY);
        assertEquals(s.lowBaseY, s.midBaseY);
        assertEquals(271, s.lowTopY);
        assertEquals(339, s.midTopY);
        assertEquals(.5f, s.lowCover);
        assertEquals(63, s.highBaseY);
        assertEquals(63, s.highTopY);
    }

    @Test void keepHighLayerAboveTheFarSummit() {
        var s = new LayerStack().clear(704);
        s.lowType = LayerStack.STRATOCUMULUS;
        s.lowCover = s.midCover = s.highCover = .4f;
        s.lowBaseY = 764;
        s.lowTopY = 824;
        s.midBaseY = 884;
        s.midTopY = 924;
        s.highBaseY = 463;
        s.highTopY = 493;
        CloudAltitude.raise(s, 704);
        assertEquals(862, s.lowBaseY);
        assertTrue(s.midBaseY >= s.lowTopY);
        assertEquals(942, s.highBaseY);
        assertEquals(957, s.highTopY);
    }

    @Test void localFogStaysOnTheGroundWhileTheCompressedDeckClearsTheRidge() {
        var s = new LayerStack().clear(512);
        s.lowType = LayerStack.FOG;
        s.lowCover = .7f;
        s.fogTopY = s.lowTopY = 520;
        s.midCover = .3f;
        s.midBaseY = 431;
        s.midTopY = 441;
        CloudAltitude.raise(s, 512);
        assertEquals(512, s.lowBaseY);
        assertEquals(520, s.lowTopY);
        assertEquals(520, s.fogTopY);
        assertEquals(700, s.midBaseY);
        assertEquals(710, s.midTopY);
    }

    @Test void onlySkyQueriesMoveTheDeckImmersionTests() {
        assertFalse(CloudAltitude.camera());
        var sample = new WeatherSample();
        assertSame(sample, CloudAltitude.camera(() -> {
            assertTrue(CloudAltitude.camera());
            return sample;
        }));
        assertFalse(CloudAltitude.camera());
        assertThrows(IllegalStateException.class, () -> CloudAltitude.camera(() -> {
            throw new IllegalStateException();
        }));
        assertFalse(CloudAltitude.camera());
    }
}

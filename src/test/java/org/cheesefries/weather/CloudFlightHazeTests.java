package org.cheesefries.weather;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.gpu.CloudFrameValues;
import org.realisticworldgen.planet.PlanetConfig.Topology;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;
import org.realisticworldgen.planet.atmosphere.SkyTravelTests;
import org.realisticworldgen.planet.atmosphere.WeatherFrame;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CloudFlightHazeTests {
    private final WeatherFrame west = SkyTravelTests.window(Topology.BOUNDED, 0, 4);
    private final double edge = west.blockX(0) + 3.5 * west.cellWidth();
    private final CloudFlightHaze flight = new CloudFlightHaze();

    private AtmosphereNow sample(long tick, long generation) {
        return new AtmosphereNow(true, 42, generation, tick, tick, 0, 1, 1, false, west, west, .5, 0,
                AtmosphereNow.Player.CALM, AtmosphereNow.Player.CALM, List.of(), List.of());
    }

    private CloudFrameValues render(long tick, double offset, long generation) {
        boolean inside = offset < 0;
        var frame = CloudFrameValues.of(new CloudFrameValues.Inputs(6000, inside ? 1 : 0,
                0, 0xffffff, 512, 84, 63, 2048, 0, 2, 8), inside ? .96 : .95);
        float light = frame.lightR;
        flight.update(frame, sample(tick, generation), edge + offset, 84, 0);
        assertEquals(light, frame.lightR);
        assertEquals(0, frame.whiteout);
        return frame;
    }

    @Test void repeatedBriefLossDoesNotFlashTheUnderDeckHaze() {
        var previous = render(0, -.125, 1);
        for (int i = 1; i <= 24; i++) {
            var next = render(i, i % 2 == 0 ? -.125 : .125, 1);
            assertEquals(previous.inverseVisibility, next.inverseVisibility);
            assertEquals(previous.hazeScaleHeight, next.hazeScaleHeight);
        }
    }

    @Test void aLongerGapFadesOncePerTickAndReachesTheUncoveredFrame() {
        var plain = render(0, 1, 1);
        var previous = render(1, -1, 1);
        for (int i = 2; i <= 24; i++) {
            var next = render(i, i - 1, 1);
            assertTrue(next.inverseVisibility >= previous.inverseVisibility / 1.18f);
            assertTrue(next.hazeScaleHeight >= previous.hazeScaleHeight / 1.09f);
            assertEquals(next.inverseVisibility, render(i, i - 1, 1).inverseVisibility);
            previous = next;
        }
        assertEquals(plain.inverseVisibility, previous.inverseVisibility);
        assertEquals(plain.hazeScaleHeight, previous.hazeScaleHeight);
    }

    @Test void resetsAndTeleportsNeverImportTheOldHaze() {
        var plain = render(0, 1, 1);
        render(1, -1, 1);
        assertEquals(plain.inverseVisibility, render(2, 80, 1).inverseVisibility);
        render(3, -1, 1);
        assertEquals(plain.inverseVisibility, render(4, 1, 2).inverseVisibility);
        render(5, -1, 2);
        assertEquals(plain.inverseVisibility, render(9, 1, 2).inverseVisibility);
        render(10, -1, 2);
        flight.clear();
        assertEquals(plain.inverseVisibility, render(11, 1, 2).inverseVisibility);
    }
}

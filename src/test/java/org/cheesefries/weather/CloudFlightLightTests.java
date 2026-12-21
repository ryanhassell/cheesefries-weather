package org.cheesefries.weather;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.CloudPalette;
import org.realisticworldgen.client.clouds.FaceLightTerms;
import org.realisticworldgen.client.clouds.PackedFace;
import org.realisticworldgen.client.clouds.gpu.CloudFrameValues;
import org.realisticworldgen.planet.PlanetConfig.Topology;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;
import org.realisticworldgen.planet.atmosphere.SkyTravelTests;
import org.realisticworldgen.planet.atmosphere.WeatherFrame;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CloudFlightLightTests {
    private final WeatherFrame west = SkyTravelTests.window(Topology.BOUNDED, 0, 4);
    private final double edge = west.blockX(0) + 3.5 * west.cellWidth();
    private final CloudFlightLight light = new CloudFlightLight();

    private AtmosphereNow sample(int tick, long generation) {
        return new AtmosphereNow(true, 42, generation, tick, tick, 0, 1, 1, false, west, west, .5, 0,
                AtmosphereNow.Player.CALM, AtmosphereNow.Player.CALM, List.of(), List.of());
    }

    private float step(int tick, double dx, double height) {
        return light.update(dx < 0 ? .92f : 0, sample(tick, 1), edge + dx, height, 0);
    }

    private static CloudFrameValues frame(int style, float darkness, int y, double haze) {
        return CloudFrameValues.of(new CloudFrameValues.Inputs(6000, CloudPalette.lightRainFromSkyDarkness(darkness),
                0, 0xffffff, 512, y, 63, 2048, 0, style, 8, CloudPalette.overcastFromSkyDarkness(darkness)), haze);
    }

    @Test void oneTickLossDuringClimbPreservesFaceShadingAndOriginalOpticalDepth() {
        int down = PackedFace.word1(CloudPalette.FACE_DOWN, false, 0, FaceLightTerms.pack(.88, .72, .35));
        for (int style = 0; style < 3; style++) for (double haze : new double[]{0, .82}) {
            light.clear();
            int first = frame(style, .92f, 240, haze).litRgb(down, 0, 80, 0);
            for (int t = 0; t <= 12; t++) {
                int y = 240 + 4 * t;
                boolean covered = t % 2 == 0;
                var actual = frame(style, step(t, covered ? -.125 : .125, y), y, haze);
                light.restoreHaze(actual, haze);
                var raw = frame(style, covered ? .92f : 0, y, haze);
                assertEquals(first, actual.litRgb(down, 0, 80, 0));
                assertEquals(raw.inverseVisibility, actual.inverseVisibility);
                assertEquals(raw.hazeScaleHeight, actual.hazeScaleHeight);
                assertEquals(raw.whiteout, actual.whiteout);
            }
        }
    }

    @Test void firstMissKeepsDaylightEvenWhenDarknessIsZero() {
        for (int tick = 0; tick < 10; tick++) {
            boolean ok = tick % 2 == 0;
            light.update(0, ok ? 1 : 0, sample(tick, 1), edge + (ok ? -.125 : .125), 260, 0);
            var view = frame(0, 0, 260, 0);
            float before = view.bottomR;
            light.daylight(view);
            assertEquals(before, view.bottomR);
        }
        light.update(0, 0, sample(10, 1), edge + .125, 260, 0);
        var view = frame(0, 0, 260, 0);
        float before = view.bottomR;
        light.daylight(view);
        assertTrue(view.bottomR > before);
    }

    @Test void sustainedLossClearsAndReturnsOncePerTick() {
        float previous = step(0, -1, 260);
        assertEquals(.92f, previous);
        for (int t = 1; t <= 34; t++) {
            double dx = t <= 17 ? .5 : -.5;
            float value = step(t, dx, 260);
            assertEquals(value, step(t, dx, 260));
            assertTrue(Math.abs(value - previous) <= 1f / 16);
            if (t == 1) assertEquals(previous, value);
            if (t == 17) assertEquals(0, value);
            previous = value;
        }
        assertEquals(.92f, previous);
    }

    @Test void realWeatherAndDiscontinuousTravelAreImmediate() {
        assertEquals(0, step(0, 1, 220));
        assertEquals(.92f, step(1, -1, 220));
        assertEquals(0, light.update(0, sample(2, 1), edge - 1, 220, 0));
        assertEquals(.92f, step(3, -1, 220));
        assertEquals(0, step(4, 1, 300));
        step(5, -1, 300);
        assertEquals(0, step(6, 80, 300));
        step(7, -1, 300);
        assertEquals(0, light.update(0, sample(8, 2), edge + 1, 300, 0));
        step(9, -1, 300);
        assertEquals(0, step(12, 1, 300));
        step(13, -1, 300);
        light.clear();
        assertEquals(0, step(14, 1, 300));
    }
}

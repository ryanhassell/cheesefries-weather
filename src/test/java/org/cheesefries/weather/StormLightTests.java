package org.cheesefries.weather;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.AtmosphereSkyMapping;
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

class StormLightTests {
    private static final float DARK = .92f;
    private static final float STORM = (float) AtmosphereSkyMapping.thunderLevel(DARK, false);
    private final WeatherFrame window = SkyTravelTests.window(Topology.BOUNDED, 0, 4);
    private final CloudFlightLight light = new CloudFlightLight();

    private float camera(int tick, float rain, boolean local) {
        var eye = new AtmosphereNow.Player(rain, 0, 0, 0, 0, DARK, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 0);
        var now = new AtmosphereNow(true, 42, 1, tick, tick, 0, 1, 1, false, window, window, .5, 0,
                eye, eye, List.of(), List.of());
        double edge = window.blockX(0) + 3.5 * window.cellWidth();
        return light.palette(local ? DARK : 0, now, edge + (local ? -.1 : .1), 142, 0);
    }

    private CloudFrameValues frame(float d, int time, int style, float thunder) {
        var f = CloudFrameValues.of(new CloudFrameValues.Inputs(time, CloudPalette.lightRainFromSkyDarkness(d),
                .4, 0x2c303b, 512, 142, 63, 2048, 0, style, 8, CloudPalette.overcastFromSkyDarkness(d)), .4);
        light.daylight(f, thunder);
        light.restoreHaze(f, .4);
        return f;
    }

    private static int face(CloudFrameValues f, int direction, double density) {
        int packed = PackedFace.word1(direction, false, 13, FaceLightTerms.pack(density, .7, .2));
        return f.litRgb(packed, 100, 200, 400) >> 8 & 255;
    }

    @Test void dryCameraUnderThunderheadRetainsDetailWithoutSunlitDots() {
        float d = camera(320, 0, true);
        var dry = frame(d, 3520, 0, 0);
        var storm = frame(d, 3520, 0, STORM);
        for (int dir : new int[]{CloudPalette.FACE_NORTH, CloudPalette.FACE_DOWN}) {
            int bright = face(storm, dir, .92);
            assertTrue(bright < .8 * face(dry, dir, .92));
            assertTrue(bright > face(storm, dir, .62) + 25);
        }
        assertEquals(dry.inverseVisibility, storm.inverseVisibility);
        assertEquals(dry.hazeScaleHeight, storm.hazeScaleHeight);
        assertEquals(dry.whiteout, storm.whiteout);
        assertEquals(dry.flash, storm.flash);
        assertEquals(dry.rimGain, storm.rimGain);
    }

    @Test void easedSkyDoesNotStepOrDoubleDimDuringAWindowHandover() {
        float d = camera(320, 0, true);
        float last = frame(d, 3520, 0, 0).topR;
        for (int i = 1; i <= 50; i++) {
            var f = frame(d, 3520, 0, i * .02f);
            assertTrue(f.topR <= last && last - f.topR < .02f);
            last = f.topR;
        }
        assertEquals(last, frame(camera(321, 0, false), 3520, 0, STORM).topR);
        assertEquals(last, frame(camera(322, 0, true), 3520, 0, STORM).topR);
        assertEquals(last, frame(d, 3520, 0, 1).topR);
    }

    @Test void nightWetDeckOtherStylesAndResetAreUnaffected() {
        float dry = camera(320, 0, true);
        for (int style = 1; style <= 2; style++)
            assertEquals(frame(dry, 3520, style, 0).lightR, frame(dry, 3520, style, STORM).lightR);
        assertEquals(frame(dry, 18000, 0, 0).bottomR, frame(dry, 18000, 0, STORM).bottomR);
        float wet = camera(321, 1, true);
        assertEquals(frame(wet, 3520, 0, 0).sideR, frame(wet, 3520, 0, STORM).sideR);
        light.clear();
        assertEquals(frame(dry, 3520, 0, 0).topR, frame(dry, 3520, 0, STORM).topR);
    }
}
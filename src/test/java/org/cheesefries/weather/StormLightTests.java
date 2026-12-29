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

    private CloudFrameValues bank(int tick, float rain, float snow, float cover, int time) {
        var eye = new AtmosphereNow.Player(rain, snow, 0, 0, 0, .10f, cover, cover, 0, 0, 0, 0, 0, .10f, 0, 0, 0, 0);
        var now = new AtmosphereNow(true, 42, 1, tick, tick, 0, 1, 1, false, window, window, .5, 0,
                eye, eye, List.of(), List.of());
        return frame(light.palette(.10f, now, window.blockX(0), 96, 0), time, 0, 0);
    }

    @Test void lowOpticalDepthRainTamesGlareWithoutCrushingShadows() {
        var rain = bank(0, .63f, 0, .86f, 1451);
        light.clear();
        var open = bank(0, .63f, 0, .30f, 1451);
        assertTrue(rain.lightR < .6f * open.lightR);
        assertTrue(rain.rimGain < .5f * open.rimGain);
        assertTrue(rain.bottomR > .85f * open.bottomR);
        assertEquals(open.inverseVisibility, rain.inverseVisibility);
        assertEquals(open.hazeScaleHeight, rain.hazeScaleHeight);
        assertEquals(open.whiteout, rain.whiteout);
        assertEquals(open.flash, rain.flash);
    }

    @Test void onlyDaytimeLiquidRainUnderCoverBuildsTheCorrectionOncePerTick() {
        for (int time : new int[]{1451, 18000}) {
            light.clear();
            var open = bank(0, .63f, 0, .30f, time);
            assertEquals(open.lightR, bank(1, 0, .63f, .90f, time).lightR);
            var first = bank(2, .63f, 0, .90f, time);
            assertTrue(first.lightR >= open.lightR * .95f);
            assertEquals(first.lightR, bank(2, .63f, 0, .90f, time).lightR);
            if (time == 18000) assertEquals(open.lightR, first.lightR);
            assertEquals(open.lightR, bank(3, .63f, 0, .30f, time).lightR);
        }
    }

    @Test void healthyClockResumeKeepsRainGlareSuppressedOnlyAtTheSameSite() {
        var eye = new AtmosphereNow.Player(.63f, 0, 0, 0, 0, .10f, .86f, .86f, 0, 0, 0, 0, 0, .10f, 0, 0, 0, 0);
        var jump = new AtmosphereNow(true, 42, 2, 1, 1, 1, 1, 1, false, window, window, .5, 0,
                eye, eye, List.of(), List.of());
        var before = bank(0, .63f, 0, .86f, 1451);
        var same = frame(light.palette(.10f, jump, window.blockX(0), 96, 0), 1451, 0, 0);
        assertEquals(before.lightR, same.lightR);
        var moved = frame(light.palette(.10f, jump, window.blockX(0), 196, 0), 1451, 0, 0);
        assertTrue(moved.lightR > before.lightR);
        light.clear();
        var fresh = frame(light.palette(.10f, jump, window.blockX(0), 96, 0), 1451, 0, 0);
        assertEquals(fresh.lightR, moved.lightR);

        double edge = window.blockX(0) + 3.5 * window.cellWidth();
        light.clear();
        float last = 0;
        for (int i = 0; i <= 3; i++) {
            var now = new AtmosphereNow(true, 42, i == 0 ? 1 : 2, i, i, i == 0 ? 0 : 1.01 - i * .01,
                    1, 1, i == 0, window, window, .5, 0, eye, eye, List.of(), List.of());
            float d = light.palette(i == 2 ? 0 : .10f, now, edge + (i == 2 ? .1 : -.1), 96, 0);
            float key = frame(d, 1451, 0, 0).lightR;
            if (i > 0) assertEquals(last, key);
            last = key;
        }
    }

    private CloudFrameValues recovering(int tick, long generation, double height, float rain, float cover, double blend) {
        var eye = new AtmosphereNow.Player(rain, 0, 0, 0, 0, .10f, cover, cover, 0, 0, 0, 0, 0, .10f, 0, 0, 0, 0);
        var now = new AtmosphereNow(true, 42, generation, tick, tick, blend, 1, 1, false, window, window, .5, 0,
                eye, eye, List.of(), List.of());
        return frame(light.palette(.10f, now, window.blockX(0), height, 0), 1451, 0, 0);
    }

    @Test void missingARenderAtOrDuringResumeDoesNotRelightTheWetBank() {
        var steady = bank(0, .63f, 0, .86f, 1451);
        for (int tick : new int[]{2, 2, 5, 9}) {
            var gap = recovering(tick, 2, 96, .63f, .86f, 1 - (tick - 2) / 100.0);
            assertEquals(steady.lightR, gap.lightR);
            assertEquals(steady.rimGain, gap.rimGain);
            assertEquals(steady.inverseVisibility, gap.inverseVisibility);
        }
    }

    private void assertFresh(int tick, long generation, double y, float rain, float cover) {
        light.clear();
        bank(0, .63f, 0, .86f, 1451);
        var gap = recovering(tick, generation, y, rain, cover, 1);
        light.clear();
        assertEquals(recovering(tick, generation, y, rain, cover, 1).lightR, gap.lightR);
    }

    @Test void skippedFramesCannotCarryRainPastAResetOrIntoAnOpenShaft() {
        assertFresh(101, 2, 96, .63f, .86f);
        assertFresh(2, 3, 96, .63f, .86f);
        assertFresh(2, 2, 161, .63f, .86f);
        assertFresh(2, 2, 96, 0, .86f);
        assertFresh(2, 2, 96, .63f, .30f);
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
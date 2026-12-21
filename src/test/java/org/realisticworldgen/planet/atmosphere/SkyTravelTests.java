package org.realisticworldgen.planet.atmosphere;

import org.cheesefries.weather.SkyTravel;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AtmosphereSkyMapping;
import org.realisticworldgen.planet.PlanetConfig.Topology;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class SkyTravelTests {
    public static WeatherFrame window(Topology topology, int origin, int width) {
        return new WeatherFrame(1, 1, 42, origin, 0, width, 8, 8, 8, 128, topology, 0, 0, 0,
                new byte[width * 8 * WeatherFrame.CELL_BYTES], new CellRec[0], new SysRec[0], 0);
    }

    public static AtmosphereNow sample(WeatherFrame a, WeatherFrame b, double alpha) {
        return new AtmosphereNow(true, 42, 1, 1, 1, 1, 1, 1, false, a, b, alpha, 0,
                AtmosphereNow.EMPTY.camera(), AtmosphereNow.EMPTY.feet(), List.of(), List.of());
    }

    @Test void shortCorrectionsAndRepeatedPositionsDoNotSkipTransitions() {
        var travel = new SkyTravel();
        var full = window(Topology.BOUNDED, 0, 8);
        var now = sample(full, full, .5);
        assertFalse(travel.moved(now, -256, 80, 0));
        for (int x = -192; x <= 256; x += 64) assertFalse(travel.moved(now, x, 80, 0));
        assertTrue(travel.moved(now, 256, 145, 0));
        assertFalse(travel.moved(now, 256, 145, 0));
        assertTrue(travel.moved(now, 210, 145, 46));
        travel.clear();
        assertFalse(travel.moved(now, -400, 80, 0));
    }

    @Test void clampedEdgeStormCannotBuildFogWhileTheDestinationsWindowIsMissing() {
        var west = window(Topology.BOUNDED, 0, 4);
        var east = window(Topology.BOUNDED, 4, 4);
        var sky = new AtmosphereSkyMapping.Smoother();
        for (int tick = 0; tick < 60; tick++) {
            double range = tick < 30 ? 256 : 384;
            var storm = new AtmosphereSkyMapping.Input(true, .99, 1, true, 8, 1, 1, 200, 144, range);
            var packet = tick < 20 ? sample(west, west, .5) : sample(west, east, .5);
            sky.step(SkyTravel.localSky(storm, packet, 256, 0), 154, 1, 0x445566);
            assertEquals(range, sky.fogEnd());
            assertEquals(0, sky.cloudShare());
            assertEquals(0, sky.underWeight());
            assertEquals(0, sky.rain());
            assertEquals(0, sky.thunder());
        }
        var storm = new AtmosphereSkyMapping.Input(true, .99, 1, true, 8, 1, 1, 200, 144, 384);
        var local = SkyTravel.localSky(storm, sample(west, east, 1), 256, 0);
        assertSame(storm, local);
        sky.step(local);
        assertEquals(.02, sky.rain(), 1e-6);
        assertEquals(.02, sky.cloudShare(), 1e-6);
    }

    @Test void aShortDataGapUsesNormalFadingAndDoesNotEraseARealStorm() {
        var storm = new AtmosphereSkyMapping.Input(true, 1, 1, true, 8, 1, 0, 0, 144, 256);
        var west = window(Topology.BOUNDED, 0, 4);
        var sky = new AtmosphereSkyMapping.Smoother();
        for (int tick = 0; tick < 55; tick++) sky.step(storm);
        var frame = sample(west, west, 0);
        assertSame(storm, SkyTravel.localSky(storm, frame, -.125, 0));
        sky.step(SkyTravel.localSky(storm, frame, 0, 0));
        assertEquals(.98, sky.rain(), 1e-6);
        assertEquals(.98, sky.cloudShare(), 1e-6);
        var seam = window(Topology.WRAPPED, 6, 4);
        for (double x : new double[]{511, -511}) {
            assertSame(storm, SkyTravel.localSky(storm, sample(seam, seam, .5), x, 0));
        }
        var clear = AtmosphereSkyMapping.Input.clear(256);
        assertSame(clear, SkyTravel.localSky(clear, AtmosphereNow.EMPTY, 0, 0));
        assertEquals(clear, SkyTravel.localSky(storm, sample(west, west, Double.NaN), -1, 0));
        assertEquals(clear, SkyTravel.localSky(storm, AtmosphereNow.EMPTY, 0, 0));
    }

    @Test void waitForBothContributingWindowsAndDoNotConsumeTheJumpTwice() {
        var travel = new SkyTravel();
        var west = window(Topology.BOUNDED, 0, 4);
        var east = window(Topology.BOUNDED, 4, 4);
        assertFalse(travel.moved(sample(west, west, .5), -400, 70, 0));
        assertFalse(travel.moved(AtmosphereNow.EMPTY, 400, 70, 0));
        assertFalse(travel.moved(sample(west, east, .5), 400, 70, 0));
        assertFalse(travel.moved(sample(east, west, .5), 400, 70, 0));
        assertTrue(travel.moved(sample(west, east, 1), 400, 70, 0));
        assertFalse(travel.moved(sample(east, east, .5), 401, 70, 0));
        assertFalse(travel.moved(sample(west, east, 0), 512, 70, 0));
        assertTrue(travel.moved(sample(west, east, 0), -512, 70, 0));
    }

    @Test void crossingManyBlocksDuringAPacketGapIsStillOrdinaryTravel() {
        var travel = new SkyTravel();
        var full = window(Topology.BOUNDED, 0, 8);
        var now = sample(full, full, .5);
        assertFalse(travel.moved(now, -200, 70, 0));
        for (int x = -199; x < 200; x++) assertFalse(travel.moved(AtmosphereNow.EMPTY, x, 70, 0));
        assertFalse(travel.moved(now, 200, 70, 0));
    }

    @Test void aLongJumpRequestsJustOneLocalSurveyWhenCovered() {
        var travel = new SkyTravel();
        var state = new Air.State();
        var west = window(Topology.BOUNDED, 0, 4);
        var east = window(Topology.BOUNDED, 4, 4);
        state.x = -256;
        assertFalse(travel.needsSurvey(sample(west, west, 0), state));
        state.x += 64;
        assertFalse(travel.needsSurvey(sample(west, west, 0), state));
        state.x = 256;
        assertFalse(travel.needsSurvey(sample(west, east, .5), state));
        assertTrue(travel.needsSurvey(sample(east, east, .5), state));
        assertFalse(travel.needsSurvey(sample(east, east, .5), state));
    }

    @Test void onlyAnUninterruptedSubmergedJumpRefreshesBothWaterSamples() {
        var full = window(Topology.BOUNDED, 0, 8);
        var now = sample(full, full, .5);
        for (boolean fromWater : new boolean[]{false, true}) {
            for (boolean toWater : new boolean[]{false, true}) {
                var travel = new SkyTravel();
                var state = new Air.State();
                state.underwater = fromWater;
                assertFalse(travel.needsSurvey(now, state));
                state.x = 64;
                assertFalse(travel.needsSurvey(now, state));
                assertFalse(travel.waterArrival());
                state.x += 128;
                state.underwater = toWater;
                assertTrue(travel.needsSurvey(now, state));
                assertEquals(fromWater && toWater, travel.waterArrival());
                assertFalse(travel.needsSurvey(now, state));
                assertFalse(travel.waterArrival());
            }
        }
    }

    @Test void waterArrivalWaitsForCoverageAndResetsOnLevelChange() {
        var travel = new SkyTravel();
        var full = window(Topology.BOUNDED, 0, 8);
        var now = sample(full, full, .5);
        var state = new Air.State();
        state.underwater = true;
        travel.needsSurvey(now, state);
        state.z = 128;
        assertFalse(travel.needsSurvey(AtmosphereNow.EMPTY, state));
        assertFalse(travel.waterArrival());
        assertTrue(travel.needsSurvey(now, state));
        assertTrue(travel.waterArrival());
        travel.clear();
        assertFalse(travel.waterArrival());
        state.z = 0;
        assertFalse(travel.needsSurvey(now, state));
        assertFalse(travel.waterArrival());
    }

    @Test void vanillaShelterAndBedDoNotWaitForPlanetPackets() {
        var seam = window(Topology.WRAPPED, 6, 4);
        for (var now : List.of(AtmosphereNow.EMPTY, sample(seam, seam, .5))) {
            var travel = new SkyTravel();
            var state = new Air.State();
            state.underwater = true;
            state.x = 447;
            assertFalse(travel.needsShelterSurvey(now, state));
            state.x = 511;
            assertFalse(travel.needsShelterSurvey(now, state));
            // Old planet topology must not turn this vanilla teleport into a two-block swim.
            state.x = -511;
            assertTrue(travel.needsShelterSurvey(now, state));
            assertTrue(travel.waterArrival());
            assertFalse(travel.needsShelterSurvey(now, state));
            assertFalse(travel.waterArrival());
            state.underwater = false;
            state.y -= 65;
            assertTrue(travel.needsShelterSurvey(now, state));
            assertFalse(travel.waterArrival());
        }
    }

    @Test void planetShelterStillWaitsForPacketsAndHonorsTheWrap() {
        var travel = new SkyTravel();
        var state = new Air.State();
        state.localWeather = state.underwater = true;
        var seam = window(Topology.WRAPPED, 6, 4);
        var now = sample(seam, seam, .5);
        state.x = 511;
        assertFalse(travel.needsShelterSurvey(now, state));
        state.x = -511;
        assertFalse(travel.needsShelterSurvey(now, state));
        state.x = -350;
        assertFalse(travel.needsShelterSurvey(AtmosphereNow.EMPTY, state));
        assertTrue(travel.needsShelterSurvey(now, state));
        assertTrue(travel.waterArrival());
    }

    @Test void wrappedSeamDoesNotLookLikeAWorldWidthJump() {
        var travel = new SkyTravel();
        var seam = window(Topology.WRAPPED, 6, 4);
        var now = sample(seam, seam, .5);
        assertFalse(travel.moved(now, 511, 80, -510));
        assertFalse(travel.moved(now, -511, 80, 510));
        assertTrue(travel.moved(now, -350, 80, 510));
        assertFalse(travel.moved(now, -350, 80, 510));
    }
}

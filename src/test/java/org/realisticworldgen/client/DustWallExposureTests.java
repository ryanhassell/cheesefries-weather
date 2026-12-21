package org.realisticworldgen.client;

import org.cheesefries.weather.DustWallExposure;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.WeatherEventPackets;
import org.realisticworldgen.planet.WeatherEventState;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.planet.WeatherEventState.Kind.*;

class DustWallExposureTests {
    @Test void transportedDustMatchesBothRenderedEndsAcrossBiomesAndWindDirections() {
        var state = new Air.State();
        state.y = 65;
        for (double[] wind : new double[][]{{1, 0}, {0, -1}, {.6, .8}, {-.8, .6}}) {
            double dx = wind[0], dz = wind[1];
            for (int along : new int[]{-75, 0, 80, 160}) {
                for (int side = -256; side <= 256; side++) {
                    state.freezing = side % 2 == 0;
                    state.temperature = state.freezing ? -.5f : 2;
                    state.x = -321 + dx * along - dz * side;
                    state.z = 454 + dz * along + dx * side;
                    double sample = DustWallExposure.at(state, -321, 454, dx, dz, 63, .75);
                    double expected = DustWallLook.edgeDensity(2 * side / DustWallLook.WIDTH);
                    assertEquals(.75 * expected, sample, 1e-12);
                    assertEquals(sample * DustWallLook.fogShare(along),
                            StormRoar.dustStrength(null, sample, DustWallLook.fogShare(along), false), 1e-12);
                }
            }
        }
    }

    @Test void sheetsAndRidgeRemainExposedButFlyingAboveTheBillowsClearsDust() {
        var state = new Air.State();
        state.y = 202;
        assertEquals(1, DustWallExposure.at(state, 0, 0, 1, 0, 200, 1));
        assertEquals(1, DustWallExposure.crestShare(DustWallGeometry.TOP_MAX));
        assertEquals(.5, DustWallExposure.crestShare(120));
        assertEquals(0, DustWallExposure.crestShare(130));
        state.z = 256;
        // No level available to query. Outside the front even the high path should skip terrain.
        assertEquals(0, DustWallExposure.at(state, 0, 0, 1, 0, 63, 1));
    }

    @Test void sideExitReleasesTheRoarAndClearsWithinOneExistingFadeWithoutMaskingLocalEvents() {
        var state = new Air.State();
        state.y = 65;
        AirSky.forget();
        try {
            for (int tick = 0; tick <= 80; tick++) {
                publish(state);
                AirSky.tickEventFog(null, false, false, true);
            }
            assertEquals(1, AirSky.eventDust());
            state.z = 256;
            // AirSky and the sound loop read the previous sample before WindAir publishes.
            for (int tick = 1; tick <= 81; tick++) {
                assertEquals(tick == 1 ? 1 : 0, StormRoar.dustStrength(null, false));
                AirSky.tickEventFog(null, false, false, true);
                assertEquals(1 - (tick - 1) / 80., AirSky.eventDust(), 1e-12);
                publish(state);
            }
            var snow = new WeatherEventState(BLIZZARD, 1, 0, false, 25);
            var sand = new WeatherEventState(SANDSTORM, 1, 0, false, 25);
            assertEquals(1, AirSky.eventFog(snow, false, false, true).blizzard());
            assertEquals(0, AirSky.eventFog(snow, false, false, true).dust());
            assertEquals(1, AirSky.eventFog(sand, false, false, true).dust());
            state.z = 0;
            publish(state);
            assertEquals(1, StormRoar.dustStrength(null, false));
        } finally {
            AirSky.forget();
        }
    }

    @Test void swirlReleasesMustReachTheSnowThatSuppliesTheirTint() {
        for (int top : new int[]{-42, 63, 244}) {
            assertFalse(DustWallExposure.reachesSnow(top + .9, top));
            assertTrue(DustWallExposure.reachesSnow(top + 1., top));
            double limit = top + GroundParticle.GROUND_SEARCH + 1.2;
            assertTrue(DustWallExposure.reachesSnow(limit - .001, top));
            assertFalse(DustWallExposure.reachesSnow(limit + .001, top));
        }
    }

    @Test void localSnowOverridesNaturalAndCommandedDustAtTheRidge() {
        var snow = AtmosphereNow.Player.CALM.toVector();
        snow[1] = .6f;
        var player = AtmosphereNow.Player.of(snow);
        var now = new AtmosphereNow(true, 42, 1, 1, 1, 1, 1, 1, false, null, null, 0, 0,
                player, player, List.of(), List.of());
        var storm = new WeatherEventState(SANDSTORM, 1, 0, false, 25);
        for (boolean commanded : new boolean[]{false, true}) {
            var packet = new WeatherEventPackets.State("test:ridge", 300, storm, commanded);
            var event = LocalWeatherView.freshEvent(packet, 1000, "test:ridge", 1000);
            var state = new Air.State();
            state.skyOpen = true;
            state.y = 65;
            AirSky.forget();
            try {
                assertTrue(WindAir.haboobWall(state.skyOpen, event));
                assertFalse(WindAir.haboobWall(false, event));
                publish(state);
                for (int tick = 0; tick <= 80; tick++) AirSky.tickLocalEventFog(state, event);
                assertEquals(1, AirSky.eventDust());
                assertEquals(1, StormRoar.localDust(state, event));
                AtmosphereFacade.apply(state, now);
                assertTrue(state.localWeather);
                assertTrue(state.snow > 0);
                assertEquals(AtmosphereFacade.snow(now), state.snow);
                AirSky.tickLocalEventFog(state, event);
                assertEquals(0, AirSky.eventDust());
                assertEquals(0, StormRoar.localDust(state, event));
                state.snow = 0;
                SandLook.exposure(0);
                AirSky.tickLocalEventFog(state, event);
                assertEquals(0, AirSky.eventDust());
                assertEquals(0, StormRoar.localDust(state, event));
            } finally {
                AirSky.forget();
            }
        }
    }

    private static void publish(Air.State state) {
        double local = DustWallExposure.at(state, 0, 0, 1, 0, 63, 1);
        SandLook.set(new SandLook.Wall(0, 0, 0, 0, 1, 0, 63, local, 1, 1, 1), 0);
    }
}

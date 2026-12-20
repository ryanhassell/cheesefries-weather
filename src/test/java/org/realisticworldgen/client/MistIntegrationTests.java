package org.realisticworldgen.client;

import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.world.level.material.FogType;
import org.cheesefries.weather.WeatherClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;

import static org.junit.jupiter.api.Assertions.*;

class MistIntegrationTests {
    private final WeatherClient client = new WeatherClient();

    private static FogData scene() {
        var f = new FogData();
        f.color.set(.06f, .08f, .14f, .72f);
        // 26.3 EnvironmentAttributes defaults, sky capped by an example 16-chunk view.
        f.environmentalEnd = 1024;
        f.skyEnd = 256;
        f.cloudEnd = 2048;
        f.renderDistanceStart = 224;
        f.renderDistanceEnd = 256;
        return f;
    }

    @Test void firstTraceDoesNotSnapAnyDistanceToViewRange() {
        for (double trace : new double[] {.00099, .00101, .002}) {
            var f = scene();
            f.environmentalStart = 320;
            client.mist(f, 0, 0, trace, 256, 256);
            assertEquals(1024, f.environmentalEnd, .25);
            assertEquals(320, f.environmentalStart, .25);
            assertEquals(256, f.skyEnd, .25);
            assertEquals(2048, f.cloudEnd, .25);
            assertEquals(224, f.renderDistanceStart);
            assertEquals(256, f.renderDistanceEnd);
        }
    }

    @Test void mistProfilesStayContinuousAtDifferentViewDistances() {
        for (int range : new int[]{32, 64, 128, 256, 512}) {
            for (int signal = 0; signal < 4; signal++) {
                var prev = scene();
                prev.skyEnd = range;
                for (int step = 0; step <= 100; step++) {
                    double value = step / 100.0;
                    var f = scene();
                    f.skyEnd = range;
                    client.mist(f, signal == 0 ? value : 0, signal == 1 ? value : 0, signal == 2 ? value : 0,
                            signal == 3 ? range * (1 - value) : range, range);
                    assertTrue(f.environmentalEnd <= prev.environmentalEnd && f.environmentalEnd >= 48);
                    assertTrue(f.skyEnd <= prev.skyEnd && f.skyEnd > 0);
                    assertTrue(f.cloudEnd <= prev.cloudEnd && f.cloudEnd > 0);
                    assertTrue(f.environmentalEnd >= .90 * prev.environmentalEnd);
                    assertTrue(f.cloudEnd >= .82 * prev.cloudEnd);
                    prev = f;
                }
            }
        }
    }

    @Test void deckEntryAndExitThroughTheRealSmootherAndSlider() {
        var smoother = new AtmosphereSkyMapping.Smoother();
        var clear = AtmosphereSkyMapping.Input.clear(256);
        var cloud = new AtmosphereSkyMapping.Input(true, .8, 1, false, 256, 1, 0, 0, 90, 256);
        smoother.step(clear);
        FogData prev = scene();
        for (int tick = 1; tick <= 102; tick++) {
            boolean entering = tick <= 51;
            smoother.step(entering ? cloud : clear);
            var f = scene();
            var baseline = FogDensity.Snapshot.of(f);
            client.mist(f, 0, 0, smoother.cloudShare(), smoother.fogEnd(), 256);
            FogDensity.scale(f, baseline, 1, smoother.cloudShare());
            assertTrue(entering ? f.environmentalEnd <= prev.environmentalEnd : f.environmentalEnd >= prev.environmentalEnd);
            assertTrue(f.environmentalStart <= f.environmentalEnd);
            assertTrue(f.environmentalEnd >= 48);
            assertTrue(Math.abs(f.environmentalEnd / prev.environmentalEnd - 1) < .18, "terrain at " + tick);
            assertTrue(Math.abs(f.cloudEnd / prev.cloudEnd - 1) < .18, "cloud at " + tick);
            assertTrue(Math.abs(f.skyEnd / prev.skyEnd - 1) < .18, "sky at " + tick);
            if (tick == 51) assertTrue(f.environmentalEnd < 70);
            prev = f;
        }
        assertEquals(FogDensity.Snapshot.of(scene()), FogDensity.Snapshot.of(prev));
    }

    @Test @Tag("wg-followup") void increasingClearViewDistanceNeverInventsACloud() {
        var smoother = new AtmosphereSkyMapping.Smoother();
        smoother.step(AtmosphereSkyMapping.Input.clear(64));
        int hazyTicks = 0;
        for (int tick = 1; tick <= 52; tick++) {
            smoother.step(AtmosphereSkyMapping.Input.clear(512));
            var f = scene();
            client.mist(f, 0, 0, smoother.cloudShare(), smoother.fogEnd(), 512);
            if (tick == 1) {
                System.out.printf("Clear 4 to 32 chunks: cloud share %.6f, visibility %.2f, terrain end %.2f%n",
                        smoother.cloudShare(), smoother.fogEnd(), f.environmentalEnd);
            }
            if (f.environmentalEnd < 1024) hazyTicks++;
            if (tick == 52) assertEquals(FogDensity.Snapshot.of(scene()), FogDensity.Snapshot.of(f));
        }
        System.out.printf("Hazy ticks after increasing clear render distance: %d%n", hazyTicks);
        assertEquals(0, hazyTicks, "both the original and the expanded view are clear");
    }

    @Test @Tag("wg-followup") void changingViewDistancePreservesPartialCloudCoverage() {
        var smoother = new AtmosphereSkyMapping.Smoother();
        for (int range : new int[]{128, 512, 64, 256}) {
            var input = new AtmosphereSkyMapping.Input(true, .7, .5, false, range, .4, 0, 0, 90, range);
            for (int tick = 0; tick < 25; tick++) {
                smoother.step(input);
                if (range != 128 || tick >= 20) assertEquals(.4, smoother.cloudShare(), 1e-6);
            }
        }
    }

    @Test void nearCameraRestrictionDoesNotCauseUnrelatedCloudJump() {
        var f = scene();
        f.environmentalEnd = 9;
        f.environmentalStart = -8;
        client.mist(f, .0125, 0, 0, 256, 256);
        assertEquals(9, f.environmentalEnd);
        assertEquals(-8, f.environmentalStart);
        assertEquals(2048, f.cloudEnd, 2);
        assertEquals(256, f.skyEnd, 2);
    }

    @Test @Tag("wg-followup") void highSliderDoesNotHalveTheFirstMistFrame() {
        var f = scene();
        var before = FogDensity.Snapshot.of(f);
        client.mist(f, 0, 0, .002, 256, 256);
        FogDensity.scale(f, before, 2, .002);
        assertEquals(1024, f.environmentalEnd, .5);
        assertEquals(2048, f.cloudEnd, .5);
    }

    @Test void zeroSliderRestoresVanillaAndSurvivalMediaBypassMist() {
        var f = scene();
        var before = FogDensity.Snapshot.of(f);
        client.mist(f, 1, 1, 1, 0, 256);
        FogDensity.scale(f, before, 0, 1);
        assertEquals(before, FogDensity.Snapshot.of(f));
        assertTrue(AirSky.weatherFogAllowed(FogType.NONE));
        for (var type : new FogType[]{FogType.WATER, FogType.LAVA, FogType.POWDER_SNOW}) {
            assertFalse(AirSky.weatherFogAllowed(type));
        }
    }

    @Test void fullSandAndSnowStillReachTheirOwnLimits() {
        for (double sand : new double[]{0, 1}) {
            var f = scene();
            var before = FogDensity.Snapshot.of(f);
            client.mist(f, 1, 1, 1, 0, 256);
            AirSky.applyEventFog(f, 1, sand, 1 - sand);
            FogDensity.scale(f, before, 1, 1);
            assertEquals(sand == 1 ? 8 : 10, f.environmentalEnd);
            assertEquals(f.environmentalEnd, f.skyEnd);
            assertEquals(f.environmentalEnd, f.cloudEnd);
        }
    }
}

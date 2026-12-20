package org.realisticworldgen.client;

import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.world.level.material.FogType;
import org.cheesefries.weather.CloudHaze;
import org.cheesefries.weather.WeatherClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.realisticworldgen.client.clouds.HazeModel;
import org.realisticworldgen.planet.atmosphere.WeatherSampler;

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

    private static AtmosphereSkyMapping.Input fullDeck(int range) {
        return new AtmosphereSkyMapping.Input(true, .8, 1, false,
                1 / (1 / WeatherSampler.CLEAR_VISIBILITY + .1), 1, 0, 0, 90, range);
    }

    private static FogData view(int range) {
        var f = scene();
        f.skyEnd = range;
        f.renderDistanceEnd = range;
        f.renderDistanceStart = range * .875f;
        return f;
    }

    @Test void changingViewDuringDeckEntryOrExitMatchesTheFixedRangeWhiteout() {
        for (double density : new double[]{0, 1, 1.5, 2}) {
            var fixed = new AtmosphereSkyMapping.Smoother();
            var moving = new AtmosphereSkyMapping.Smoother();
            for (int tick = 1; tick <= 110; tick++) {
                int range = tick <= 32 || tick > 76 ? 384 : 32;
                fixed.step(tick <= 55 ? fullDeck(384) : AtmosphereSkyMapping.Input.clear(384));
                moving.step(tick <= 55 ? fullDeck(range) : AtmosphereSkyMapping.Input.clear(range));
                assertEquals(fixed.cloudShare(), moving.cloudShare(), 1e-8);
                assertEquals(deckWhiteout(fixed, 384, density), deckWhiteout(moving, range, density),
                        1e-6, "tick " + tick + " at " + density);
            }
        }
    }

    private double deckWhiteout(AtmosphereSkyMapping.Smoother sky, int range, double density) {
        // Plain JUnit has no mixin transformer. In this full-deck fixture the raw
        // deck end always wins the minimum, as visibility slews at the same rate.
        double end = CloudHaze.deckVisibility(sky.fogEnd(), range);
        var fog = view(range);
        var baseline = FogDensity.Snapshot.of(fog);
        client.mist(fog, 0, 0, sky.cloudShare(), end, range);
        FogDensity.scale(fog, baseline, density, sky.cloudShare());
        return HazeModel.whiteout(fog.environmentalEnd);
    }

    @Test void enteringAndLeavingADeckPreservesTheFogRampAtHighDensity() {
        for (int range : new int[]{128, 256, 512}) {
            var smoother = new AtmosphereSkyMapping.Smoother();
            var clear = AtmosphereSkyMapping.Input.clear(range);
            var deck = fullDeck(range);
            smoother.step(clear);
            for (int tick = 1; tick <= 110; tick++) {
                smoother.step(tick <= 55 ? deck : clear);
                var f = view(range);
                f.environmentalStart = 320; // Positive, spatially interpolated fog-start attribute.
                var before = FogDensity.Snapshot.of(f);
                client.mist(f, 0, 0, smoother.cloudShare(), smoother.fogEnd(), range);
                FogDensity.scale(f, before, 2, smoother.cloudShare());
                assertTrue(f.environmentalStart < f.environmentalEnd, "zero width at tick " + tick);
                assertTrue(f.environmentalStart <= 320.0 / 1024 * f.environmentalEnd + .001);
                if (tick == 110) assertEquals(before, FogDensity.Snapshot.of(f));
            }
        }
    }

    @Test void coupledDeckAndVisibilityDoNotDropTheHorizonInOneTick() {
        for (int range = 32; range <= 512; range += 16) {
            for (double scale : new double[]{.5, 1, 1.5, 2}) {
                var smoother = new AtmosphereSkyMapping.Smoother();
                var clear = AtmosphereSkyMapping.Input.clear(range);
                var deck = fullDeck(range);
                smoother.step(clear);
                double terrain = 1024, clouds = 2048, maxTerrain = 0, maxClouds = 0;
                for (int tick = 1; tick <= 110; tick++) {
                    smoother.step(tick <= 55 ? deck : clear);
                    var f = view(range);
                    var before = FogDensity.Snapshot.of(f);
                    client.mist(f, 0, 0, smoother.cloudShare(), smoother.fogEnd(), range);
                    FogDensity.scale(f, before, scale, smoother.cloudShare());
                    // Terrain stops at the nearer horizon. At two chunks the environmental
                    // end can still move hundreds of blocks away. The cloud shader reads
                    // the uncapped value for whiteout even when terrain is out of range.
                    double rawStep = Math.abs(f.environmentalEnd - terrain) / Math.max(f.environmentalEnd, terrain);
                    if (rawStep >= .18) {
                        assertTrue(Math.min(terrain, f.environmentalEnd) > range);
                        var visibilityOnly = view(range);
                        client.mist(visibilityOnly, 0, 0, 0, smoother.fogEnd(), range);
                        FogDensity.scale(visibilityOnly, before, scale, smoother.cloudShare());
                        assertEquals(visibilityOnly.environmentalEnd, f.environmentalEnd, "deck amplified the visibility step");
                    }
                    double a = Math.min(range, terrain), b = Math.min(range, f.environmentalEnd);
                    maxTerrain = Math.max(maxTerrain, Math.abs(b - a) / Math.max(a, b));
                    double change = HazeModel.whiteout(f.environmentalEnd) - HazeModel.whiteout(terrain);
                    assertTrue(Math.abs(change) < .18, "whiteout at tick " + tick);
                    maxClouds = Math.max(maxClouds, Math.abs(f.cloudEnd - clouds) / Math.max(f.cloudEnd, clouds));
                    terrain = f.environmentalEnd;
                    clouds = f.cloudEnd;
                    assertEquals(0, f.environmentalStart);
                    if (tick == 55 && scale == 1) assertEquals(1024.0 / 17, terrain, .001);
                    if (tick == 110) assertEquals(before, FogDensity.Snapshot.of(f));
                }
                String label = range + " blocks at " + scale + "x";
                assertTrue(maxTerrain < .18, label + " visible terrain " + maxTerrain);
                assertTrue(maxClouds < .18, label + " cloud " + maxClouds);
            }
        }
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

    @Test @Tag("wg-followup") void realCloudVisibilityDoesNotTurnAViewChangeIntoAWhiteout() {
        // WeatherSampler emits inCloud and visibility together, even in dry air. The previous
        // partial-deck fixture gave the smoother clear visibility, masking the coupled signal.
        double cloud = .5;
        double visibility = 1 / (1 / WeatherSampler.CLEAR_VISIBILITY + cloud / 10);
        var smoother = new AtmosphereSkyMapping.Smoother();
        var initial = new AtmosphereSkyMapping.Input(true, .7, .5, false, visibility, cloud, 0, 0, 90, 64);
        for (int i = 0; i < 55; i++) smoother.step(initial);
        for (double slider : new double[]{1, 2, .5, 0}) {
            Float first = null;
            for (int range : new int[]{64, 512, 128, 32, 256, 64}) {
                smoother.step(new AtmosphereSkyMapping.Input(true, .7, .5, false, visibility, cloud, 0, 0, 90, range));
                assertEquals(cloud, smoother.cloudShare(), 1e-6);
                assertEquals(24, smoother.fogEnd(), 1e-6);
                var f = scene();
                var baseline = FogDensity.Snapshot.of(f);
                client.mist(f, 0, 0, smoother.cloudShare(), smoother.fogEnd(), range);
                FogDensity.scale(f, baseline, slider, smoother.cloudShare());
                if (first == null) first = f.environmentalEnd;
                System.out.printf("%.1fx at %d blocks: terrain %.3f, whiteout %.6f%n", slider, range,
                        f.environmentalEnd, HazeModel.whiteout(f.environmentalEnd));
                assertEquals(HazeModel.whiteout(first), HazeModel.whiteout(f.environmentalEnd), 1e-6);
                assertEquals(first.floatValue(), f.environmentalEnd, 1e-4f);
            }
        }
    }

    @Test void saturatedVisibilityAndTheSameBankDoNotCompound() {
        var bank = scene();
        client.mist(bank, 1, 0, 0, 256, 256);
        var both = scene();
        client.mist(both, 1, 0, 0, 24, 256);
        assertEquals(FogDensity.Snapshot.of(bank), FogDensity.Snapshot.of(both));
        var deck = scene();
        client.mist(deck, 1, 0, 1, 20, 256);
        assertTrue(deck.environmentalEnd < bank.environmentalEnd);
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

    @Test void inheritedRainDoesNotUndoStormLimits() {
        for (double sand : new double[]{0, 1}) {
            var f = scene();
            f.environmentalStart = -160;
            f.environmentalEnd = 768;
            var before = FogDensity.Snapshot.of(f);
            client.mist(f, 0, 0, .5, 120, 256);
            AirSky.applyEventFog(f, 1, sand, 1 - sand);
            FogDensity.scale(f, before, 1, 1);
            assertEquals(sand == 1 ? 8 : 10, f.environmentalEnd);
            assertTrue(f.environmentalStart < f.environmentalEnd);
            assertEquals(f.environmentalEnd, f.skyEnd);
            assertEquals(f.environmentalEnd, f.cloudEnd);
        }
    }
}

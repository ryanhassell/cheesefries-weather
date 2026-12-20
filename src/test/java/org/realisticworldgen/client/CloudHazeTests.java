package org.realisticworldgen.client;

import org.cheesefries.weather.CloudHaze;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.CloudPalette;
import org.realisticworldgen.client.clouds.gpu.CloudFrameValues;

import static org.junit.jupiter.api.Assertions.*;

class CloudHazeTests {
    @Test void anArrivalAboveTheCloudCannotKeepTheHazeFromBelowIt() {
        var sky = new AtmosphereSkyMapping.Input(true, .84, 1, false, 512, 0, 0, Double.NaN, 356, 512);
        assertTrue(CloudHaze.outsideDeckHaze(sky, 252, .91));
        assertTrue(CloudHaze.outsideDeckHaze(sky, 616, .91));
        for (double base : new double[]{356, 372, 520, 615}) {
            assertFalse(CloudHaze.outsideDeckHaze(sky, base, .91));
        }
    }

    @Test void aMissingDeckStillNeedsClearWeatherToRuleOutHaze() {
        var sky = new AtmosphereSkyMapping.Input(true, .84, 1, false, 512, 0, 0, Double.NaN, 356, 512);
        assertFalse(CloudHaze.outsideDeckHaze(sky, Double.NaN, .91));
        assertTrue(CloudHaze.outsideDeckHaze(sky, Double.NaN, .2));
        assertFalse(CloudHaze.outsideDeckHaze(sky, 252, Double.NaN));
        assertFalse(CloudHaze.outsideDeckHaze(AtmosphereSkyMapping.Input.clear(512), 252, 0));
    }

    // cloud_frame.glsl cloud_haze, with the camera at Y84, a face at Y104 and sea level 63.
    private static double haze(CloudFrameValues frame, double distance) {
        double h = frame.hazeScaleHeight;
        double mean = h * (Math.exp(-21 / h) - Math.exp(-41 / h)) / 20;
        double aerial = 1 - Math.exp(-distance * mean * frame.inverseVisibility);
        return Math.round(Math.max(frame.whiteout, aerial) / frame.hazeStep) * frame.hazeStep;
    }

    @Test void aLowDeckCannotJumpMoreThanTwoHazeStepsInOneTickAtFixedLighting() {
        for (double dark : new double[]{.5, .6, .7, .75}) {
            var input = new CloudFrameValues.Inputs(6000, CloudPalette.lightRainFromSkyDarkness(dark),
                    0, 0xffffff, 256, 84, 63, 2048, 0, 0, 8, dark);
            for (double slider : new double[]{0, .5, 1, 1.5, 2}) {
                double weight = 0;
                var old = CloudFrameValues.of(input, weight);
                for (double target : new double[]{AtmosphereSkyMapping.underDeckWeight(20, 1, dark), 0}) {
                    for (int tick = 0; tick < 70 && target != weight; tick++) {
                        double step = AtmosphereSkyMapping.slew(weight, target, 1);
                        double next = CloudHaze.limit(weight, step, dark, slider);
                        assertTrue(Math.abs(target - next) < Math.abs(target - weight));
                        assertTrue(Math.abs(next - weight) <= Math.abs(step - weight));
                        var frame = CloudFrameValues.of(input, Math.min(1, slider * next));
                        for (int distance = 64; distance <= 384; distance += 8) {
                            double jump = Math.abs(haze(frame, distance) - haze(old, distance));
                            assertTrue(jump <= 2 * frame.hazeStep);
                        }
                        weight = next;
                        old = frame;
                    }
                    assertEquals(target, weight);
                }
            }
        }
    }

    @Test void intermediateDensitySettingsStillReachTheSameEndpointAndClear() {
        for (int step = 0; step <= 40; step++) {
            double slider = FogDensityOption.density(step);
            for (double dark : new double[]{.4, .49, .5, .57, .66, .7, .75}) {
                double weight = 0;
                for (double target : new double[]{AtmosphereSkyMapping.underDeckWeight(20, 1, dark), 0}) {
                    int ordinaryTicks = (int) Math.ceil(Math.abs(weight - target) / .02);
                    for (int tick = 0; tick < ordinaryTicks + 10 && weight != target; tick++) {
                        double next = AtmosphereSkyMapping.slew(weight, target, 1);
                        weight = CloudHaze.limit(weight, next, dark, slider);
                    }
                    assertEquals(target, weight, "density step " + step + ", darkness " + dark);
                }
            }
        }
    }

    @Test void unchangedAndSaturatedLengthsKeepOrdinaryWeightSteps() {
        assertEquals(.2, CloudHaze.limit(.2, .2, .5, 2));
        assertEquals(.98, CloudHaze.limit(1, .98, .5, 2));
        assertEquals(.02, CloudHaze.limit(0, .02, .7, 1));
        assertEquals(1, CloudHaze.limit(.98, 1, .7, 0));
    }
}

package org.cheesefries.weather;

import net.minecraft.client.renderer.fog.FogData;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.AtmosphereSkyMapping;
import org.realisticworldgen.client.FogDensity;
import org.realisticworldgen.client.FogDensityOption;
import org.realisticworldgen.planet.atmosphere.WeatherSampler;

import static org.junit.jupiter.api.Assertions.*;

class RainFogTests {
    // AtmosphericFogEnvironment in an exposed precipitation biome after its rain multiplier settles.
    private static FogData rain(double amount, int range) {
        var fog = new FogData();
        fog.environmentalStart = -160 * (float) amount;
        fog.environmentalEnd = 1024 - 256 * (float) amount;
        fog.renderDistanceStart = range * .875f;
        fog.renderDistanceEnd = fog.skyEnd = range;
        fog.cloudEnd = 2048;
        fog.color.set(.3f, .4f, .5f, 1);
        return fog;
    }

    // 26.3 fog.glsl linear_fog_value, evaluated before the render-distance fade.
    private static double opacity(FogData fog, double distance) {
        return Math.clamp((distance - fog.environmentalStart) / (fog.environmentalEnd - fog.environmentalStart), 0, 1);
    }

    @Test void ordinaryRainDoesNotBecomeAnExtraVeilAtTheCamera() {
        var client = new WeatherClient();
        int changed = 0;
        double worst = 0, near = 0;
        for (long seed : new long[]{243, 847, 12345, -431}) {
            for (int i = 0; i < 64; i++) {
                double texture = WeatherSampler.staticTextureMultiplier(seed, 193 * i - 6144, 97 * i - 2048, 0, 0);
                double amount = Math.min(1, texture * (1 + i % 4) * .25);
                // WeatherSampler's visibility with only liquid rain, outside all decks and fog banks.
                double visibility = 1 / (1 / WeatherSampler.CLEAR_VISIBILITY + amount / 220);
                var input = new AtmosphereSkyMapping.Input(true, 0, 0, false, visibility, 0, 0, 0, 90, 512);
                var smoother = new AtmosphereSkyMapping.Smoother();
                for (int tick = 0; tick < 55; tick++) smoother.step(input);
                var fog = rain(amount, 512);
                var before = FogDensity.Snapshot.of(fog);
                double baseline = opacity(fog, 0);
                client.mist(fog, 0, 0, 0, smoother.fogEnd(), 512);
                FogDensity.scale(fog, before, 1, 0);
                if (fog.environmentalEnd < before.end()) changed++;
                worst = Math.max(worst, Math.abs(opacity(fog, 0) - baseline));
                near = Math.max(near, opacity(fog, 2));
                assertTrue(fog.environmentalEnd <= before.end());
            }
        }
        System.out.printf("Liquid rain: %d of 256 horizons shortened, peak camera error %.6f, max fog at 2 blocks %.6f%n",
                changed, worst, near);
        assertTrue(changed > 0 && changed < 256);
        assertEquals(0, worst, 1e-6);
    }

    @Test void negativeRainStartTracksTheActualSliderEvenAtZero() throws Exception {
        var client = new WeatherClient();
        // The headless fixture has no running Minecraft instance. Change just the
        // in-memory value, bypassing the GUI and options persistence.
        var option = FogDensityOption.OPTION;
        var value = option.getClass().getDeclaredField("value");
        value.setAccessible(true);
        var saved = option.get();
        try {
            for (int step = 0; step <= 40; step++) {
                value.set(option, step);
                double scale = FogDensityOption.density();
                assertEquals(step * .05, scale, 1e-9);
                for (double rain : new double[]{.15, .5, 1}) {
                    for (double deck : new double[]{0, .5, 1}) {
                        var fog = rain(rain, 256);
                        var before = FogDensity.Snapshot.of(fog);
                        double atCamera = opacity(fog, 0);
                        double atEight = opacity(fog, 8);
                        client.mist(fog, .7, .3, deck, 120, 256);
                        FogDensity.scale(fog, before, scale, deck);
                        assertEquals(atCamera, opacity(fog, 0), 1e-6, "step " + step);
                        assertTrue(opacity(fog, 8) >= atEight - 1e-6);
                        assertTrue(fog.environmentalEnd <= before.end());
                        if (step == 0) assertEquals(before, FogDensity.Snapshot.of(fog));
                    }
                }
            }
        } finally {
            value.set(option, saved);
        }
    }

    @Test void rainWithoutMistAndShorterRestrictionsAreUntouched() {
        var client = new WeatherClient();
        var clear = rain(.8, 256);
        var before = FogDensity.Snapshot.of(clear);
        client.mist(clear, 0, 0, 0, 256, 256);
        assertEquals(before, FogDensity.Snapshot.of(clear));
        var restricted = rain(.8, 256);
        restricted.environmentalStart = -3;
        restricted.environmentalEnd = 9;
        client.mist(restricted, 1, 1, 1, 24, 256);
        assertEquals(-3, restricted.environmentalStart);
        assertEquals(9, restricted.environmentalEnd);
    }
}

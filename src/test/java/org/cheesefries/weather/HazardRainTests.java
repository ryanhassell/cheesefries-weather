package org.cheesefries.weather;

import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.AtmosphereWeatherAdapter;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;

import static org.junit.jupiter.api.Assertions.*;

class HazardRainTests {
    private final PrecipitationEdge edge = new PrecipitationEdge();
    private final WeatherRenderState state = new WeatherRenderState();
    private final Object level = new Object();
    private final Vec3 eye = new Vec3(.5, 65.62, .5);
    private final ColumnInstance near = new ColumnInstance(1, 0, 64, 68, 0, 0, 0);

    private float column(float shown, int radius, float hail, float lightning, float freezing) {
        float raw = (float) (.05 + .95 * shown);
        var sample = new AtmosphereNow.Player(raw, 0, hail, 0, 0, 0, 0, 0, 0, 0,
                lightning, freezing, 0, 0, 0, 0, 0);
        state.intensity = shown;
        edge.capture(state, level, sample);
        edge.begin(state, level);
        float vertex = shown * (1 - .5f / (radius * radius));
        assertEquals(vertex, edge.prepare(vertex, near, eye, radius, state.snowColumns));
        assertEquals(shown, state.intensity);
        return edge.prepare(vertex, near, eye, radius, state.rainColumns);
    }

    @Test void admittedLiquidSurvivesTheStockShaderInLightHazardousShowers() {
        // Quantized 0.00095, 0.0012 and 0.0014 mm/tick frames, plus the first
        // representable rain float above the double phase threshold.
        for (float raw : new float[]{.05f, .05628401f, .06863059f, .08135142f}) {
            double min = AtmosphereWeatherAdapter.PHASE_MIN;
            float shown = (float) ((raw - min) / (1 - min));
            for (int radius : new int[]{3, 10}) {
                float alpha = column(shown, radius, 0, 0, 1);
                int packed = ARGB.white(alpha) >>> 24;
                assertTrue((packed / 255f) * (233 / 255f) >= .1f);
                assertTrue(alpha <= .12f);
                assertEquals(alpha, column(shown, radius, 7, 0, 0));
                assertEquals(alpha, column(shown, radius, 0, .2f, 0));
            }
        }
    }

    @Test void noResurrectionOrChangesToOrdinaryRainAndExistingFades() {
        assertEquals(0, column(0, 3, 0, 0, 1));
        for (float shown : new float[]{.053f, .105f, .25f, .8f, 1}) {
            assertEquals(column(shown, 3, 0, 0, 0), column(shown, 3, 7, 0, .7f));
        }
        float ordinary = column(.02f, 3, 0, 0, 0);
        assertEquals(ordinary, column(.02f, 3, Float.MIN_VALUE, 1e-9f, 1e-9f));
        assertTrue(ordinary < column(.02f, 3, 0, 0, .7f));
        assertEquals(0, edge.prepare(.02f, near, eye.add(.5, 0, 0), 3, state.rainColumns));
        assertEquals(0, edge.prepare(.02f, near, eye.add(-3, 0, 0), 3, state.rainColumns));
        edge.begin(state, level);
        assertEquals(.02f, edge.prepare(.02f, near, eye, 3, state.rainColumns));
    }
}

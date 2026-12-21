package org.cheesefries.weather;

import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LightRainVisibilityTests {
    private final PrecipitationEdge edge = new PrecipitationEdge();
    private final WeatherRenderState state = new WeatherRenderState();
    private final Object level = new Object();
    private final Vec3 eye = new Vec3(.5, 64.62, .5);
    private final ColumnInstance near = new ColumnInstance(1, 0, 63, 67, 0, 0, 0);

    private float prepare(float intensity, float alpha, double wind) {
        state.intensity = intensity;
        edge.capture(state, level, wind, 0);
        edge.begin(state, level);
        return edge.prepare(alpha, near, eye, 3, state.rainColumns);
    }

    @Test void aConfirmedLightShowerSurvivesParticleShaderDiscard() {
        // Local liquid after the WG phase rescale, including a receding shower.
        // Vanilla rain.png has streaks at alpha 233. particle.fsh rejects products below .1.
        for (float raw : new float[]{.101f, .12f, .14f, .151f}) {
            float shown = (raw - .05f) / .95f;
            for (int radius : new int[]{3, 10}) {
                float vertex = shown * (1 - .5f / (radius * radius));
                state.intensity = shown;
                edge.capture(state, level, 0, 0);
                edge.begin(state, level);
                float alpha = edge.prepare(vertex, near, eye, radius, state.rainColumns);
                int packed = ARGB.white(alpha) >>> 24;
                assertTrue((packed / 255f) * (233 / 255f) >= .1f, "raw=" + raw + " packed=" + packed);
                assertEquals(shown, state.intensity);
            }
        }
    }

    @Test void onlyLightLiquidChangesAndTheCurveNeverReverses() {
        float previous = 0;
        for (int i = 0; i <= 1000; ++i) {
            float shown = i / 1000f;
            float alpha = prepare(shown, shown, 0);
            assertTrue(alpha >= shown && alpha >= previous && alpha - previous < .0041f);
            if (shown == 0 || shown >= .25f) assertEquals(shown, alpha);
            assertEquals(shown, edge.prepare(shown, near, eye, 3, state.snowColumns));
            previous = alpha;
        }
    }

    @Test void correctionFollowsTheFrameAndPreservesEdgeAndLensFades() {
        float shown = .075f;
        float alpha = prepare(shown, shown, 0);
        assertTrue(alpha > shown);
        assertEquals(alpha / 2, edge.prepare(shown, new ColumnInstance(3, 0, 63, 67, 0, 0, 0),
                eye, 3, state.rainColumns));
        assertEquals(0, prepare(shown, shown, .61 / 1.62));
        edge.begin(state, level);
        assertEquals(shown, edge.prepare(shown, near, eye, 3, state.rainColumns));
        edge.capture(state, level, 0, 0);
        edge.begin(state, new Object());
        assertEquals(shown, edge.prepare(shown, near, eye, 3, state.rainColumns));
    }
}

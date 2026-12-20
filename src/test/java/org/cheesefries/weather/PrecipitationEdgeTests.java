package org.cheesefries.weather;

import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PrecipitationEdgeTests {
    private static ColumnInstance column(int x, int z) {
        return new ColumnInstance(x, z, 70, 90, 0, 0, 0);
    }

    @Test void onlyTheUndefinedDirectionIsRemovedEvenWithAnUnloadedQuadrant() {
        var state = new WeatherRenderState();
        for (var columns : List.of(state.rainColumns, state.snowColumns)) {
            for (int x = -10; x <= 10; ++x) {
                for (int z = -10; z <= 10; ++z) {
                    if (x < 0 || z < 0) columns.add(column(x, z));
                }
            }
            var original = List.copyOf(columns);
            PrecipitationEdge.omitCenter(columns, new Vec3(.001, 80, .001));
            assertEquals(original, columns);
            Vec3 camera = new Vec3(-.001, 80, .001);
            PrecipitationEdge.omitCenter(columns, camera);
            PrecipitationEdge.omitCenter(columns, camera);
            assertEquals(319, columns.size());
            assertFalse(columns.contains(column(-1, 0)));
            assertTrue(columns.contains(column(-1, -1)));
        }
    }

    @Test void enteringAndLeavingColumnsAreTransparentAtPositiveAndNegativeChunkEdges() {
        for (int radius = 3; radius <= 10; radius++) {
            for (int seam : new int[]{-16, 0, 16}) {
                for (int sign : new int[]{-1, 1}) {
                    Vec3 camera = new Vec3(seam + sign * .001, 80, seam + sign * .001);
                    int first = sign == 1 ? seam : seam - 1;
                    int edge = first + sign * radius;
                    for (var col : List.of(column(edge, first), column(first, edge), column(edge, edge),
                            column(first - sign, first), column(first - sign, first - sign))) {
                        float alpha = PrecipitationEdge.alpha(1, col, camera, radius);
                        assertEquals(0, ARGB.white(alpha) >>> 24);
                    }
                }
            }
        }
    }

    @Test void aStationaryInteriorRetainsTheRenderersRainAndSnowIntensity() {
        Vec3 camera = new Vec3(-15.5, 80, 16.5);
        for (float alpha : new float[]{0, .08f, .5f, .8f, 1}) {
            for (int radius : new int[]{3, 10}) {
                assertEquals(alpha, PrecipitationEdge.alpha(alpha, column(-15, 16), camera, radius));
                assertEquals(alpha, PrecipitationEdge.alpha(alpha, column(-16, 17 - radius), camera, radius));
                assertEquals(alpha * .5f, PrecipitationEdge.alpha(alpha, column(-16 + radius, 16), camera, radius));
            }
        }
    }

    @Test void oppositeRowsShareTheFadeEvenDuringDiagonalTravel() {
        for (int radius : new int[]{3, 10}) {
            for (int step = 0; step <= 64; ++step) {
                double t = step / 64.0;
                Vec3 camera = new Vec3(t, 80, 1 - t);
                float sum = 0;
                for (int x : new int[]{-radius, radius}) {
                    for (int z : new int[]{-radius, radius}) {
                        sum += PrecipitationEdge.alpha(.5f, column(x, z), camera, radius);
                    }
                }
                assertEquals(.5f, sum, 1e-6);
            }
        }
    }
}

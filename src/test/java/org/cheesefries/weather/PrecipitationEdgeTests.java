package org.cheesefries.weather;

import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.biome.Biome.Precipitation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.realisticworldgen.client.RainColumnWind;
import org.realisticworldgen.fabric.AtmosphereWeatherAdapter;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PrecipitationEdgeTests {
    private final PrecipitationEdge edge = new PrecipitationEdge();

    @Test void aLiquidGridKeepsRainMotionAndLightWhenSnowBecomesDominant() {
        // Seed 1337, fixed station (6048, -6752), ten ticks apart. Liquid stays
        // above the camera entry threshold while the dominant phase changes.
        var before = new AtmosphereWeatherAdapter.Column(.157216042f, .157674551f);
        var after = new AtmosphereWeatherAdapter.Column(.157552436f, .157338217f);
        assertEquals(Precipitation.SNOW, AtmosphereWeatherAdapter.phase(before));
        assertEquals(Precipitation.RAIN, AtmosphereWeatherAdapter.phase(after));
        assertEquals(Precipitation.RAIN, PrecipitationEdge.columnPhase(AtmosphereWeatherAdapter.phase(before), true));
        assertEquals(Precipitation.RAIN, PrecipitationEdge.columnPhase(AtmosphereWeatherAdapter.phase(after), true));
        assertEquals(Precipitation.NONE, PrecipitationEdge.columnPhase(Precipitation.NONE, true));
        for (var phase : Precipitation.values()) {
            assertEquals(phase, PrecipitationEdge.columnPhase(phase, false));
        }
    }

    private static ColumnInstance column(int x, int z) {
        return new ColumnInstance(x, z, 70, 90, 0, 0, 0);
    }

    @Test void aTiltedSheetCrossingTheEyeFadesAtEveryWeatherRadius() {
        var state = new WeatherRenderState();
        var level = new Object();
        // Same paused frame, including negative coordinates and a diagonal wind.
        // Use WG's final top vertices as the oracle, independent of the grid fade.
        for (int r : new int[]{3, 3, 10, 5, 4, 6, 7, 9, 8, 3}) {
            for (double z : new double[]{0, -1}) {
                var c = new ColumnInstance(-14, (int) z, 63, 64 + r, 0, 0, 0);
                var wind = RainColumnWind.top(.75, z * .375, c.topY(), c.bottomY(), true);
                double fraction = 1.62 / (c.topY() - c.bottomY());
                var eye = new Vec3(c.x() + .5 + wind.x() * fraction, 64.62, c.z() + .5 + wind.z() * fraction);
                edge.capture(state, level, .75, z * .375);
                edge.begin(state, level);
                for (double dx : new double[]{-.001, .001, 0}) {
                    assertEquals(0, edge.prepare(.8f, c, eye.add(dx, 0, 0), r, state.rainColumns));
                }
                float x = edge.widthX(), w = edge.widthZ();
                assertEquals(.8f, edge.prepare(.8f, c, eye, r, state.snowColumns));
                assertEquals(x, edge.widthX());
                assertEquals(w, edge.widthZ());
            }
        }
    }

    @Test void windBelongsToOneExtractionInOneLevelEvenOnResume() {
        var a = new WeatherRenderState();
        var b = new WeatherRenderState();
        Object level = new Object();
        var c = column(2, 0);
        var eye = new Vec3(.5, 72, .5);
        edge.capture(a, level, .61, 0);
        edge.capture(b, level, -.61, 0);
        edge.begin(b, level);
        assertEquals(1, edge.prepare(1, c, eye, 10, b.rainColumns));
        edge.begin(a, level);
        assertEquals(0, edge.prepare(1, c, eye, 10, a.rainColumns));
        edge.begin(a, level);
        assertEquals(1, edge.prepare(1, c, eye, 10, a.rainColumns));
        edge.capture(a, level, .61, 0);
        edge.begin(a, new Object());
        assertEquals(1, edge.prepare(1, c, eye, 10, a.rainColumns));
        edge.capture(a, level, .61, 0);
        edge.capture(a, level, 0, 0);
        edge.begin(a, level);
        assertEquals(1, edge.prepare(1, c, eye, 10, a.rainColumns));
    }

    @Test void falloffIsContinuousAndStopsOutsideTheTiltedColumn() {
        var state = new WeatherRenderState();
        var level = new Object();
        var c = column(2, 0);
        edge.capture(state, level, .61, 0);
        edge.begin(state, level);
        float previous = 0;
        for (int i = 0; i <= 100; i++) {
            var eye = new Vec3(.5, 72, .5 + i * .01);
            float alpha = edge.prepare(.8f, c, eye, 10, state.rainColumns);
            assertTrue(alpha >= previous && alpha - previous < .025f);
            if (i == 75) assertEquals(.4f, alpha);
            previous = alpha;
        }
        assertEquals(.8f, previous);
        var clipped = new ColumnInstance(2, 0, 70, 72, 0, 0, 0);
        assertEquals(.8f, edge.prepare(.8f, clipped, new Vec3(.5, 73, .5), 10, state.rainColumns));
    }

    @Test void rendererPreparesEachColumnBeforeReadingBothWidths() throws Exception {
        var renderer = new ClassNode();
        try (var in = WeatherEffectRenderer.class.getResourceAsStream("WeatherEffectRenderer.class")) {
            assertNotNull(in);
            new ClassReader(in).accept(renderer, ClassReader.SKIP_DEBUG);
        }
        var method = renderer.methods.stream().filter(m -> m.name.equals("prepareInstances")).findFirst().orElseThrow();
        var order = new ArrayList<String>();
        for (var instruction : method.instructions) {
            if (instruction instanceof MethodInsnNode call && call.owner.equals("net/minecraft/util/ARGB")
                    && call.name.equals("white")) order.add("alpha");
            if (instruction instanceof FieldInsnNode field && field.name.startsWith("columnSize")) order.add(field.name);
        }
        assertEquals(List.of("alpha", "columnSizeX", "columnSizeZ"), order);
    }

    @Test void nearbyQuadsDoNotSnapThroughFortyFiveDegreesAtBlockBoundaries() {
        for (int seam : new int[]{-16, 0, 16}) {
            for (boolean diagonal : new boolean[]{false, true}) {
                var col = column(seam, seam + 1);
                edge.prepare(1, col, new Vec3(seam - .001, 80, seam + (diagonal ? -.001 : .5)), 3);
                float x = edge.widthX(), z = edge.widthZ();
                edge.prepare(1, col, new Vec3(seam + .001, 80, seam + (diagonal ? .001 : .5)), 3);
                assertTrue(Math.hypot(edge.widthX() - x, edge.widthZ() - z) * .5 < .001);
                assertEquals(1, Math.hypot(edge.widthX(), edge.widthZ()), 1e-6);
            }
        }
    }

    @Test void centeredCameraPreservesVanillaWindingAndClearsThePreviousColumn() {
        Vec3 camera = new Vec3(.5, 80, .5);
        edge.prepare(1, column(3, 4), camera, 10);
        assertEquals(-.8f, edge.widthX());
        assertEquals(.6f, edge.widthZ());
        assertEquals(0, edge.prepare(1, column(0, 0), camera, 10));
        assertEquals(0, edge.widthX());
        assertEquals(0, edge.widthZ());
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

    @Test void staleRowsCannotAliasOrOverrunTheFallbackDirectionTable() {
        var state = new WeatherRenderState();
        for (var columns : List.of(state.rainColumns, state.snowColumns)) {
            for (int base : new int[]{-1048576, -16, 0, 1048576}) {
                var camera = new Vec3(base + .1, 80, base + .9);
                var first = column(base - 16, base - 16);
                var last = column(base + 15, base + 15);
                columns.addAll(List.of(first, column(base + 16, base), column(base - 17, base),
                        column(base, base), column(base, base + 16), column(base, base - 17), last));
                PrecipitationEdge.omitCenter(columns, camera);
                assertEquals(List.of(first, last), columns);
                PrecipitationEdge.omitCenter(columns, camera.add(0, 0, -2097152));
                assertTrue(columns.isEmpty());
            }
        }
    }

    @Test void enteringAndLeavingColumnsAreTransparentAtPositiveAndNegativeChunkEdges() {
        for (int radius = 3; radius <= 10; radius++) {
            for (int seam : new int[]{-16, 0, 16}) {
                for (int sign : new int[]{-1, 1}) {
                    Vec3 camera = new Vec3(seam + sign * .001, 80, seam + sign * .001);
                    int first = sign == 1 ? seam : seam - 1;
                    int outer = first + sign * radius;
                    for (var col : List.of(column(outer, first), column(first, outer), column(outer, outer),
                            column(first - sign, first), column(first - sign, first - sign))) {
                        float alpha = edge.prepare(1, col, camera, radius);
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
                assertEquals(alpha, edge.prepare(alpha, column(-15, 16), camera, radius));
                assertEquals(alpha, edge.prepare(alpha, column(-16, 17 - radius), camera, radius));
                assertEquals(alpha * .5f, edge.prepare(alpha, column(-16 + radius, 16), camera, radius));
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
                        sum += edge.prepare(.5f, column(x, z), camera, radius);
                    }
                }
                assertEquals(.5f, sum, 1e-6);
            }
        }
    }
}

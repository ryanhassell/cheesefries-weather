package org.cheesefries.weather;

import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PrecipitationEdgeTests {
    private final PrecipitationEdge edge = new PrecipitationEdge();

    private static ColumnInstance column(int x, int z) {
        return new ColumnInstance(x, z, 70, 90, 0, 0, 0);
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

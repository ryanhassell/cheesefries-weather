package org.cheesefries.weather;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.*;
import org.realisticworldgen.client.clouds.map.CloudMap;
import org.realisticworldgen.client.clouds.map.MapLevels;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SummitClearanceTests {
    private static class Sky implements CloudSource {
        public boolean ready() { return true; }
        public long sourceId() { return 1; }
        public double tick() { return 100; }
        public void layers(double x, double z, double y, LayerStack s) { s.clear(y); }
        public void cells(double x, double z, double r, List<CloudCell> cells) {}
        public void steeringWind(double x, double z, int group, double[] wind) {}
        public float rainIntensity(double x, double z) { return 0; }
    }

    private static SceneSnapshot scene(GroundSnapshot g, double offset) {
        var d = new SceneSnapshot.Drift(offset, offset);
        var v = new SceneSnapshot.View(360, 705, 360, 100, 6000, 512, 512, d, d, d);
        return SceneSnapshot.capture(new Sky(), v, List.of(), g, List.of());
    }

    @Test void highCloudAloneClearsTheHighestFreeBlockBetweenNodes() {
        var g = new GroundSnapshot.Cache().capture((i, j) -> i == 22 && j == 22 ? 704 : 63, 360, 360, 4);
        var s = new LayerStack().clear(63);
        s.highCover = .8f;
        s.highBaseY = 400;
        s.highTopY = 435;
        CloudRelief.support(g, 384, 384, s);
        assertEquals(764, s.highBaseY);
        assertTrue(s.highTopY >= 784);
        assertEquals(.8f, s.highCover);
        assertEquals(0, s.lowCover);
        assertEquals(0, s.midCover);
    }

    @Test void detachedDeckClearsChunkCornersAtEveryMapLevelAndDriftPhase() {
        var helper = new SummitClearance();
        var key = new SkyTileGrid.TileKey(0, 0, 0);
        var cache = new GroundSnapshot.Cache();
        var peak = cache.capture((i, j) -> i == 22 && j == 22 ? 704 : 63, 360, 360, 5);
        long reads = cache.reads();
        int w = MapLevels.word(true, true, 32, 48, 123);
        for (int n = 0; n < 16; n++) {
            double drift = .3 + n * 4;
            helper.prepare(scene(peak, drift), key);
            for (int level = 0; level < CloudMap.LEVELS; level++) {
                int size = CloudMap.tileCells(level);
                int[] words = new int[size * size];
                Arrays.fill(words, w);
                helper.adjust(key, words);
                for (double x : new double[]{352.1, 360.1, 367.9}) {
                    for (double z : new double[]{352.1, 360.1, 367.9}) {
                        int col = (int) ((x - drift) / CloudMap.cellSize(level));
                        int row = (int) ((z - drift) / CloudMap.cellSize(level));
                        int changed = words[row * size + col];
                        assertTrue(CloudMap.toY(MapLevels.base(changed)) > 720);
                        assertTrue(MapLevels.top(changed) > MapLevels.base(changed));
                        assertEquals(123, MapLevels.stamp(changed));
                        assertTrue(MapLevels.isScud(changed));
                    }
                }
                assertEquals(w, words[0]);
            }
        }
        assertEquals(reads, cache.reads());
    }

    @Test void heldTileClearsTheWindPathWithoutLiftingTheOppositeSide() {
        var peak = new GroundSnapshot.Cache().capture((i, j) -> i == 22 && j == 22 ? 585 : 63, 360, 360, 5);
        var wind = new Sky() {
            public void steeringWind(double x, double z, int group, double[] out) { out[0] = 2.25; }
        };
        var s = SceneSnapshot.capture(wind, scene(peak, 0).view(), List.of(), peak, List.of());
        var key = new SkyTileGrid.TileKey(0, 0, 0);
        var helper = new SummitClearance();
        helper.prepare(s, key);
        int[] words = new int[4096];
        int w = MapLevels.word(true, false, 36, 42, 0);
        Arrays.fill(words, w);
        helper.adjust(key, words);
        for (int tick = 0; tick <= 60; tick++) {
            int col = (int) ((360 - tick * 2.25) / 12);
            assertTrue(CloudMap.toY(MapLevels.base(words[30 * 64 + col])) > 600);
        }
        assertEquals(w, words[30 * 64 + 42]);
    }

    @Test void noNewCoverOrCarryAcrossTilesAndEmptyTerrain() {
        var helper = new SummitClearance();
        var a = new SkyTileGrid.TileKey(0, 0, 0);
        var b = new SkyTileGrid.TileKey(1, 0, 0);
        int[] words = new int[4096];
        var cache = new GroundSnapshot.Cache();
        helper.prepare(scene(cache.capture((i, j) -> 585, 360, 360, 4), 0), a);
        helper.adjust(a, words);
        assertArrayEquals(new int[4096], words);
        int w = MapLevels.word(true, false, 36, 42, 0);
        Arrays.fill(words, w);
        int[] reference = words.clone();
        helper.adjust(b, words);
        assertArrayEquals(reference, words);
        helper.prepare(scene(GroundSnapshot.EMPTY, 0), a);
        helper.adjust(a, words);
        assertArrayEquals(reference, words);
        helper.prepare(scene(new GroundSnapshot.Cache().capture((i, j) -> 63, 360, 360, 4), 0), a);
        helper.adjust(a, words);
        assertArrayEquals(reference, words);
    }
}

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

    @Test void lateTerrainKeepsTheOvercastDeckJoinedAcrossSlopes() {
        var key = new SkyTileGrid.TileKey(0, 0, 0);
        var helper = new SummitClearance();
        var cache = new GroundSnapshot.Cache(2200);
        var terrain = cache.capture((x, z) -> Math.max(63, 320 - 12 * Math.max(Math.abs(x - 22), Math.abs(z - 22))),
                360, 360, 20);
        long reads = cache.reads();
        helper.prepare(scene(terrain, 0), key);
        for (int level = 0; level <= 1; level++) {
            int n = CloudMap.tileCells(level);
            int[] words = new int[n * n];
            Arrays.fill(words, MapLevels.word(true, true, 38, 50, 57));
            helper.adjust(key, words);
            int center = (int) (360 / CloudMap.cellSize(level));
            assertTrue(CloudMap.toY(MapLevels.base(words[center * n + center])) > 350);
            for (int i = 0; i < words.length; i++) {
                int w = words[i];
                assertTrue(MapLevels.isScud(w));
                assertEquals(57, MapLevels.stamp(w));
                assertTrue(MapLevels.top(w) - MapLevels.base(w) <= 24);
                if (i % n > 0) assertJoined(w, words[i - 1]);
                if (i >= n) assertJoined(w, words[i - n]);
            }
        }
        assertEquals(reads, cache.reads());
    }

    private static void assertJoined(int a, int b) {
        int top = Math.min(MapLevels.top(a), MapLevels.top(b));
        int base = Math.max(MapLevels.base(a), MapLevels.base(b));
        assertTrue(top > base, () -> "disconnected at " + base + " above " + top);
    }

    @Test void aLiftDoesNotBridgeClearAirSeparateSlabsOrRowEnds() {
        var key = new SkyTileGrid.TileKey(0, 0, 0);
        var helper = new SummitClearance();
        var g = new GroundSnapshot.Cache().capture((x, z) -> 220, 8, 360, 5);
        helper.prepare(scene(g, 0), key);
        int n = CloudMap.tileCells(0), p = 30 * n;
        int[] words = new int[n * n];
        int low = MapLevels.word(true, false, 38, 48, 1);
        int high = MapLevels.word(true, true, 50, 54, 2);
        words[p] = high;
        words[p - 1] = high; // opposite edge of the previous row
        words[p + 11] = high; // separate slabs at the slope
        words[p + 12] = low;
        words[p + n] = MapLevels.word(false, false, 0, 0, 3);
        int[] alone = words.clone();
        alone[p + 11] = 0;
        helper.adjust(key, alone);
        helper.adjust(key, words);
        assertTrue(MapLevels.base(words[p]) > MapLevels.base(high));
        assertEquals(high, words[p - 1]);
        assertTrue(MapLevels.base(words[p + 11]) > MapLevels.top(alone[p + 12]));
        assertEquals(alone[p + 12], words[p + 12]);
        assertEquals(MapLevels.word(false, false, 0, 0, 3), words[p + n]);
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

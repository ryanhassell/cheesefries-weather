package org.cheesefries.weather;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.*;
import org.realisticworldgen.client.clouds.map.*;
import org.realisticworldgen.client.clouds.style.b.PuffyShapes;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SummitSeamTests {
    private static final CloudSource SKY = new CloudSource() {
        public boolean ready() { return true; }
        public long sourceId() { return 1; }
        public double tick() { return 160; }
        public void layers(double x, double z, double y, LayerStack s) { s.clear(y); }
        public void cells(double x, double z, double r, List<CloudCell> cells) {}
        public void steeringWind(double x, double z, int group, double[] wind) {}
        public float rainIntensity(double x, double z) { return 0; }
    };

    private static final MapRules.Target OVERCAST = (group, level, x, z, out) -> {
        out.cover = 1;
        out.baseY = 148;
        out.topY = 200;
        return true;
    };

    @Test void expiringTheLastChunkOnlyDirtiesADeckThatActuallyMoved() {
        var key = new SkyTileGrid.TileKey(0, 0, 0);
        var map = new CloudMap(1, 0, 0);
        map.recentre(0, 360, 360);
        MapRules.pass(map, 0, 0, 0, 0, 100, OVERCAST);
        int missing = GroundSnapshot.ChunkHeights.MISSING;
        for (int peak : new int[]{66, 320}) {
            var cache = new GroundSnapshot.Cache(169);
            var ground = cache.capture((x, z) -> x == 22 && z == 22 ? peak : missing, 360, 360, 6);
            var unloaded = cache.capture((x, z) -> missing, 360, 360, 6);
            var loaded = partialScene(ground, 100);
            var held = partialScene(unloaded, 160);
            var expired = partialScene(unloaded, 500);
            for (boolean puffy : new boolean[]{false, true}) for (int level = 0; level <= 1; level++) {
                var helper = new SummitClearance();
                int[] before = map.copyTile(0, level, 0, 0).wordsCopy();
                helper.prepare(loaded, key);
                int[] after = helper.adjust(key, before.clone(), map, puffy);
                boolean raised = peak == 320;
                assertEquals(raised, !java.util.Arrays.equals(before, after));
                assertFalse(helper.changed(held, key, map));
                assertEquals(raised, helper.changed(expired, key, map), "puffy=" + puffy + ", level=" + level);
            }
        }
    }

    private static SceneSnapshot partialScene(GroundSnapshot ground, long tick) {
        var view = new SceneSnapshot.View(360, 175, 360, tick, 6000, 512, 512, null, null, null);
        return SceneSnapshot.capture(SKY, view, List.of(), ground, List.of());
    }

    @Test void lateTerrainAcrossEitherAxisJoinsEvenWhenLowerTileBuildsFirst() {
        var map = new CloudMap(1, 0, 0);
        for (boolean alongX : new boolean[]{true, false}) {
            map.clear();
            map.recentre(0, 0, 0);
            int tx = alongX ? -1 : 0, tz = alongX ? 0 : -1;
            var low = new SkyTileGrid.TileKey(0, 0, 0);
            var high = new SkyTileGrid.TileKey(0, tx, tz);
            var cache = new GroundSnapshot.Cache(2200);
            int cx = alongX ? -7 : 22, cz = alongX ? 22 : -7;
            var ground = cache.capture((x, z) -> Math.max(63, 320 - 12 * Math.max(Math.abs(x - cx), Math.abs(z - cz))),
                    cx * 16 + 8, cz * 16 + 8, 20);
            long reads = cache.reads();
            var view = new SceneSnapshot.View(0, 320, 0, 160, 6000, 1024, 1024, null, null, null);
            var scene = SceneSnapshot.capture(SKY, view, List.of(low, high), ground, List.of());
            var helper = new SummitClearance();
            MapRules.pass(map, 0, 0, 0, 0, 100, OVERCAST);
            helper.prepare(scene, low);
            int[] isolated = helper.adjust(low, map.copyTile(0, 0, 0, 0).wordsCopy(), map);
            assertFalse(helper.changed(scene, low, map));
            MapRules.pass(map, 0, 0, tx, tz, 100, OVERCAST);
            assertTrue(helper.changed(scene, low, map), "new neighbour must invalidate the old rim");
            long fingerprint = map.fingerprint();
            for (int level = 0; level <= 1; level++) {
                int n = CloudMap.tileCells(level);
                int offset = (int) (360 / CloudMap.cellSize(level));
                int a = alongX ? offset * n : offset;
                int b = a + (n - 1) * (alongX ? 1 : n);
                helper.prepare(scene, low);
                int[] lower = helper.adjust(low, map.copyTile(0, level, 0, 0).wordsCopy(), map);
                assertFalse(helper.changed(scene, low, map));
                helper.prepare(scene, high);
                int[] upper = helper.adjust(high, map.copyTile(0, level, tx, tz).wordsCopy(), map);
                assertTrue(MapLevels.top(lower[a]) > MapLevels.base(upper[b]));
                if (level == 0) {
                    assertEquals(MapLevels.base(isolated[a]), MapLevels.base(lower[a]));
                    assertTrue(MapLevels.top(isolated[a]) < MapLevels.top(lower[a]));
                }
                helper.prepare(scene, low);
                assertArrayEquals(lower, helper.adjust(low, map.copyTile(0, level, 0, 0).wordsCopy(), map));
            }
            assertEquals(fingerprint, map.fingerprint());
            assertEquals(reads, cache.reads());
        }
    }

    @Test void fineEdgeCoversTheCoarseParentAcrossNegativeCoordinatesAndReload() {
        var map = new CloudMap(1, 0, 0);
        map.recentre(0, 320, 360);
        MapRules.passTiles(map, 0, 100, OVERCAST,
                List.of(new MapTile(0, 0, -1, 0), new MapTile(0, 0, 0, 0)));
        var low = new SkyTileGrid.TileKey(0, 0, 0);
        var high = new SkyTileGrid.TileKey(0, -1, 0);
        var cache = new GroundSnapshot.Cache(4500);
        var ground = cache.capture((x, z) -> Math.max(63, 585 - 40 * Math.max(Math.abs(x + 7), Math.abs(z - 22))),
                320, 360, 32);
        long reads = cache.reads(), fp = map.fingerprint();
        var view = new SceneSnapshot.View(320, 525, 360, 160, 6000, 1024, 1024, null, null, null);
        var scene = SceneSnapshot.capture(SKY, view, List.of(low, high), ground, List.of());
        var helper = new SummitClearance();
        helper.prepare(scene, low);
        int[] lower = helper.adjust(low, map.copyTile(0, 1, 0, 0).wordsCopy(), map, true);
        assertFalse(helper.changed(scene, low, map));
        helper.prepare(scene, high);
        int[] upper = helper.adjust(high, map.copyTile(0, 2, -1, 0).wordsCopy(), map, true);
        int fine = CloudMap.tileCells(1), coarse = CloudMap.tileCells(2);
        for (int z = 336; z < 432; z += 24) {
            int a = lower[z / 24 * fine];
            int b = upper[z / 48 * coarse + coarse - 1];
            assertTrue(MapLevels.top(a) > MapLevels.base(b), "open mixed seam at z=" + z);
            assertTrue(MapLevels.top(a) - MapLevels.base(a) <= 48);
            assertPillowsMeet(a, b, z);
        }
        // At close range both sides use the fine grid. Drop only the extra
        // overlap, and restore it when the coarse neighbour is possible again.
        var nearView = new SceneSnapshot.View(80, 525, 360, 220, 6000, 1024, 1024, null, null, null);
        var near = SceneSnapshot.capture(SKY, nearView, List.of(low, high), ground, List.of());
        assertTrue(helper.changed(near, low, map));
        int[] close = helper.adjust(low, map.copyTile(0, 1, 0, 0).wordsCopy(), map, true);
        assertFalse(helper.changed(near, low, map));
        assertTrue(MapLevels.top(close[15 * fine]) < MapLevels.top(lower[15 * fine]));
        assertEquals(MapLevels.base(close[15 * fine]), MapLevels.base(lower[15 * fine]));
        assertTrue(helper.changed(scene, low, map));
        assertArrayEquals(lower, helper.adjust(low, map.copyTile(0, 1, 0, 0).wordsCopy(), map, true));

        var empty = SceneSnapshot.capture(SKY, view, List.of(low, high), GroundSnapshot.EMPTY, List.of());
        assertTrue(helper.changed(empty, low, map));
        assertArrayEquals(map.copyTile(0, 1, 0, 0).wordsCopy(),
                helper.adjust(low, map.copyTile(0, 1, 0, 0).wordsCopy(), map, true));
        assertTrue(helper.changed(scene, low, map));
        assertArrayEquals(lower, helper.adjust(low, map.copyTile(0, 1, 0, 0).wordsCopy(), map, true));
        assertEquals(fp, map.fingerprint());
        assertEquals(reads, cache.reads());
    }

    // Test the rendered relief too. Overlapping nominal heights alone can leave
    // an open strip between the two grids after B shapes the top and underside.
    private static void assertPillowsMeet(int fine, int coarse, int z) {
        var east = PuffyShapes.deck(DeckField.of(CloudMap.toY(MapLevels.base(fine)),
                CloudMap.toY(MapLevels.top(fine)), true, 0), 0, 24, 0, 768);
        var west = PuffyShapes.deck(DeckField.of(CloudMap.toY(MapLevels.base(coarse)),
                CloudMap.toY(MapLevels.top(coarse)), true, 0), -48, 0, 0, 768);
        for (int row = z; row < z + 24; row += 4) {
            int top = 0, bottom = 800;
            for (int y = 0; y < 800; y += 4)
                if (east.sdf(2, y + 2, row + 2) > 0) top = y + 4;
            for (int y = 0; y < 800; y += 8)
                if (west.sdf(-4, y + 4, row / 8 * 8 + 4) > 0) { bottom = y; break; }
            assertTrue(top >= bottom, "gap at z=" + row + " between " + top + " and " + bottom);
        }
    }
}

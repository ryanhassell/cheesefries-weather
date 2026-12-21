package org.cheesefries.weather;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.*;
import org.realisticworldgen.client.clouds.map.*;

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
}

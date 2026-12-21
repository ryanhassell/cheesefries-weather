package org.cheesefries.weather;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.*;
import org.realisticworldgen.client.clouds.map.CloudMap;
import org.realisticworldgen.client.clouds.map.MapLevels;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SummitRetentionTests {
    private static final SkyTileGrid.TileKey TILE = new SkyTileGrid.TileKey(0, 0, 0);
    private static final int MISSING = GroundSnapshot.ChunkHeights.MISSING;
    private static final int FLAT = MapLevels.word(true, false, 38, 50, 0);

    private record Sky(long sourceId, double tick) implements CloudSource {
        public boolean ready() { return true; }
        public void layers(double x, double z, double y, LayerStack s) { s.clear(y); }
        public void cells(double x, double z, double r, List<CloudCell> cells) {}
        public void steeringWind(double x, double z, int group, double[] wind) {}
        public float rainIntensity(double x, double z) { return 0; }
    }

    private static GroundSnapshot peak(int y) {
        return new GroundSnapshot.Cache().capture((x, z) -> x == 22 && z == 22 ? y : 63, 360, 360, 4);
    }

    private static int under(SummitClearance helper, long source, long tick, GroundSnapshot ground) {
        var view = new SceneSnapshot.View(360, 320, 360, tick, 6000, 1024, 1024, null, null, null);
        var scene = SceneSnapshot.capture(new Sky(source, tick), view, List.of(TILE), ground, List.of());
        int n = CloudMap.tileCells(0);
        int[] words = new int[n * n];
        Arrays.fill(words, FLAT);
        helper.prepare(scene, TILE);
        helper.adjust(TILE, words);
        return MapLevels.base(words[30 * n + 30]);
    }

    @Test void partialUnloadHoldsOneRebuildThenExpiresWithoutRefreshingItself() {
        var helper = new SummitClearance();
        var lost = peak(MISSING);
        int first = under(helper, 1, 100, peak(320));
        assertTrue(first > MapLevels.base(FLAT));
        for (int i = 0; i < 5; i++) assertEquals(first, under(helper, 1, 160, lost));
        int last = first;
        for (int tick = 220; tick <= 400; tick += 60) {
            int y = under(helper, 1, tick, lost);
            assertTrue(y < last);
            last = y;
        }
        assertEquals(MapLevels.base(FLAT), last);
        assertEquals(first, under(helper, 1, 401, peak(320)));
    }

    @Test void newDimensionEmptyCaptureClockRollbackAndRealEditsInvalidateTheOldPeak() {
        var helper = new SummitClearance();
        var lost = peak(MISSING);
        var ridge = peak(320);
        int flat = MapLevels.base(FLAT);
        under(helper, 1, 100, ridge);
        assertEquals(flat, under(helper, 2, 101, lost));
        under(helper, 2, 102, ridge);
        assertEquals(flat, under(helper, 2, 103, GroundSnapshot.EMPTY));
        assertEquals(flat, under(helper, 2, 104, lost));
        under(helper, 2, 105, ridge);
        assertEquals(flat, under(helper, 2, 99, lost));
        under(helper, 2, 106, ridge);
        assertEquals(flat, under(helper, 2, 107, peak(63)));
        assertEquals(flat, under(helper, 2, 108, lost));
    }

    @Test void unloadingDoesNotEraseSurvivingTerrainOrCarryOverADisjointWindow() {
        var helper = new SummitClearance();
        var cache = new GroundSnapshot.Cache();
        var both = cache.capture((x, z) -> x == 22 ? 320 : 240, 360, 360, 4);
        var partial = cache.capture((x, z) -> x == 22 ? MISSING : 240, 360, 360, 4);
        long reads = cache.reads();
        int actual = under(new SummitClearance(), 1, 100, partial);
        int first = under(helper, 1, 100, both);
        assertTrue(first > actual);
        assertEquals(first, under(helper, 1, 160, partial));
        assertEquals((first + actual) / 2.0, under(helper, 1, 280, partial), 1);
        assertEquals(actual, under(helper, 1, 400, partial));
        assertEquals(reads, cache.reads());
        under(helper, 1, 420, both);
        under(helper, 1, 421, cache.capture((x, z) -> 63, 360 + 65 * 16, 360, 4));
        assertEquals(actual, under(helper, 1, 422, partial));
    }
}

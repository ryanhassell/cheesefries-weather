package org.cheesefries.weather;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.*;
import org.realisticworldgen.client.clouds.map.CloudMap;
import org.realisticworldgen.client.clouds.map.MapLevels;
import org.realisticworldgen.client.clouds.map.MapRules;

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

    @Test void losingTheLastChunkKeepsTheSameFadeAsLosingJustThePeak() {
        var cache = new GroundSnapshot.Cache();
        var helper = new SummitClearance();
        var control = new SummitClearance();
        var ridge = peak(320);
        int first = under(helper, 1, 100, ridge);
        assertEquals(first, under(control, 1, 100, ridge));
        var partial = peak(MISSING);
        var lost = cache.capture((x, z) -> MISSING, 377, 360, 4);
        assertEquals(0, lost.knownChunks());
        assertEquals(9, lost.side());
        long reads = cache.reads();
        for (int tick : new int[]{160, 160, 220, 280, 340, 400}) {
            int expected = under(control, 1, tick, partial);
            assertEquals(expected, under(helper, 1, tick, lost), "tick " + tick);
            if (tick == 160) assertEquals(first, expected);
            if (tick == 400) assertEquals(MapLevels.base(FLAT), expected);
        }
        assertEquals(reads, cache.reads());
        assertEquals(first, under(helper, 1, 401, ridge));
    }

    @Test void missingWindowCannotCarryADeckToAnotherLocationOrLevel() {
        var cache = new GroundSnapshot.Cache();
        var helper = new SummitClearance();
        var lost = cache.capture((x, z) -> MISSING, 360, 360, 4);
        var away = cache.capture((x, z) -> MISSING, 1140, 360, 4);
        int flat = MapLevels.base(FLAT);
        assertEquals(flat, under(helper, 1, 99, lost));
        int first = under(helper, 1, 100, peak(320));
        assertEquals(first, under(helper, 1, 101, lost));
        assertEquals(flat, under(helper, 1, 102, away));
        assertEquals(flat, under(helper, 1, 103, lost));
        under(helper, 1, 104, peak(320));
        assertEquals(flat, under(helper, 2, 105, lost));
        under(helper, 2, 106, peak(320));
        assertEquals(flat, under(helper, 2, 105, lost));
        under(helper, 2, 107, peak(320));
        assertEquals(flat, under(helper, 2, 108, GroundSnapshot.EMPTY));
        assertEquals(flat, under(helper, 2, 109, lost));
        under(helper, 2, 110, peak(320));
        assertEquals(first, under(helper, 2, 111, lost));
        assertEquals(flat, under(helper, 2, 112, peak(63)));
        assertEquals(flat, under(helper, 2, 113, lost));
    }

    @Test void settledMapOnlyNeedsARebuildWhenTheHeldRidgeActuallyFades() {
        var map = new CloudMap(1, 0, 0);
        map.recentre(0, 360, 360);
        MapRules.pass(map, 0, 0, 0, 0, 100, (group, level, x, z, out) -> {
            out.cover = 1;
            out.baseY = 148;
            out.topY = 200;
            return true;
        });
        long fingerprint = map.fingerprint();
        var helper = new SummitClearance();
        var lost = new GroundSnapshot.Cache().capture((x, z) -> MISSING, 360, 360, 4);
        for (int tick : new int[]{100, 160, 220, 280, 340, 400, 460}) {
            var view = new SceneSnapshot.View(360, 338, 360, tick, 6000, 1024, 1024, null, null, null);
            var scene = SceneSnapshot.capture(new Sky(1, tick), view, List.of(TILE),
                    tick == 100 ? peak(320) : lost, List.of());
            boolean dirty = helper.changed(scene, TILE, map);
            assertEquals(tick != 160 && tick != 460, dirty, "tick " + tick);
            if (dirty) helper.adjust(TILE, map.copyTile(0, 0, 0, 0).wordsCopy(), map);
            assertFalse(helper.changed(scene, TILE, map));
        }
        assertEquals(fingerprint, map.fingerprint());
    }

    @Test void tallRidgesDescendAtMostOneBlockPerTickAfterTheInitialHold() {
        var cache = new GroundSnapshot.Cache();
        var outage = cache.capture((x, z) -> MISSING, 360, 360, 4);
        for (int y : new int[]{448, 640, 704}) {
            for (var gap : List.of(outage, peak(MISSING))) {
                var helper = new SummitClearance();
                int last = under(helper, 1, 100, peak(y));
                assertEquals(last, under(helper, 1, 160, gap));
                for (int tick = 220; tick <= 820; tick += 60) {
                    int next = under(helper, 1, tick, gap);
                    assertTrue(next <= last);
                    assertTrue((last - next) * 4 <= 60, "Y " + y + " at tick " + tick);
                    assertEquals(next, under(helper, 1, tick, gap));
                    last = next;
                }
                assertEquals(MapLevels.base(FLAT), last);
                assertTrue(under(helper, 1, 821, peak(y)) * 4 >= y);
            }
        }
    }

    @Test void oldExpiryStillKeepsSomeReliefButActualHeightsAndTravelTakePriority() {
        var helper = new SummitClearance();
        var cache = new GroundSnapshot.Cache();
        var missed = cache.capture((x, z) -> MISSING, 360, 360, 4);
        int flat = MapLevels.base(FLAT);
        int first = under(helper, 1, 100, peak(640));
        int fading = under(helper, 1, 400, missed);
        assertTrue(fading > flat && fading < first);
        assertEquals(first, under(helper, 1, 460, peak(640)));
        assertEquals(flat, under(helper, 1, 461, peak(63)));
        assertEquals(flat, under(helper, 1, 462, missed));
        under(helper, 1, 500, peak(640));
        assertEquals(flat, under(helper, 2, 800, missed));
        under(helper, 2, 810, peak(640));
        under(helper, 2, 1110, cache.capture((x, z) -> MISSING, 2048, 360, 4));
        assertEquals(flat, under(helper, 2, 1111, missed));
    }
}

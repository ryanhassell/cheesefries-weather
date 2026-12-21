package org.cheesefries.weather;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.*;
import org.realisticworldgen.client.clouds.map.*;
import org.realisticworldgen.client.clouds.style.b.PuffyShapes;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SummitTravelTests {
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

    private static int under(SummitClearance helper, GroundSnapshot.Cache cache, long tick,
                             double eye, int radius, int peak, boolean alongZ, int cx, long source) {
        double x = alongZ ? 360 : eye, z = alongZ ? eye : 360;
        var ground = cache.capture((i, j) -> (alongZ ? j : i) == cx && (alongZ ? i : j) == 22
                ? peak : 63, x, z, radius);
        long reads = cache.reads();
        var view = new SceneSnapshot.View(x, 260, z, tick, 6000, 1024, 1024, null, null, null);
        var scene = SceneSnapshot.capture(new Sky(source, tick), view, List.of(TILE), ground, List.of());
        int n = CloudMap.tileCells(0);
        int[] words = new int[n * n];
        Arrays.fill(words, FLAT);
        helper.prepare(scene, TILE);
        helper.adjust(TILE, words);
        assertEquals(reads, cache.reads());
        int k = (cx * 16 + 8) * n / SkyTileGrid.TILE;
        return MapLevels.base(words[alongZ ? k * n + 30 : 30 * n + k]);
    }

    @Test void crossingTheTileBoundaryHoldsThenFadesTheOutgoingSummit() {
        for (var alongZ : new boolean[]{false, true}) for (int radius : new int[]{4, 8, 32}) {
            var helper = new SummitClearance();
            var cache = new GroundSnapshot.Cache(4225);
            int cx = 47 - radius;
            int first = under(helper, cache, 100, 767.99, radius, 320, alongZ, cx, 1);
            assertTrue(first > MapLevels.base(FLAT));
            for (int repeat = 0; repeat < 3; repeat++)
                assertEquals(first, under(helper, cache, 160, 768.01, radius, 320, alongZ, cx, 1));
            int last = first;
            for (int tick = 220; tick <= 400; tick += 60) {
                int y = under(helper, cache, tick, 768.01, radius, 320, alongZ, cx, 1);
                assertTrue(y < last);
                last = y;
            }
            assertEquals(MapLevels.base(FLAT), last);
        }
    }

    @Test void edgeReentryHonorsRealEditsAndResetsOnDimensionChange() {
        var helper = new SummitClearance();
        var cache = new GroundSnapshot.Cache(512);
        int first = under(helper, cache, 100, 767.99, 8, 320, false, 39, 1);
        assertEquals(first, under(helper, cache, 120, 768.01, 8, MISSING, false, 39, 1));
        assertEquals(first, under(helper, cache, 140, 767.99, 8, MISSING, false, 39, 1));
        assertEquals(MapLevels.base(FLAT), under(helper, cache, 160, 767.99, 8, 63, false, 39, 1));
        assertEquals(MapLevels.base(FLAT), under(helper, cache, 180, 768.01, 8, 63, false, 39, 1));
        assertEquals(first, under(helper, cache, 200, 767.99, 8, 320, false, 39, 1));
        assertEquals(MapLevels.base(FLAT), under(helper, cache, 220, 768.01, 8, 320, false, 39, 2));
    }

    @Test void distantMapJobsPreserveTheLastReachableCornersAndTheirExpiry() {
        int radius = GroundSnapshot.MAX_RADIUS_CHUNKS;
        int shift = CloudRelief.OUTER / 16;
        for (int dx : new int[]{-shift, shift}) for (int dz : new int[]{-shift, shift}) {
            var terrain = new SummitTerrain();
            int cx = dx + Integer.signum(dx) * radius, cz = dz + Integer.signum(dz) * radius;
            var cache = new GroundSnapshot.Cache(4225);
            var start = cache.capture((x, z) -> x == cx && z == cz ? 320 : 63, dx * 16, dz * 16, radius);
            terrain.begin(sceneAt(start, 100));
            terrain.observe(cx, cz, start.groundY(cx * 16 + 8, cz * 16 + 8));
            var moved = cache.capture((x, z) -> 63, 0, 0, radius);
            for (long tick : new long[]{160, 260, 500}) {
                terrain.begin(sceneAt(moved, tick));
                terrain.includeDepartures(300, 300, 370, 370);
                assertEquals(0, terrain.missingCount());
                terrain.includeDepartures(cx, cz, cx, cz);
                assertEquals(tick < 500 ? 1 : 0, terrain.missingCount());
                if (tick < 500) assertEquals(tick - 160, terrain.fadeAge(0));
            }
        }
    }

    private static SceneSnapshot sceneAt(GroundSnapshot ground, long tick) {
        var view = new SceneSnapshot.View(0, 260, 0, tick, 6000, 1024, 1024, null, null, null);
        return SceneSnapshot.capture(new Sky(1, tick), view, List.of(), ground, List.of());
    }

    @Test void shrinkingThenExpandingTheViewLeavesFlatTerrainUnchanged() {
        var helper = new SummitClearance();
        var cache = new GroundSnapshot.Cache(4225);
        int first = under(helper, cache, 100, 767.99, 32, 320, true, 39, 1);
        assertEquals(first, under(helper, cache, 160, 767.99, 4, 63, true, 39, 1));
        assertEquals(MapLevels.base(FLAT), under(helper, cache, 180, 767.99, 32, 63, true, 39, 1));
        assertEquals(MapLevels.base(FLAT), under(helper, cache, 200, 768.01, 4, 63, true, 39, 1));
    }

    @Test void lowDetailPillowsStillMeetOnTheRetainedCliff() {
        var cache = new GroundSnapshot.Cache();
        var helper = new SummitClearance();
        var east = new SkyTileGrid.TileKey(0, 1, 0);
        var map = new CloudMap(1, 0, 0);
        map.recentre(0, 768, 360);
        MapRules.passTiles(map, 0, 100, (group, level, x, z, out) -> {
            out.cover = 1;
            out.baseY = 148;
            out.topY = 200;
            return true;
        }, List.of(new MapTile(0, 0, 0, 0), new MapTile(0, 0, 1, 0)));
        int side = CloudMap.tileCells(1);
        int row = (int) (360 / CloudMap.cellSize(1));
        int first = row * side;
        long fingerprint = map.fingerprint();
        for (int tick = 160; tick <= 460; tick += 60) {
            double x = tick == 160 ? 767.99 : 768.01;
            var ground = cache.capture((i, j) -> Math.max(63,
                    320 - 64 * Math.max(Math.abs(i - 43), Math.abs(j - 22))), x, 360.1, 4);
            var view = new SceneSnapshot.View(x, 260, 360.1, tick, 6000, 1024, 1024, null, null, null);
            var scene = SceneSnapshot.capture(new Sky(1, tick), view, List.of(TILE, east), ground, List.of());
            helper.prepare(scene, TILE);
            int westWord = helper.adjust(TILE, map.copyTile(0, 1, 0, 0).wordsCopy(), map, true)[first + side - 1];
            helper.prepare(scene, east);
            int eastWord = helper.adjust(east, map.copyTile(0, 1, 1, 0).wordsCopy(), map, true)[first];
            var upper = pillow(westWord, 744);
            var lower = pillow(eastWord, 768);
            for (int z = 362; z < 384; z += 4) {
                int bottom = 800, top = 0;
                for (int y = 2; y < 500; y += 4) {
                    if (upper.sdf(766, y, z) > 0) bottom = Math.min(bottom, y - 2);
                    if (lower.sdf(770, y, z) > 0) top = y + 2;
                }
                assertTrue(top >= bottom, "tick " + tick + ", z " + z + ", gap " + top + " to " + bottom);
            }
        }
        assertEquals(fingerprint, map.fingerprint());
    }

    private static PuffyShapes.Deck pillow(int word, int x) {
        return PuffyShapes.deck(DeckField.of(CloudMap.toY(MapLevels.base(word)),
                CloudMap.toY(MapLevels.top(word)), true, 0), x, x + 24, 360, 384);
    }
}

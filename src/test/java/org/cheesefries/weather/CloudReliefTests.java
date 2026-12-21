package org.cheesefries.weather;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.GroundSnapshot;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.source.AtmosphereCloudSource;
import org.realisticworldgen.planet.atmosphere.CellView;
import org.realisticworldgen.planet.atmosphere.CloudGeometry;
import org.realisticworldgen.planet.atmosphere.WeatherSample;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CloudReliefTests {
    private static LayerStack sample(double y) {
        var g = new CloudGeometry.Layers();
        CloudGeometry.layers(63, 15, 15, 1, .1, 0, 1, 0, 0, 0, 0, 18, 0, .9, y, false, g);
        return new LayerStack().fromGeometry(g, y, 15, 0, 1, 0, 0, 0);
    }

    @Test void aPeakBetweenSamplesCannotSwallowTheDeckAsWindMovesTheGrid() {
        for (int cx : new int[]{-3, 1}) {
            int x = cx * 16 + 8;
            var cache = new GroundSnapshot.Cache();
            var terrain = cache.capture((i, j) -> Math.max(63, 231 - 60 * Math.max(Math.abs(cx-i), Math.abs(1-j))),
                    x, 24, 6);
            long reads = cache.reads();
            double last = Double.NaN;
            for (int n = 0; n <= 128; n++) {
                double y = 0;
                for (int a = 0; a <= 1; a++) for (int b = 0; b <= 1; b++) {
                    double dx = 64 * a - n * .5, dz = 64 * b - n * .5;
                    var s = sample(terrain.groundY(x + dx, 24 + dz));
                    CloudRelief.support(terrain, x + dx, 24 + dz, s);
                    assertEquals(1, s.lowCover);
                    assertTrue(s.lowTopY >= s.lowBaseY + 8);
                    y += s.lowBaseY * (1 - Math.abs(dx) / 64) * (1 - Math.abs(dz) / 64);
                }
                assertTrue(y >= 285 && y <= 291, "height " + y);
                if (n > 0) assertTrue(Math.abs(y - last) < 1, "step " + n);
                last = y;
            }
            assertEquals(reads, cache.reads());
        }
    }

    @Test void flatGroundUnloadedColumnsClearAirAndFogRemainUnchanged() {
        var flat = new GroundSnapshot.Cache().capture((x, z) -> 63, 0, 0, 6);
        var high = new GroundSnapshot.Cache().capture((x, z) -> 300, 0, 0, 6);
        var s = sample(63);
        for (var ground : new GroundSnapshot[]{flat, GroundSnapshot.EMPTY, null}) {
            CloudRelief.support(ground, 0, 0, s);
            assertEquals(153, s.lowBaseY);
        }
        CloudRelief.support(high, 240, 0, s);
        assertEquals(153, s.lowBaseY);
        s.clear(63);
        CloudRelief.support(high, 0, 0, s);
        assertEquals(63, s.lowBaseY);
        s.lowType = LayerStack.FOG;
        s.lowCover = .5f;
        s.fogTopY = s.lowTopY = 76;
        CloudRelief.support(high, 0, 0, s);
        assertEquals(63, s.lowBaseY);
        assertEquals(76, s.lowTopY);
        assertEquals(76, s.fogTopY);
    }

    @Test void liftedSlabsKeepTheirOrderingAndJoinedDecksStayJoined() {
        var terrain = new GroundSnapshot.Cache().capture((x, z) -> 400, 0, 0, 4);
        for (boolean joined : new boolean[]{true, false}) {
            var s = sample(63);
            s.nimbostratus = joined;
            s.midCover = s.highCover = .8f;
            s.midBaseY = joined ? s.lowBaseY : 220;
            s.midTopY = 300;
            s.highBaseY = 400;
            s.highTopY = 450;
            CloudRelief.support(terrain, 0, 0, s);
            assertEquals(460, s.lowBaseY);
            assertEquals(joined ? s.lowBaseY : s.lowTopY, s.midBaseY);
            assertTrue(s.highBaseY >= s.midTopY);
            assertTrue(s.highTopY > s.highBaseY);
        }
    }

    private static final class RidgeFeed implements AtmosphereCloudSource.Feed {
        final CloudGeometry.Layers g = new CloudGeometry.Layers();
        byte type = LayerStack.STRATUS;
        int calls;
        boolean ready = true;
        public boolean ready() { return ready; }
        public long sourceId() { return 1; }
        public double tick() { return 1; }
        public double driftX() { return 0; }
        public double driftZ() { return 0; }
        public boolean nearExtent(double[] out) { return false; }
        public boolean farAt(double x, double z, double[] out) { return false; }
        public void cells(double x, double z, double radius, List<CellView> out) {}
        public void steering(double x, double z, double[] out) {}

        public boolean sample(double x, double y, double z, double ground, WeatherSample s) {
            calls++;
            CloudGeometry.layers(63, 15, 15, .5, .1, 1, 1, 1, 1, 1, 0, 18, 0, .9, ground, false, g);
            s.lowType = type;
            s.cloudLow = type == LayerStack.NONE ? 0 : 1;
            s.lowBaseY = (float) g.stratusBaseY;
            s.lowTopY = (float) (type == LayerStack.CUMULUS ? g.cumulusTopY : g.stratusTopY);
            s.cloudMid = .7f;
            s.midBaseY = (float) g.midBaseY;
            s.midTopY = (float) g.midTopY;
            s.cloudHigh = .4f;
            s.highBaseY = (float) g.highBaseY;
            s.highTopY = (float) g.highTopY;
            return true;
        }
    }

    @Test void windAcrossACliffKeepsTheWholeVisibleColumnContinuous() {
        var feed = new RidgeFeed();
        var source = new AtmosphereCloudSource(feed);
        var tmp = new LayerStack();
        for (int peak : new int[]{144, 176, 320}) {
            var cache = new GroundSnapshot.Cache();
            var terrain = cache.capture((x, z) -> Math.max(63, peak - 50 * Math.abs(x)), 8, 8, 6);
            long reads = cache.reads();
            for (byte type : new byte[]{LayerStack.STRATUS, LayerStack.CUMULUS, LayerStack.NONE}) {
                feed.type = type;
                var before = new LayerStack();
                var after = new LayerStack();
                source.layers(15.99, 8, peak, before);
                source.layers(16.01, 8, peak - 50, after);
                assertEquals(50, before.midBaseY - after.midBaseY, .001);
                float cover = after.lowCover, fog = after.fogTopY;
                int calls = feed.calls;
                CloudRelief.support(terrain, 15.99, 8, before, source, tmp);
                CloudRelief.support(terrain, 16.01, 8, after, source, tmp);
                assertEquals(calls + 1, feed.calls);
                assertEquals(cover, after.lowCover);
                assertEquals(fog, after.fogTopY);
                if (type != LayerStack.NONE) {
                    assertEquals(peak + 60, after.lowBaseY);
                    assertEquals(before.lowTopY, after.lowTopY);
                } else {
                    assertEquals(peak - 50, after.lowBaseY);
                }
                assertEquals(before.midBaseY, after.midBaseY);
                assertEquals(before.midTopY, after.midTopY);
                assertEquals(before.highBaseY, after.highBaseY);
                assertEquals(before.highTopY, after.highTopY);
            }
            assertEquals(reads, cache.reads());
        }
    }

    @Test void aMissingChunkKeepsItsEstimatedMidLayerAboveLowerNeighbours() {
        var feed = new RidgeFeed();
        feed.type = LayerStack.NONE;
        var source = new AtmosphereCloudSource(feed);
        var terrain = new GroundSnapshot.Cache().capture((x, z) ->
                x == 0 ? GroundSnapshot.ChunkHeights.MISSING : 110, 8, 8, 6);
        var s = new LayerStack();
        source.layers(8, 8, 176, s);
        float base = s.midBaseY;
        int calls = feed.calls;
        CloudRelief.support(terrain, 8, 8, s, source, new LayerStack());
        assertEquals(base, s.midBaseY);
        assertEquals(calls, feed.calls);
    }

    @Test void aLostFeedStillLeavesTheClearanceFloor() {
        var feed = new RidgeFeed();
        var source = new AtmosphereCloudSource(feed);
        feed.ready = false;
        var terrain = new GroundSnapshot.Cache().capture((x, z) -> x == 0 ? 320 : 63, 8, 8, 6);
        var s = sample(63);
        var tmp = new LayerStack();
        CloudRelief.support(terrain, 16, 8, s, source, tmp);
        assertEquals(380, s.lowBaseY);
        assertTrue(s.lowTopY >= s.lowBaseY + 8);
    }

    @Test void levelTerrainClearAirAndStandaloneFogNeedNoExtraWeatherReads() {
        var feed = new RidgeFeed();
        var source = new AtmosphereCloudSource(feed);
        var tmp = new LayerStack();
        for (int y : new int[]{63, 176}) {
            var terrain = new GroundSnapshot.Cache().capture((x, z) -> y, 8, 8, 6);
            var s = new LayerStack();
            source.layers(8, 8, y, s);
            int calls = feed.calls;
            float top = s.lowTopY;
            CloudRelief.support(terrain, 8, 8, s, source, tmp);
            assertEquals(top, s.lowTopY);
            CloudRelief.support(terrain, 8, 8, s.clear(63), source, tmp);
            s.lowType = LayerStack.FOG;
            s.lowCover = .6f;
            s.fogTopY = s.lowTopY = 76;
            CloudRelief.support(terrain, 8, 8, s, source, tmp);
            assertEquals(76, s.lowTopY);
            assertEquals(calls, feed.calls);
        }
    }
}

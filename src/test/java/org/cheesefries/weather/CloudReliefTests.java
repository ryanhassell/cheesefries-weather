package org.cheesefries.weather;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.GroundSnapshot;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.planet.atmosphere.CloudGeometry;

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
}

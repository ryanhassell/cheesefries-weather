package org.realisticworldgen.client;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.GroundSnapshot;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.SceneSnapshot;
import org.realisticworldgen.client.clouds.SkyTileGrid;
import org.realisticworldgen.client.clouds.source.AtmosphereCloudSource;
import org.realisticworldgen.planet.atmosphere.CellView;
import org.realisticworldgen.planet.atmosphere.WeatherSample;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.clouds.SceneSnapshot.Drift.ZERO;

/** Reproduction for WG's ground capture schedule under asymmetric chunk delivery. */
@Tag("wg-followup")
class CloudGroundTests {
    // A fixed fog bank with a sea-level base and an elevated plateau below it.
    private static final class Fog implements AtmosphereCloudSource.Feed {
        public boolean ready() { return true; }
        public long sourceId() { return 1; }
        public double tick() { return 1200; }
        public boolean sample(double x, double y, double z, double ground, WeatherSample sample) {
            sample.lowType = LayerStack.FOG;
            sample.fogDensity = .8f;
            sample.fogTopY = 220;
            sample.lowBaseY = 63;
            return true;
        }
        public boolean farAt(double x, double z, double[] out) { return false; }
        public void cells(double x, double z, double r, List<CellView> cells) {}
        public void steering(double x, double z, double[] out) {}
        public double driftX() { return 0; }
        public double driftZ() { return 0; }
        public boolean nearExtent(double[] out) { return false; }
    }

    private static float fogBase(GroundSnapshot ground, int x) {
        var view = new SceneSnapshot.View(.001, 180, .001, 1200, 6000, 512, 512, ZERO, ZERO, ZERO);
        var build = new SceneSnapshot.TileColumns.Builder(new AtmosphereCloudSource(new Fog()),
                view, SkyTileGrid.tileOf(0, x, 0), ground, new LayerStack());
        while (!build.done()) build.advance(8);
        var layer = build.finish().sample(x, 0, new LayerStack());
        assertEquals(.8f, layer.lowCover);
        return layer.lowBaseY;
    }

    @Test void loadedWestPlateauDoesNotDependOnArrivalOfEasternChunks() {
        boolean stable = true;
        for (int radius : new int[]{8, 16, 24}) {
            var cache = new GroundSnapshot.Cache();
            int west = -Math.min(radius, 12);
            int[] visits = {0};
            GroundSnapshot.ChunkHeights split = (x, z) -> {
                if (x == west && z == 0) visits[0]++;
                return x > 0 ? GroundSnapshot.ChunkHeights.MISSING : 174;
            };
            var ground = GroundSnapshot.EMPTY;
            for (int i = 0; i < 80; i++) {
                long start = cache.reads();
                ground = cache.capture(split, .001, .001, radius);
                assertTrue(cache.reads() - start <= GroundSnapshot.Cache.CHUNKS_PER_CAPTURE);
            }
            int known = ground.knownChunks();
            float before = fogBase(ground, west * 16);
            for (int i = 0; i < 20; i++) ground = cache.capture((x, z) -> 174, .001, .001, radius);
            float after = fogBase(ground, west * 16);
            System.out.printf("Radius %d, west visits %d, known %d/%d, fog base %.0f to %.0f%n",
                    radius, visits[0], known, (radius + 1) * (2 * radius + 1), before, after);
            assertEquals(174, after);
            if (radius == 8) assertEquals(after, before);
            stable &= visits[0] > 0 && before == after;
        }
        EffectProbe.check(stable, "WG GroundSnapshot.Cache misses loaded western fog nodes while eastern chunks stream");
    }
}

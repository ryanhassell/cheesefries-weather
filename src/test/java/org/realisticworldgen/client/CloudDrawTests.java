package org.realisticworldgen.client;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.CloudDistanceFade;
import org.realisticworldgen.client.clouds.PackedFace;
import org.realisticworldgen.client.clouds.SkyTileGrid;
import org.realisticworldgen.client.clouds.gpu.PackedTile;
import org.realisticworldgen.client.clouds.gpu.TileStore;
import org.realisticworldgen.client.clouds.style.a.StyleABuild;
import org.realisticworldgen.client.clouds.style.a.StyleAObjects;
import org.realisticworldgen.client.clouds.style.a.StyleAPart;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.clouds.SceneSnapshot.Drift.ZERO;

/** Shared A/B draw path. Only the device buffers are stand-ins. */
@Tag("wg-followup")
class CloudDrawTests {
    private final double savedEnd = CloudDistanceFade.fadeEnd();
    private final TileStore<Integer> store = new TileStore<>();
    private final StyleAObjects<Integer> objects = new StyleAObjects<>();
    private final TileStore.Gpu<Integer> gpu = new TileStore.Gpu<>() {
        int count;
        public Integer create(String name, long bytes) { return ++count; }
        public void write(Integer id, byte[] bytes, int length) { assertTrue(length > 0); }
        public void close(Integer id) {}
    };

    @AfterEach void reset() {
        CloudDistanceFade.set(savedEnd);
        objects.clear(store, gpu);
    }

    // Adjacent 16-block cells on opposite sides of the x=768 cloud tile boundary.
    private void deliver(int x, int tint) {
        var key = SkyTileGrid.tileOf(0, x, 0);
        long id = SkyTileGrid.id(key);
        var faces = new PackedFace.Builder();
        for (int d = 0; d < 6; d++) assertTrue(faces.add(0, 0, 0, d, false, 1, tint));
        var mesh = new PackedTile(id, PackedTile.Faces.of(faces.pack()), PackedTile.Faces.EMPTY,
                x, 180, 0, 16, 16, 16);
        var part = new StyleAPart(StyleAPart.DECK, mesh, 0, 6, key, x, 180, 0, x + 16, 196, 16,
                false, false, 0, 0, 0, 0, 0);
        objects.accept(new StyleABuild(id, List.of(part), 0), store, gpu);
    }

    private List<StyleAObjects.Draw<Integer>> frame(double x, int tick) {
        double range = CloudDistanceFade.capRange(2048);
        var view = new StyleAObjects.View(x, 80, 8, tick, tick, ZERO, ZERO, ZERO, range, range, 1, null);
        return objects.frame(view, store, gpu);
    }

    private void warm() {
        CloudDistanceFade.setRenderDistance(24);
        objects.live(true);
        frame(640, 0);
        deliver(752, 123);
        for (int t = 1; t <= 100; t++) {
            store.drain(gpu, 500, t);
            if (t == 21) deliver(768, 123);
            var draws = frame(640, t);
            if (t == 20) assertEquals(1, draws.size());
            if (t == 100) assertEquals(2, draws.size());
        }
    }

    @Test void delayedUploadAndNeighborReturningDuringRetirementKeepTheDeckVisible() {
        warm();
        int first = frame(640, 100).getLast().buffer();
        double low = 1;
        for (int t = 101; t <= 140; t++) {
            // The router drains uploads before either backend accepts new builds.
            if (t > 110) store.drain(gpu, 500, t);
            if (t == 101) deliver(768, 125);
            if (t == 103) objects.expire(SkyTileGrid.id(SkyTileGrid.tileOf(0, 752, 0)), store, gpu);
            if (t == 107) deliver(752, 123);
            var draws = frame(640 + (t % 2 == 0 ? .001 : -.001), t);
            assertEquals(2, draws.size());
            if (t <= 110) assertEquals(first, draws.getLast().buffer());
            if (t == 140) assertNotEquals(first, draws.getLast().buffer());
            assertEquals(1, StyleAObjects.presence(draws.getLast()));
            low = Math.min(low, StyleAObjects.presence(draws.getFirst()));
        }
        assertTrue(low > .9 && low < 1, "Expected gradual retirement, got " + low);
        assertEquals(1, StyleAObjects.presence(frame(640, 140).getFirst()));
    }

    @Test void horizonCullsOnlyInvisibleCellsAndRestoresThemWithoutAnotherUpload() throws Exception {
        warm();
        var advance = CloudDistanceFade.class.getDeclaredMethod("advanceRenderDistance", int.class, long.class);
        advance.setAccessible(true);
        long writes = store.writes();
        double previous = 1, largest = 0;
        int culled = 0;
        for (int t = 101; t <= 360; t++) {
            advance.invoke(null, t <= 230 ? 4 : 24, 50_000_000L);
            double x = 640 + (t % 2 == 0 ? .001 : -.001);
            var draws = frame(x, t);
            assertFalse(draws.isEmpty());
            double end = CloudDistanceFade.fadeEnd();
            boolean beyond = 768 - x >= end;
            assertEquals(beyond ? 1 : 2, draws.size());
            if (beyond) culled++;
            double opacity = 0;
            if (!beyond) {
                var far = draws.getLast();
                assertEquals(end, far.edgeEnd(), .001);
                assertEquals(784 - x > CloudDistanceFade.fadeStart(end), far.band());
                opacity = StyleAObjects.presence(far) * CloudDistanceFade.opacity(776 - x, far.edgeEnd());
            }
            largest = Math.max(largest, Math.abs(previous - opacity));
            previous = opacity;
        }
        System.out.printf("Horizon frames culled %d, largest sampled opacity step %.5f%n", culled, largest);
        assertTrue(culled > 0);
        assertTrue(largest < .10);
        assertEquals(1, previous);
        assertEquals(writes, store.writes());
    }
}

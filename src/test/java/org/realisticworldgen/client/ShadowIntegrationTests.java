package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.CloudCell;
import org.realisticworldgen.client.clouds.CloudSource;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.ShadowMask;
import org.realisticworldgen.client.clouds.source.SceneFixtureSource;
import org.realisticworldgen.client.clouds.source.SceneFixtureSource.Scene;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** World Generator's shared mask and terrain receivers, without a live level or a GPU. */
class ShadowIntegrationTests {
    private final ShadowMask mask = new ShadowMask();

    private double noon(double x, double y, double z, double rain) {
        return CloudShadowVolume.maskOpacity(mask, x, y, z, 0, 1, 0, rain);
    }

    @Test void fairCloudAndStormReplaceEachOtherWithoutGhosts() {
        // Use WG's fixed sky scenes. Omit the procedural field to isolate their explicit cells.
        mask.rebuild(new SceneFixtureSource(Scene.S1), null, 0, 0, -1000, 0, 63);
        assertNotNull(CloudShadowVolume.maskFirst(mask, -1000, 64, 0, 0, 1, 0, true));
        assertFalse(mask.storm(-1000, 0));
        assertTrue(noon(-1000, 64, 0, 0) > 0);

        mask.rebuild(new SceneFixtureSource(Scene.S6), null, 0, 0, -1000, 0, 63);
        assertEquals(0, mask.cellsWithCloud());
        assertEquals(0, noon(-1000, 64, 0, 0));

        var storm = new SceneFixtureSource(Scene.S4);
        mask.rebuild(storm, null, 0, 0, 15000, -1500, 63);
        assertTrue(mask.storm(15000, -1500));
        assertNull(CloudShadowVolume.maskFirst(mask, 15000, 64, -1500, 0, 1, 0, true));
        assertNotNull(CloudShadowVolume.maskFirst(mask, 15000, 64, -1500, 0, 1, 0, false));
        double dry = noon(15000, 64, -1500, 0);
        double wet = noon(15000, 64, -1500, 1);
        assertTrue(0 < wet && wet < dry && dry <= CloudShadowVolume.MASK_CAP);
        mask.rebuild(storm, null, 0, 0, 0, 0, 63);
        assertEquals(0, noon(15000, 64, -1500, 0));
        assertEquals(0, noon(0, 64, 0, 0));
    }

    @Test void movingSunProjectsOntoBothBanksAndWaterButNeverAboveTheCloud() {
        mask.clear(-32, 0);
        mask.addDeck(64, -24, 112, 24, 160, 192, .8);
        double bank = StormShadowTerrain.surface(63, false, 0);
        double water = StormShadowTerrain.surface(63, true, .75);
        assertTrue(StormShadowTerrain.fits(bank, water, water, bank));
        assertFalse(StormShadowTerrain.fits(bank, water, water, bank + 20));
        for (double y : new double[]{bank, water}) {
            assertEquals(0, noon(0, y, 0, 0));
            assertTrue(CloudShadowVolume.maskOpacity(mask, 0, y, 0, .6, .8, 0, 0) > .2);
            assertEquals(0, CloudShadowVolume.maskOpacity(mask, 0, y, 0, -.6, .8, 0, 0));
            assertEquals(0, CloudShadowVolume.maskOpacity(mask, 0, y, 0, 1, ShadowMask.MIN_SUN, 0, 0));
        }
        assertEquals(0, noon(80, 193, 0, 0));
    }

    @Test void clockRollbackInvalidatesBothRebuildSchedulesImmediately() {
        for (long last : new long[]{Long.MIN_VALUE, 12_000}) {
            assertTrue(ShadowMask.due(last, 0));
            assertTrue(StormShadowRenderer.due(last, 0));
        }
        assertFalse(ShadowMask.due(100, 100));
        assertFalse(StormShadowRenderer.due(100, 100));
        assertTrue(ShadowMask.due(100, 100 + ShadowMask.REBUILD_TICKS));
        assertTrue(StormShadowRenderer.due(100, 100 + StormShadowRenderer.REBUILD_TICKS));
    }

    @Test void disconnectDropsTerrainTilesAndReportsSharedMaskLifetime() throws Exception {
        Field tiles = field(StormShadowRenderer.class, "tiles");
        Field built = field(StormShadowRenderer.class, "built");
        Field shared = field(ShadowMaskSource.class, "mask");
        Field source = field(ShadowMaskSource.class, "source");
        var scene = new SceneFixtureSource(Scene.S3);
        mask.rebuild(scene, null, 0, 0, 0, 0, 63);
        assertTrue(noon(0, 64, 0, 0) > 0);
        try {
            tiles.set(null, List.of("sentinel"));
            built.setLong(null, 1200);
            shared.set(null, mask);
            source.set(null, scene);
            AirSky.forget();
            assertTrue(((List<?>) tiles.get(null)).isEmpty());
            assertTrue(StormShadowRenderer.due(built.getLong(null), 1200));
            EffectProbe.check(shared.get(null) == null && source.get(null) == null,
                    "AirSky.forget should release both the shared shadow mask and its source");
        } finally {
            StormShadowRenderer.forget();
            shared.set(null, null);
            source.set(null, null);
        }
    }

    private static Field field(Class<?> owner, String name) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @Test void measureFixedReceiverWhileCameraCrossesOneGridBoundary() {
        // A stationary continuous cover gradient. Only the camera X changes.
        CloudSource gradient = new CloudSource() {
            public long sourceId() { return 1; }
            public double tick() { return 0; }
            public boolean ready() { return true; }
            public void layers(double x, double z, double groundY, LayerStack out) {
                out.clear(groundY);
                out.lowType = LayerStack.STRATUS;
                out.lowBaseY = 160;
                out.lowTopY = 224;
                out.lowCover = (float) Math.clamp((x + 24) / 56, 0, 1);
            }
            public void cells(double x, double z, double r, List<CloudCell> out) {}
            public void steeringWind(double x, double z, int group, double[] out) { out[0] = out[1] = 0; }
            public float rainIntensity(double x, double z) { return 0; }
        };
        double edge = ShadowMask.CELL;
        mask.rebuild(gradient, null, 0, 0, edge - .002, 0, 63);
        double withinCell = noon(0, 64, 0, 0);
        mask.rebuild(gradient, null, 0, 0, edge - .001, 0, 63);
        double before = noon(0, 64, 0, 0);
        assertEquals(withinCell, before, 1e-6);
        mask.rebuild(gradient, null, 0, 0, edge, 0, 63);
        double after = noon(0, 64, 0, 0);
        System.out.printf("Fixed receiver at x=0, camera %.3f to %.3f, shadow %.6f to %.6f%n",
                edge - .001, edge, before, after);
        assertTrue(before >= 0 && after >= 0);
        assertTrue(noon(-96, 64, 0, 0) < noon(96, 64, 0, 0));
        EffectProbe.check(Math.abs(before - after) < .01, "stationary receiver changed across camera cell");
    }
}

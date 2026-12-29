package org.cheesefries.weather.mixin;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.GroundSnapshot;
import org.realisticworldgen.client.clouds.SceneSnapshot;
import org.realisticworldgen.client.clouds.SkyTileGrid;
import org.realisticworldgen.client.clouds.map.CloudMap;
import org.realisticworldgen.client.clouds.map.MapLevels;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class SummitLifecycleTests {
    private final SummitDeckMixin hooks = new SummitDeckMixin() {
        public boolean tileDirty(long id) { return false; }
        public void markDirty(long id) { fail("unexpected dirty tile"); }
    };
    private static final SkyTileGrid.TileKey KEY = new SkyTileGrid.TileKey(0, 0, 0);

    private static Method hook(String name, Class<?>... args) throws Exception {
        Method method = SummitDeckMixin.class.getDeclaredMethod("cheesefries$" + name, args);
        method.setAccessible(true);
        return method;
    }

    private Object cache() throws Exception {
        var field = SummitDeckMixin.class.getDeclaredField("cheesefries$summit");
        field.setAccessible(true);
        return field.get(hooks);
    }

    @Test void idleResetAndRetirementLeaveNoScratchUntilAnotherBuild() throws Exception {
        Method forget = hook("forget", CallbackInfo.class);
        assertNull(cache(), "constructing a backend must not allocate the worker's terrain arrays");
        for (int i = 0; i < 2; i++) {
            forget.invoke(hooks, (Object) null);
            assertNull(cache());
        }
    }

    @Test void bothDecksReuseTheActiveSurveyButNeverThePreviousWorld() throws Exception {
        Method prepare = hook("prepare", SceneSnapshot.class, SkyTileGrid.TileKey.class, CallbackInfo.class);
        Method forget = hook("forget", CallbackInfo.class);
        var eye = new SceneSnapshot.View(360, 260, 360, 100, 6000, 1024, 1024, null, null, null);
        var hill = new GroundSnapshot.Cache().capture((x, z) -> x == 22 && z == 22 ? 320 : 63, 360, 360, 4);
        var scene = SceneSnapshot.empty(eye, hill);
        int n = CloudMap.tileCells(0);
        int[] flat = new int[n * n];
        Arrays.fill(flat, MapLevels.word(true, false, 38, 50, 0));
        for (String name : new String[]{"clearance", "puffyClearance"}) {
            Method adjust = hook(name, int[].class, SkyTileGrid.TileKey.class);
            prepare.invoke(hooks, scene, KEY, null);
            Object active = cache();
            assertNotNull(active);
            int[] raised = (int[]) adjust.invoke(hooks, flat.clone(), KEY);
            assertTrue(MapLevels.base(raised[30 * n + 30]) > 38);
            prepare.invoke(hooks, scene, KEY, null);
            assertSame(active, cache());
            forget.invoke(hooks, (Object) null);
            assertNull(cache(), "the last reset may be close()");
            // Re-reading the same key before a new survey has no previous terrain.
            assertArrayEquals(flat, (int[]) adjust.invoke(hooks, flat.clone(), KEY));
            assertNotSame(active, cache());
        }
    }
}

package org.cheesefries.weather.mixin;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.SceneSnapshot;
import org.realisticworldgen.client.clouds.source.AtmosphereCloudSource;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CloudWindowTests {
    private final CloudWindowMixin hooks = new CloudWindowMixin() {};
    private final AtmosphereCloudSource source = new AtmosphereCloudSource((AtmosphereCloudSource.Feed)
            Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AtmosphereCloudSource.Feed.class},
                    (proxy, method, args) -> { throw new AssertionError("Unexpected feed read " + method); }));

    private static Method method(Class<?> type, String name, Class<?>... args) throws Exception {
        var m = type.getDeclaredMethod(name, args);
        m.setAccessible(true);
        return m;
    }

    private void bind(String name, Object value) throws Exception {
        var field = CloudWindowMixin.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(hooks, value);
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xffff_ffffL);
    }

    private static void bindColumn(RidgeColumnsMixin capture, String name, Object value) throws Exception {
        var field = RidgeColumnsMixin.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(capture, value);
    }

    @Test void fogDensityCannotPullAdjacentTileCloudsDownToLoadedTerrain() throws Exception {
        var capture = new RidgeColumnsMixin() {};
        var ridge = method(RidgeColumnsMixin.class, "cheesefries$ridge",
                int.class, CallbackInfo.class, double.class, double.class);
        var stack = new LayerStack();
        bindColumn(capture, "source", source);
        bindColumn(capture, "stack", stack);
        bindColumn(capture, "spacing", SceneSnapshot.NEAR_SPACING);
        for (float ground : new float[]{135, 63}) {
            for (byte type : new byte[]{LayerStack.FOG, LayerStack.STRATUS, LayerStack.CUMULUS}) {
                stack.clear(ground);
                stack.lowType = type;
                stack.lowCover = .7f;
                stack.fogTopY = 109;
                stack.midCover = .4f;
                ridge.invoke(capture, 0, null, 448, 256);
                assertEquals(type == LayerStack.FOG ? 0f : .7f, stack.lowCover);
                assertEquals(type, stack.lowType);
                assertEquals(109, stack.fogTopY);
                assertEquals(.4f, stack.midCover);
            }
        }
    }

    @Test void growingCumulusKeepsOneHistoryAcrossBothSeams() throws Exception {
        var node = method(CloudWindowMixin.class, "cheesefries$nodeKey", long.class);
        bind("cacheWrapped", true);
        // A standard world and a custom width, including a non-power-of-two lattice.
        for (int count : new int[]{256, 1024, 4096, 16384, 257}) {
            bind("wrapBuf", new double[]{count * AtmosphereCloudSource.LATTICE, 16384});
            for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
                int x = count / 2 + a * count, z = -128 + b * 256;
                assertEquals(key(count / 2, 128), node.invoke(hooks, key(x, z)));
                assertEquals(key(count / 2 - 1, 129), node.invoke(hooks, key(x - 1, z + 1)));
                assertEquals(key(count - 1, 0), node.invoke(hooks, key(a * count - 1, b * 256)));
            }
        }
    }

    @Test void unrelatedOrMisalignedNodesStaySeparate() throws Exception {
        var node = method(CloudWindowMixin.class, "cheesefries$nodeKey", long.class);
        long original = key(-128, -129);
        bind("wrapBuf", new double[]{16384, 16384});
        assertEquals(original, node.invoke(hooks, original));
        bind("cacheWrapped", true);
        for (double period : new double[]{0, -64, Double.NaN, Double.POSITIVE_INFINITY, 16400}) {
            bind("wrapBuf", new double[]{period, period});
            assertEquals(original, node.invoke(hooks, original));
            bind("wrapBuf", new double[]{period, 16384});
            assertEquals(key(-128, 127), node.invoke(hooks, original));
        }
    }

    @Test void everyCopyUsesTheOriginalWindowAndItsTwoCellBlend() throws Exception {
        var x = method(CloudWindowMixin.class, "cheesefries$windowX", double.class);
        var z = method(CloudWindowMixin.class, "cheesefries$windowZ", double.class);
        var weight = method(AtmosphereCloudSource.class, "nearWeight", double.class, double.class);
        var field = AtmosphereCloudSource.class.getDeclaredField("ext");
        field.setAccessible(true);
        double[] ext = (double[]) field.get(source);
        // 17 cells, 512 blocks each. The window straddles opposite X and Z seams.
        double[] bounds = {3072, -11776, 11776, -3072, 512};
        System.arraycopy(bounds, 0, ext, 0, ext.length);
        bind("ext", ext);
        bind("cacheWrapped", true);
        bind("wrapBuf", new double[]{16384, 16384});
        for (double distance : new double[]{0, 256, 512, 768, 1024, 1280, 4096}) {
            double u = ext[0] + distance, v = ext[3] - distance;
            double expected = (double) weight.invoke(source, u, v);
            if (distance == 768) assertEquals(.5, expected);
            if (distance == 4096) assertEquals(1, expected);
            for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
                var localX = x.invoke(hooks, u + 16384 * a);
                var localZ = z.invoke(hooks, v + 16384 * b);
                assertEquals(expected, (double) weight.invoke(source, localX, localZ));
            }
        }
    }

    @Test void boundedMapsAndMissingPeriodsLeaveWorldCoordinatesAlone() throws Exception {
        var x = method(CloudWindowMixin.class, "cheesefries$windowX", double.class);
        bind("ext", new double[]{3072, -11776, 11776, -3072, 512});
        bind("wrapBuf", new double[]{16384, 16384});
        assertEquals(-8191.5, (double) x.invoke(hooks, -8191.5));
        bind("cacheWrapped", true);
        for (double period : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            bind("wrapBuf", new double[]{period, 16384});
            assertEquals(-8191.5, (double) x.invoke(hooks, -8191.5));
        }
    }
}

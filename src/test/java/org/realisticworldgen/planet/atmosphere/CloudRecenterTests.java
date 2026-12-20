package org.realisticworldgen.planet.atmosphere;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.CloudDistanceFade;
import org.realisticworldgen.planet.PlanetConfig.Topology;

import static org.junit.jupiter.api.Assertions.*;

class CloudRecenterTests {
    private static WeatherFrame frame(int x, int z, Topology topology) {
        return new WeatherFrame(12, 1200, 847, x, z, 17, 17, 32, 32, 512, topology, 0, 0, 0,
                new byte[17 * 17 * WeatherFrame.CELL_BYTES], new CellRec[0], new SysRec[0], 0);
    }

    private static double[] bounds(WeatherFrame f) {
        double x = f.blockX(f.originX()) - 256, z = f.blockZ(f.originZ()) - 256;
        return new double[]{x, z, x + 17 * 512, z + 17 * 512, 512};
    }

    private static void align(double[] bounds, WeatherFrame a, WeatherFrame b, double alpha) throws Exception {
        var method = Class.forName("org.cheesefries.weather.mixin.CloudRecenterMixin").getDeclaredMethod(
                "cheesefries$align", double[].class, WeatherFrame.class, WeatherFrame.class, double.class);
        method.setAccessible(true);
        method.invoke(null, bounds, a, b, alpha);
    }

    @Test void fastTravelKeepsTheOldDetailBoundaryUntilTheNewFrameHasWeight() throws Exception {
        var a = frame(7, 8, Topology.BOUNDED);
        var b = frame(11, 8, Topology.BOUNDED);
        // Two moves of less than 2048 blocks bring the old overlap strip inside the draw range.
        assertEquals(1, CloudDistanceFade.opacity(Math.hypot(3552 - 3200, 224 - 256),
                CloudDistanceFade.fadeEnd(16)));
        for (double alpha : new double[]{0, .01, .255, .5, .99, 1}) {
            double[] moved = bounds(b), expected = bounds(a);
            align(moved, a, b, alpha);
            expected[0] += 2048 * alpha;
            expected[2] += 2048 * alpha;
            assertArrayEquals(expected, moved, 1e-9);
        }
    }

    @Test void wrappedCornersTakeTheShortRoute() throws Exception {
        var a = frame(23, -8, Topology.WRAPPED);
        var b = frame(-8, 23, Topology.WRAPPED);
        double[] moved = bounds(b);
        align(moved, a, b, .5);
        assertEquals(bounds(b)[0] - 256, moved[0]);
        assertEquals(bounds(b)[1] + 256, moved[1]);
        assertEquals(17 * 512, moved[2] - moved[0]);
        assertEquals(17 * 512, moved[3] - moved[1]);
    }

    @Test void replacementAndDisjointWindowsDoNotInterpolateAcrossTheMap() throws Exception {
        var a = frame(0, 0, Topology.BOUNDED);
        var b = frame(16, 15, Topology.BOUNDED);
        double[] actual = bounds(b);
        align(actual, a, b, .5);
        assertArrayEquals(bounds(b), actual);
        var next = frame(1, 1, Topology.BOUNDED);
        align(actual, a, next, .5);
        assertArrayEquals(bounds(b), actual);
        for (double alpha : new double[]{-.1, 1, 1.5, Double.NaN}) {
            actual = bounds(next);
            align(actual, a, next, alpha);
            assertArrayEquals(bounds(next), actual);
        }
    }
}

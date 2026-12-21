package org.cheesefries.weather;

import org.realisticworldgen.client.clouds.GroundSnapshot;
import org.realisticworldgen.client.clouds.SceneSnapshot;
import org.realisticworldgen.client.clouds.gpu.CloudWorker;
import org.realisticworldgen.planet.atmosphere.CloudGeometry;

import java.util.Arrays;

/** One bounded window of real summit observations, shared by a mesher's tiles and layers. */
final class SummitTerrain {
    // Leave a relief radius on each side even at maximum render distance.
    // An incoming row must not overwrite the outgoing row in the circular grid.
    private static final int SIDE = 2 * (GroundSnapshot.MAX_RADIUS_CHUNKS + CloudRelief.OUTER / 16) + 1;
    private static final long HOLD = CloudWorker.DIRTY_FLOOR_TICKS;
    private static final long FADE = 4 * HOLD;
    private final long[] keys = new long[SIDE * SIDE];
    private final long[] observed = new long[SIDE * SIDE];
    private final short[] heights = new short[SIDE * SIDE];
    private final short[] missing = new short[SIDE * SIDE];
    private final short[] outside = new short[SIDE * SIDE];
    private int count, departures;
    private long source, tick;
    private int minX, minZ, side;
    private long lastExpiry = Long.MIN_VALUE;

    boolean begin(SceneSnapshot scene) {
        count = 0;
        GroundSnapshot g = scene.ground();
        int x = g.minChunkX(), z = g.minChunkZ();
        // A capture with no readable chunks still has a location. Only the
        // explicit empty snapshot has no window and must discard the history.
        int size = g.side();
        if (side != 0 && (size == 0 || source != scene.sourceId() || scene.gameTick() < tick
                || x >= minX + side || z >= minZ + side || minX >= x + size || minZ >= z + size)) {
            lastExpiry = Long.MIN_VALUE;
            Arrays.fill(heights, (short) 0);
            departures = 0;
        } else if (side != 0 && (minX != x || minZ != z || side != size)) {
            // Only rebuild this list on window changes, once across all tiles.
            // Keys inside the window are handled by observe, even on re-entry.
            departures = 0;
            int pad = (SIDE - size) / 2;
            for (int p = 0; p < heights.length; p++) {
                if (heights[p] == 0) continue;
                int dx = (int) (keys[p] >> 32) - x, dz = (int) keys[p] - z;
                if (dx < -pad || dz < -pad || dx >= size + pad || dz >= size + pad) {
                    heights[p] = 0;
                } else if (dx < 0 || dz < 0 || dx >= size || dz >= size) {
                    outside[departures++] = (short) p;
                }
            }
        }
        source = scene.sourceId();
        tick = scene.gameTick();
        minX = x;
        minZ = z;
        side = size;
        // Skip the all-missing grid before first terrain and after expiry.
        return g.knownChunks() != 0 || tick < lastExpiry;
    }

    // A shifted capture omits a row entirely instead of reporting missing heights.
    // Apply the same fade, only for former samples that can reach this tile.
    void includeDepartures(int x0, int z0, int x1, int z1) {
        if (departures == 0) return;
        // begin() keeps departures only in this padded window. Distant MAP tiles
        // can skip the list entirely. Expiry is still checked before any reuse.
        int pad = (SIDE - side) / 2;
        if (x1 < minX - pad || x0 >= minX + side + pad
                || z1 < minZ - pad || z0 >= minZ + side + pad) return;
        for (int i = departures - 1; i >= 0; i--) {
            short p = outside[i];
            if (expired(p)) {
                outside[i] = outside[--departures];
                continue;
            }
            int cx = (int) (keys[p] >> 32), cz = (int) keys[p];
            if (cx >= x0 && cx <= x1 && cz >= z0 && cz <= z1) missing[count++] = p;
        }
    }

    // One call per candidate chunk. Defer missing samples until all real heights are known.
    void observe(int cx, int cz, double y) {
        int p = Math.floorMod(cz, SIDE) * SIDE + Math.floorMod(cx, SIDE);
        long key = ((long) cx << 32) | (cz & 0xffffffffL);
        if (!Double.isNaN(y)) {
            // Low terrain, including a known replacement for a peak, wins immediately.
            if (y > CloudGeometry.SEA_Y && y <= CloudGeometry.TOP_Y + 1) {
                heights[p] = (short) y;
                keys[p] = key;
                observed[p] = tick;
                lastExpiry = Math.max(lastExpiry, tick + HOLD + fadeLimit(heights[p]));
            } else {
                heights[p] = 0;
            }
            return;
        }
        if (heights[p] == 0 || keys[p] != key) return;
        if (!expired(p)) missing[count++] = (short) p;
    }

    private boolean expired(int p) {
        // Never refresh the clock from a fallback, including repeated jobs on a paused tick.
        long age = tick - observed[p];
        if (age < 0 || age >= HOLD + fadeLimit(heights[p])) {
            heights[p] = 0;
            return true;
        }
        return false;
    }

    int missingCount() { return count; }
    int chunkX(int i) { return (int) (keys[missing[i]] >> 32); }
    int chunkZ(int i) { return (int) keys[missing[i]]; }
    int height(int i) { return heights[missing[i]]; }

    // A summit can lift a node by at most its height above sea level.
    // Even Y704 therefore expires after the hold plus at most 641 ticks.
    private static long fadeLimit(int height) {
        return Math.max(FADE, height - (int) CloudGeometry.SEA_Y);
    }

    long fadeAge(int i) {
        return Math.max(0, tick - observed[missing[i]] - HOLD);
    }

    static double fade(double floor, double measured, long age) {
        // Keep the usual four-rebuild fade for small differences, even atop
        // a high plateau. Limit larger losses to one block per elapsed tick.
        double excess = floor - measured;
        return Math.max(measured, floor - Math.min(age, excess * age / FADE));
    }
}

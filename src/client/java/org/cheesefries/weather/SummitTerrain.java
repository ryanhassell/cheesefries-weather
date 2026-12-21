package org.cheesefries.weather;

import org.realisticworldgen.client.clouds.GroundSnapshot;
import org.realisticworldgen.client.clouds.SceneSnapshot;
import org.realisticworldgen.client.clouds.gpu.CloudWorker;
import org.realisticworldgen.planet.atmosphere.CloudGeometry;

import java.util.Arrays;

/** One bounded window of real summit observations, shared by a mesher's tiles and layers. */
final class SummitTerrain {
    private static final int SIDE = 2 * GroundSnapshot.MAX_RADIUS_CHUNKS + 1;
    private static final long HOLD = CloudWorker.DIRTY_FLOOR_TICKS;
    private static final long FADE = 4 * HOLD;
    private final long[] keys = new long[SIDE * SIDE];
    private final long[] observed = new long[SIDE * SIDE];
    private final short[] heights = new short[SIDE * SIDE];
    private final short[] missing = new short[SIDE * SIDE];
    private int count;
    private long source, tick;
    private int minX, minZ, side;

    void begin(SceneSnapshot scene) {
        count = 0;
        GroundSnapshot g = scene.ground();
        int x = g.minChunkX(), z = g.minChunkZ();
        int size = g.knownChunks() == 0 ? 0 : g.side();
        if (side != 0 && (size == 0 || source != scene.sourceId() || scene.gameTick() < tick
                || x >= minX + side || z >= minZ + side || minX >= x + size || minZ >= z + size)) {
            Arrays.fill(heights, (short) 0);
        }
        source = scene.sourceId();
        tick = scene.gameTick();
        minX = x;
        minZ = z;
        side = size;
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
            } else {
                heights[p] = 0;
            }
            return;
        }
        if (heights[p] == 0 || keys[p] != key) return;
        // Never refresh the clock from a fallback, including repeated jobs on a paused tick.
        long age = tick - observed[p];
        if (age < 0 || age >= HOLD + FADE) {
            heights[p] = 0;
            return;
        }
        missing[count++] = (short) p;
    }

    int missingCount() { return count; }
    int chunkX(int i) { return (int) (keys[missing[i]] >> 32); }
    int chunkZ(int i) { return (int) keys[missing[i]]; }
    int height(int i) { return heights[missing[i]]; }

    double weight(int i) {
        long age = tick - observed[missing[i]];
        return age <= HOLD ? 1 : 1 - (age - HOLD) / (double) FADE;
    }
}

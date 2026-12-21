package org.cheesefries.weather;

import org.realisticworldgen.client.clouds.GroundSnapshot;
import org.realisticworldgen.client.clouds.SceneSnapshot;
import org.realisticworldgen.client.clouds.SkyTileGrid;
import org.realisticworldgen.client.clouds.SkyTileGrid.TileKey;
import org.realisticworldgen.client.clouds.gpu.CloudWorker;
import org.realisticworldgen.client.clouds.map.CloudMap;
import org.realisticworldgen.client.clouds.map.MapLevels;
import org.realisticworldgen.planet.atmosphere.CloudGeometry;

import java.util.Arrays;
import java.util.LinkedHashMap;

/** Worker-local clearance for the two persistent deck meshers. Never write terrain into the moving map. */
public final class SummitClearance {
    // Half the source spacing protects the corners of a 16-block peak even
    // when the mesh centre sits another six blocks beyond the summit.
    private static final int STEP = (int) SceneSnapshot.NEAR_SPACING / 2;
    private static final int N = SkyTileGrid.TILE / STEP + 1;
    private static final int CELLS = CloudMap.tileCells(0);
    private static final double CELL = CloudMap.cellSize(0);
    private static final int MAX_JOIN_DEPTH = 96 / 4; // Map heights use four-block units.
    private static final double DATUM = CloudGeometry.SEA_Y + CloudGeometry.CLEARANCE;
    private final double[] grid = new double[N * N];
    private final LinkedHashMap<TileKey, Long> applied = new LinkedHashMap<>();
    private final int[] original = new int[CELLS * CELLS];
    private TileKey active;

    /** The terrain capture belongs to one job. Retain only the small reusable height grid. */
    public void prepare(SceneSnapshot scene, TileKey key) {
        active = null;
        if (scene == null || key == null) return;
        GroundSnapshot ground = scene.ground();
        if (ground.knownChunks() == 0) return;
        var drift = scene.view().drift(key.group());
        double x = key.tx() * (double) SkyTileGrid.TILE + drift.x();
        double z = key.tz() * (double) SkyTileGrid.TILE + drift.z();
        // The finished mesh follows the wind before the next rebuild is allowed.
        // Test its path, rather than permanently carrying a peak in cloud space.
        double vx = scene.wind(key.group(), 0) * CloudWorker.DIRTY_FLOOR_TICKS;
        double vz = scene.wind(key.group(), 1) * CloudWorker.DIRTY_FLOOR_TICKS;
        double len2 = vx * vx + vz * vz;
        double west = x + Math.min(0, vx), east = x + Math.max(0, vx);
        double north = z + Math.min(0, vz), south = z + Math.max(0, vz);
        // Read each candidate chunk once, projecting only elevated terrain onto nearby nodes.
        int r = CloudRelief.OUTER;
        int x0 = Math.max(ground.minChunkX(), (int) Math.ceil((west - r - 8) / 16));
        int z0 = Math.max(ground.minChunkZ(), (int) Math.ceil((north - r - 8) / 16));
        int x1 = Math.min(ground.minChunkX() + ground.side() - 1, (int) Math.floor((east + SkyTileGrid.TILE + r - 8) / 16));
        int z1 = Math.min(ground.minChunkZ() + ground.side() - 1, (int) Math.floor((south + SkyTileGrid.TILE + r - 8) / 16));
        if (x0 > x1 || z0 > z1) return;
        Arrays.fill(grid, DATUM);
        for (int cz = z0; cz <= z1; cz++) for (int cx = x0; cx <= x1; cx++) {
            double wx = cx * 16.0 + 8, wz = cz * 16.0 + 8;
            double y = ground.groundY(wx, wz);
            if (!(y > CloudGeometry.SEA_Y) || y > CloudGeometry.TOP_Y + 1) continue;
            int from = Math.max(0, (int) Math.ceil((wx - east - r) / STEP));
            int to = Math.min(N - 1, (int) Math.floor((wx - west + r) / STEP));
            for (int j = Math.max(0, (int) Math.ceil((wz - south - r) / STEP)); j < N && j * STEP <= wz - north + r; j++) {
                double dz = wz - z - j * STEP;
                for (int i = from; i <= to; i++) {
                    double dx = wx - x - i * STEP;
                    int n = j * N + i;
                    if (grid[n] >= y + CloudGeometry.CLEARANCE) continue;
                    double t = len2 > 0 ? Math.clamp((dx * vx + dz * vz) / len2, 0, 1) : 0;
                    double rx = dx - vx * t, rz = dz - vz * t;
                    grid[n] = CloudRelief.lift(grid[n], DATUM, y, rx * rx + rz * rz);
                    if (grid[n] > DATUM) active = key;
                }
            }
        }
    }


    /** Test the changed terrain even on a held weather tick, when the map itself never becomes dirty. */
    public boolean changed(SceneSnapshot scene, TileKey key, CloudMap map) {
        prepare(scene, key);
        long drawn = applied.getOrDefault(key, 0L);
        if (active == null) return drawn != 0;
        int level = (int) (drawn & 3);
        return scan(key, level, null, map) != drawn;
    }

    /** Called on the detached words only. A coarse voxel must clear the highest fine cell it covers. */
    public int[] adjust(TileKey key, int[] words) {
        if (!key.equals(active)) {
            applied.remove(key);
            return words;
        }
        int level = 0;
        while (level < CloudMap.LEVELS - 1 && (CELLS * CELLS >> (2 * level)) > words.length) level++;
        System.arraycopy(words, 0, original, 0, words.length);
        long signature = scan(key, level, words, null);
        if (signature != 0) join(words, CELLS >> level, level);
        if (signature == 0) applied.remove(key);
        else applied.put(key, signature);
        // MAP jobs are sliced. Entries for tiles outside later slices cannot grow without bound.
        if (applied.size() > 128) applied.pollFirstEntry();
        return words;
    }

    private long scan(TileKey key, int level, int[] words, CloudMap map) {
        int side = CELLS >> level, step = 1 << level;
        long hash = 0;
        for (int j = 0; j < side; j++) for (int i = 0; i < side; i++) {
            int p = j * side + i;
            int w = words == null ? map.wordAt(key.group(), level, key.tx() * side + i, key.tz() * side + j) : words[p];
            if (!MapLevels.isOn(w)) continue;
            double floor = DATUM;
            for (int z = j * step; z < (j + 1) * step; z++)
                for (int x = i * step; x < (i + 1) * step; x++) floor = Math.max(floor, height(x, z));
            if (floor <= DATUM) continue;
            // Leave room for 16 blocks of underside detail and four of rounding.
            // Avoid putting three stale decks on the same face above a peak.
            int base = MapLevels.quantise(CloudMap.toUnits(floor - 20 + key.group() * 8), level);
            if (base <= MapLevels.base(w)) continue;
            int top = Math.max(MapLevels.top(w), base + Math.max(2, MapLevels.layerUnits(level)));
            if (words != null) words[p] = MapLevels.withHeights(w, base, top);
            hash = hash * 1000003 + 256L * p + base;
        }
        return (hash << 2) | level;
    }

    // A raised underside can leave a slit above its lower neighbour. Test the
    // original slabs for connectivity so a repaired top cannot spread the lift.
    private void join(int[] words, int side, int level) {
        // Allow 16 blocks for the pillow relief in B, or one coarse layer.
        int overlap = Math.max(4, MapLevels.layerUnits(level));
        for (int p = 0; p < words.length; p++) {
            int base = MapLevels.base(words[p]);
            if (base <= MapLevels.base(original[p])) continue;
            int x = p % side;
            if (x > 0) extend(words, p, p - 1, base, overlap);
            if (x + 1 < side) extend(words, p, p + 1, base, overlap);
            if (p >= side) extend(words, p, p - side, base, overlap);
            if (p + side < words.length) extend(words, p, p + side, base, overlap);
        }
    }

    private void extend(int[] words, int p, int q, int base, int overlap) {
        int w = words[q], lower = MapLevels.base(w);
        if (!MapLevels.isOn(w) || lower >= base) return;
        // Keep separate decks and existing overlaps of at least eight blocks.
        int oldTop = MapLevels.top(original[q]);
        if (oldTop <= MapLevels.base(original[p]) || MapLevels.top(original[p]) <= MapLevels.base(original[q])
                || oldTop >= base + 2) return;
        // B also cuts into the tops of deeper slabs. Allow an extra step of
        // relief, capped at 96 blocks total. Avoid walls over isolated cliffs.
        int rise = base - lower;
        if (rise >= MAX_JOIN_DEPTH) return;
        int top = Math.min(base + Math.max(overlap, rise), lower + MAX_JOIN_DEPTH);
        if (top > MapLevels.top(w)) words[q] = MapLevels.withHeights(w, lower, top);
    }

    private double height(int i, int j) {
        double x = (i + .5) * CELL / STEP, z = (j + .5) * CELL / STEP;
        int a = (int) x, b = (int) z, p = b * N + a;
        double fx = x - a, fz = z - b;
        return (1 - fz) * (grid[p] + fx * (grid[p + 1] - grid[p]))
                + fz * (grid[p + N] + fx * (grid[p + N + 1] - grid[p + N]));
    }
}

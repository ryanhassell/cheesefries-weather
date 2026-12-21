package org.cheesefries.weather;

import org.realisticworldgen.client.clouds.GroundSnapshot;
import org.realisticworldgen.client.clouds.LodPolicy;
import org.realisticworldgen.client.clouds.SceneSnapshot;
import org.realisticworldgen.client.clouds.SkyTileGrid;
import org.realisticworldgen.client.clouds.SkyTileGrid.TileKey;
import org.realisticworldgen.client.clouds.gpu.CloudWorker;
import org.realisticworldgen.client.clouds.map.CloudMap;
import org.realisticworldgen.client.clouds.map.MapLevels;
import org.realisticworldgen.client.clouds.source.AtmosphereCloudSource;
import org.realisticworldgen.client.clouds.style.b.PuffyVoxeliser;
import org.realisticworldgen.planet.atmosphere.CloudGeometry;

import java.util.Arrays;
import java.util.BitSet;
import java.util.LinkedHashMap;

/** Worker-local clearance for the two persistent deck meshers. Never write terrain into the moving map. */
public final class SummitClearance {
    // Half the source spacing protects the corners of a 16-block peak even
    // when the mesh centre sits another six blocks beyond the summit.
    private static final int STEP = (int) SceneSnapshot.NEAR_SPACING / 2;
    // Include one cell of the coarsest map beyond every tile edge.
    private static final int PAD = (int) Math.ceil(CloudMap.cellSize(CloudMap.LEVELS - 1) / STEP);
    private static final int SPAN = SkyTileGrid.TILE + 2 * PAD * STEP;
    private static final int N = SPAN / STEP + 1;
    private static final int CELLS = CloudMap.tileCells(0);
    private static final double CELL = CloudMap.cellSize(0);
    private static final int MAX_JOIN_DEPTH = 128 / 4; // Map heights use four-block units.
    private static final int MAX_MIXED_DEPTH = 192 / 4;
    private static final double COARSE_RANGE = PuffyVoxeliser.LOD_DIST[0] * LodPolicy.HYSTERESIS;
    private static final double DATUM = CloudGeometry.SEA_Y + CloudGeometry.CLEARANCE;
    // The low three bits identify the mesher and level even on an unchanged deck.
    private static final int MODIFIED = 8;
    private final SummitTerrain terrain = new SummitTerrain();
    private final double[] measured = new double[N * N];
    private final double[] grid = new double[N * N];
    private final LinkedHashMap<TileKey, Long> applied = new LinkedHashMap<>();
    private final int[] original = new int[CELLS * CELLS];
    private final BitSet edgeJoins = new BitSet(CELLS * CELLS);
    private TileKey active;
    private boolean elevated;
    private int minI, minJ, maxI, maxJ;
    private double cameraX, cameraZ;

    /** Never retain the scene or read terrain outside the current capture. */
    public void prepare(SceneSnapshot scene, TileKey key) {
        active = null;
        if (scene == null || key == null) return;
        if (!terrain.begin(scene)) return;
        elevated = (scene.sourceId() >>> 48) == (AtmosphereCloudSource.ID_SIGNATURE >>> 48);
        GroundSnapshot ground = scene.ground();
        boolean missingWindow = ground.knownChunks() == 0;
        var drift = scene.view().drift(key.group());
        cameraX = scene.view().camX() - drift.x() - key.tx() * (double) SkyTileGrid.TILE;
        cameraZ = scene.view().camZ() - drift.z() - key.tz() * (double) SkyTileGrid.TILE;
        double x = key.tx() * (double) SkyTileGrid.TILE + drift.x() - PAD * STEP;
        double z = key.tz() * (double) SkyTileGrid.TILE + drift.z() - PAD * STEP;
        // The finished mesh follows the wind before the next rebuild is allowed.
        // Test its path, rather than permanently carrying a peak in cloud space.
        double vx = scene.wind(key.group(), 0) * CloudWorker.DIRTY_FLOOR_TICKS;
        double vz = scene.wind(key.group(), 1) * CloudWorker.DIRTY_FLOOR_TICKS;
        double west = x + Math.min(0, vx), east = x + Math.max(0, vx);
        double north = z + Math.min(0, vz), south = z + Math.max(0, vz);
        // Read each candidate chunk once, projecting only elevated terrain onto nearby nodes.
        int r = CloudRelief.OUTER;
        int x0 = (int) Math.ceil((west - r - 8) / 16);
        int z0 = (int) Math.ceil((north - r - 8) / 16);
        int x1 = (int) Math.floor((east + SPAN + r - 8) / 16);
        int z1 = (int) Math.floor((south + SPAN + r - 8) / 16);
        terrain.includeDepartures(x0, z0, x1, z1);
        x0 = Math.max(ground.minChunkX(), x0);
        z0 = Math.max(ground.minChunkZ(), z0);
        x1 = Math.min(ground.minChunkX() + ground.side() - 1, x1);
        z1 = Math.min(ground.minChunkZ() + ground.side() - 1, z1);
        if ((x0 > x1 || z0 > z1) && terrain.missingCount() == 0) return;
        Arrays.fill(grid, DATUM);
        minI = minJ = N;
        maxI = maxJ = -1;
        for (int cz = z0; cz <= z1; cz++) for (int cx = x0; cx <= x1; cx++) {
            double wx = cx * 16.0 + 8, wz = cz * 16.0 + 8;
            double y = missingWindow ? Double.NaN : ground.groundY(wx, wz);
            terrain.observe(cx, cz, y);
            if (y > CloudGeometry.SEA_Y && y <= CloudGeometry.TOP_Y + 1)
                project(key, x, z, vx, vz, wx, wz, y, 0);
        }
        if (terrain.missingCount() == 0) return;

        // Fade only the excess above surviving terrain. Always blend against the
        // same real grid so overlapping missing peaks cannot reinforce each other.
        System.arraycopy(grid, 0, measured, 0, grid.length);
        for (int k = 0; k < terrain.missingCount(); k++) {
            project(key, x, z, vx, vz, terrain.chunkX(k) * 16.0 + 8, terrain.chunkZ(k) * 16.0 + 8,
                    terrain.height(k), terrain.fadeAge(k));
        }
    }

    private void project(TileKey key, double x, double z, double vx, double vz, double wx, double wz,
                         double y, long fadeAge) {
        int r = CloudRelief.OUTER;
        double len2 = vx * vx + vz * vz;
        double west = x + Math.min(0, vx), east = x + Math.max(0, vx);
        double north = z + Math.min(0, vz), south = z + Math.max(0, vz);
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
                double floor = CloudRelief.lift(grid[n], DATUM, y, rx * rx + rz * rz);
                if (fadeAge > 0) floor = SummitTerrain.fade(floor, measured[n], fadeAge);
                if (floor <= grid[n]) continue;
                if (grid[n] == DATUM) {
                    minI = Math.min(minI, i);
                    maxI = Math.max(maxI, i);
                    minJ = Math.min(minJ, j);
                    maxJ = Math.max(maxJ, j);
                }
                grid[n] = floor;
                active = key;
            }
        }
    }


    /** Test the changed terrain even on a held weather tick, when the map itself never becomes dirty. */
    public boolean changed(SceneSnapshot scene, TileKey key, CloudMap map) {
        prepare(scene, key);
        long drawn = applied.getOrDefault(key, 0L);
        if (active == null) return (drawn & MODIFIED) != 0;
        int level = (int) (drawn & 3);
        return scan(key, level, null, map, (drawn & 4) != 0) != drawn;
    }

    /** Called on the detached words only. A coarse voxel must clear the highest fine cell it covers. */
    public int[] adjust(TileKey key, int[] words) {
        return adjust(key, words, null);
    }

    public int[] adjust(TileKey key, int[] words, CloudMap map) {
        return adjust(key, words, map, false);
    }

    public int[] adjust(TileKey key, int[] words, CloudMap map, boolean puffy) {
        if (!key.equals(active)) {
            applied.remove(key);
            return words;
        }
        int level = 0;
        while (level < CloudMap.LEVELS - 1 && (CELLS * CELLS >> (2 * level)) > words.length) level++;
        edgeJoins.clear();
        long signature = scan(key, level, words, map, puffy);
        if ((signature & MODIFIED) != 0) join(words, CELLS >> level, level);
        if (signature == 0) applied.remove(key);
        else applied.put(key, signature);
        // MAP jobs are sliced. Entries for tiles outside later slices cannot grow without bound.
        if (applied.size() > 128) applied.pollFirstEntry();
        return words;
    }

    private int liftedBase(int group, int level, int i, int j) {
        int step = 1 << level;
        double floor = DATUM;
        for (int z = j * step; z < (j + 1) * step; z++)
            for (int x = i * step; x < (i + 1) * step; x++) floor = Math.max(floor, height(x, z));
        if (floor <= DATUM) return 0;
        if (elevated) floor = CloudAltitude.display(floor);
        // Room for underside detail and rounding. Keep stale groups on distinct faces.
        return MapLevels.quantise(CloudMap.toUnits(floor - 20 + group * 8), level);
    }

    // The adjacent B tile can retain one coarser level down to its hysteresis
    // threshold. Use the camera in cloud space so a drifting grid tests the
    // correct edge. Do not depend on which tile the worker builds first.
    private boolean mayCoarsen(int i, int j, int side) {
        double across, along;
        if (i < 0 || i == side) {
            across = i < 0 ? cameraX : SkyTileGrid.TILE - cameraX;
            along = cameraZ;
        } else {
            across = j < 0 ? cameraZ : SkyTileGrid.TILE - cameraZ;
            along = cameraX;
        }
        double outside = Math.max(0, Math.max(-along, along - SkyTileGrid.TILE));
        return across > 0 && across * across + outside * outside > COARSE_RANGE * COARSE_RANGE;
    }

    private int edgeTop(CloudMap map, TileKey key, int level, int i, int j, int w, int base, boolean puffy) {
        int side = CELLS >> level;
        int x = key.tx() * side + i, z = key.tz() * side + j;
        int raised = liftedBase(key.group(), level, i, j);
        // Only the first B transition falls inside the terrain capture. It is
        // 0 to 1 normally and 1 to 2 on Low. A parent uses the highest of its
        // four children, including terrain one cell back from the seam.
        int parent = puffy && level < 2 && mayCoarsen(i, j, side)
                ? liftedBase(key.group(), level + 1, i >> 1, j >> 1) : 0;
        if (Math.max(raised, parent) <= base) return 0;
        int other = map.wordAt(key.group(), level, x, z);
        if (!MapLevels.isOn(other) || MapLevels.top(w) <= MapLevels.base(other)
                || MapLevels.top(other) <= MapLevels.base(w)) return 0;
        if (parent > raised && parent >= MapLevels.base(other) && parent - base < MAX_JOIN_DEPTH) {
            // Arithmetic shift also selects the correct parent west/north of zero.
            int coarse = map.wordAt(key.group(), level + 1, x >> 1, z >> 1);
            if (MapLevels.isOn(coarse) && parent >= MapLevels.base(coarse)) {
                // Leave room for relief on both faces and coarse voxel rounding.
                return Math.min(base + MAX_MIXED_DEPTH, parent + (parent - base) + 32 / 4);
            }
        }
        if (raised <= base || raised < MapLevels.base(other)) return 0;
        // B carves the upper surface as well as the underside. At a steep
        // tile boundary leave one relief margin beyond the normal depth cap.
        int overlap = Math.max(4, MapLevels.layerUnits(level));
        return joinedTop(other, w, raised, base, overlap, puffy ? overlap : 0);
    }

    private long scan(TileKey key, int level, int[] words, CloudMap map, boolean puffy) {
        int side = CELLS >> level;
        // Bilinear interpolation reaches one node past each raised point. Include
        // two more cells for the adjacent tile's coarse parent at a mixed seam.
        int cell = (int) CloudMap.cellSize(level);
        int x0 = Math.max(0, Math.floorDiv((minI - PAD - 1) * STEP, cell) - 2);
        int z0 = Math.max(0, Math.floorDiv((minJ - PAD - 1) * STEP, cell) - 2);
        int x1 = Math.min(side - 1, Math.floorDiv((maxI - PAD + 1) * STEP, cell) + 2);
        int z1 = Math.min(side - 1, Math.floorDiv((maxJ - PAD + 1) * STEP, cell) + 2);
        long hash = 0;
        boolean modified = false;
        for (int j = z0; j <= z1; j++) for (int i = x0; i <= x1; i++) {
            int p = j * side + i;
            int w = words == null ? map.wordAt(key.group(), level, key.tx() * side + i, key.tz() * side + j) : words[p];
            if (!MapLevels.isOn(w)) continue;
            int base = Math.max(MapLevels.base(w), liftedBase(key.group(), level, i, j));
            int top = MapLevels.top(w);
            if (base > MapLevels.base(w)) top = Math.max(top, base + Math.max(2, MapLevels.layerUnits(level)));
            if (map != null) {
                if (i == 0) top = Math.max(top, edgeTop(map, key, level, -1, j, w, base, puffy));
                if (i == side - 1) top = Math.max(top, edgeTop(map, key, level, side, j, w, base, puffy));
                if (j == 0) top = Math.max(top, edgeTop(map, key, level, i, -1, w, base, puffy));
                if (j == side - 1) top = Math.max(top, edgeTop(map, key, level, i, side, w, base, puffy));
            }
            if (base == MapLevels.base(w) && top == MapLevels.top(w)) continue;
            if (words != null) {
                if (!modified) System.arraycopy(words, 0, original, 0, words.length);
                words[p] = MapLevels.withHeights(w, base, top);
                // A seam-only change also moves B's pillow underside. Join the
                // inward face once, without propagating later repairs.
                if (base == MapLevels.base(w)) edgeJoins.set(p);
            }
            modified = true;
            hash = hash * 1000003 + 65536L * p + 256L * base + top;
        }
        // Recheck terrain with the same mesher and resolution on later MAP jobs.
        return (hash << 4) | (modified ? MODIFIED : 0) | (puffy ? 4 : 0) | level;
    }

    // A raised underside can leave a slit above its lower neighbour. Test the
    // original slabs for connectivity so a repaired top cannot spread the lift.
    private void join(int[] words, int side, int level) {
        // Allow 16 blocks for the pillow relief in B, or one coarse layer.
        int overlap = Math.max(4, MapLevels.layerUnits(level));
        for (int p = 0; p < words.length; p++) {
            int base = MapLevels.base(words[p]);
            if (base <= MapLevels.base(original[p]) && !edgeJoins.get(p)) continue;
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
        if (base - lower <= overlap && MapLevels.top(original[q]) >= base + 2) return;
        int top = joinedTop(original[p], original[q], base, lower, overlap, 0);
        if (top > MapLevels.top(w)) words[q] = MapLevels.withHeights(w, lower, top);
    }

    private static int joinedTop(int upperWord, int lowerWord, int base, int lower, int overlap, int extra) {
        int oldTop = MapLevels.top(lowerWord);
        if (oldTop <= MapLevels.base(upperWord) || MapLevels.top(upperWord) <= MapLevels.base(lowerWord)) return 0;
        int rise = base - lower;
        if (rise >= MAX_JOIN_DEPTH) return 0;
        // At steep steps B cuts into both faces. Allow for the step as well
        // as the pillow underside, bounded to avoid tall walls under cliffs.
        int margin = rise <= overlap ? overlap : rise + overlap;
        return Math.min(base + margin, lower + MAX_JOIN_DEPTH + extra);
    }

    private double height(int i, int j) {
        double x = PAD + (i + .5) * CELL / STEP, z = PAD + (j + .5) * CELL / STEP;
        int a = (int) x, b = (int) z, p = b * N + a;
        double fx = x - a, fz = z - b;
        return (1 - fz) * (grid[p] + fx * (grid[p + 1] - grid[p]))
                + fz * (grid[p + N] + fx * (grid[p + N + 1] - grid[p + N]));
    }
}

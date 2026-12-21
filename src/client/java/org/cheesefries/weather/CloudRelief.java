package org.cheesefries.weather;

import org.realisticworldgen.client.clouds.CloudSource;
import org.realisticworldgen.client.clouds.GroundSnapshot;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.SceneSnapshot;
import org.realisticworldgen.client.clouds.source.AtmosphereCloudSource;
import org.realisticworldgen.planet.atmosphere.CloudGeometry;

/** Terrain between 64-block cloud samples can be much higher than either endpoint. */
public final class CloudRelief {
    private CloudRelief() {}

    // A peak at the centre of a 64-block cell is 45.25 blocks from each corner.
    // Keep its full height through 48, then taper to zero by 96. Read only the
    // loaded snapshot, never the level.
    private static final int INNER = (int) (SceneSnapshot.NEAR_SPACING * .75);
    static final int OUTER = 2 * INNER;

    public static void support(GroundSnapshot ground, double x, double z, LayerStack s) {
        support(ground, x, z, s, null, null);
    }

    public static void support(GroundSnapshot ground, double x, double z, LayerStack s,
                               CloudSource source, LayerStack lifted) {
        if (ground == null || ground.knownChunks() == 0 || !Double.isFinite(x) || !Double.isFinite(z)) return;
        boolean low = s.lowCover > 0 && s.lowType != LayerStack.FOG && s.lowType != LayerStack.NONE;
        boolean mid = s.midCover > 0;
        if (!low && !mid && !(s.highCover > 0)) return;
        double floor = bottom(s, low, mid);
        // Compare terrain in physical space. The ridge re-sample below comes back
        // from the same source already raised, so never add the lift to its input.
        boolean elevated = source instanceof CloudAltitude.Raised;
        if (elevated) floor = CloudAltitude.physical(floor);
        if (!(floor < CloudGeometry.TOP_Y + CloudGeometry.CLEARANCE)) return;
        int x0 = Math.max(ground.minChunkX(), (int) Math.ceil((x - OUTER - 8) / 16));
        int x1 = Math.min(ground.minChunkX() + ground.side() - 1, (int) Math.floor((x + OUTER - 8) / 16));
        if (x0 > x1) return;
        int z0 = Math.max(ground.minChunkZ(), (int) Math.ceil((z - OUTER - 8) / 16));
        int z1 = Math.min(ground.minChunkZ() + ground.side() - 1, (int) Math.floor((z + OUTER - 8) / 16));
        double datum = Math.min(floor, CloudGeometry.SEA_Y + CloudGeometry.CLEARANCE);
        boolean atmosphere = source instanceof AtmosphereCloudSource && lifted != null && lifted != s;
        // Upper layers depend on the nominal low slab even under clear low
        // skies. Keep the source's own estimate when local terrain is missing.
        double threshold = floor;
        if (atmosphere && !low) {
            double local = ground.groundY(x, z);
            if (Double.isFinite(local))
                threshold = Math.min(floor, Math.max(datum, local + CloudGeometry.CLEARANCE));
        }
        double raised = threshold;
        for (int j = z0; j <= z1; j++) {
            double dz = 16 * j + 8 - z;
            for (int i = x0; i <= x1; i++) {
                double dx = 16 * i + 8 - x;
                double d2 = dx * dx + dz * dz;
                if (d2 >= OUTER * OUTER) continue;
                double y = ground.groundY(16 * i + 8, 16 * j + 8);
                raised = lift(raised, datum, y, d2);
            }
        }
        if (raised <= threshold) return;
        // The atmosphere derives the entire stack from ground clearance.
        // Raising just the base loses the deck's depth in one step at a
        // summit chunk edge. Re-evaluate only the affected display nodes.
        if (atmosphere) {
            // Match LayerStack precision before the sampler rounds heights down.
            raised = (float) raised;
            source.layers(x, z, raised - CloudGeometry.CLEARANCE, lifted);
            alignHeights(s, lifted, low, mid);
            // Very tall peaks can still exceed the tropopause lid.
            floor = bottom(s, low, mid);
        }
        if (elevated) raised = CloudAltitude.display(raised);
        if (raised <= floor) return;
        // Preserve the existing top until the terrain reaches it. Respect the
        // minimum low-layer depths used by CloudGeometry without filling empty slabs.
        float base = (float) raised;
        boolean above = s.highCover > 0 && (!mid || s.highBaseY >= s.midTopY) && (!low || s.highBaseY >= s.lowTopY);
        boolean separated = low && mid && s.midBaseY >= s.lowTopY && !s.nimbostratus;
        if (low && base > s.lowBaseY) {
            float depth = Math.min(s.lowType == LayerStack.CUMULUS ? 10 : 8, s.lowTopY - s.lowBaseY);
            s.lowBaseY = base;
            s.lowTopY = Math.max(s.lowTopY, base + depth);
        }
        if (separated) base = Math.max(base, s.lowTopY);
        if (mid && base > s.midBaseY) {
            float depth = Math.min(20, s.midTopY - s.midBaseY);
            s.midBaseY = base;
            s.midTopY = Math.max(s.midTopY, base + depth);
        }
        if (above) {
            float top = mid ? s.midTopY : base;
            if (low) top = Math.max(top, s.lowTopY);
            if (top > s.highBaseY) {
                float depth = Math.min(20, s.highTopY - s.highBaseY);
                s.highBaseY = top;
                s.highTopY = Math.max(s.highTopY, top + depth);
            }
        }
    }

    private static float bottom(LayerStack s, boolean low, boolean mid) {
        if (!low) return mid ? s.midBaseY : s.highBaseY;
        return mid ? Math.min(s.lowBaseY, s.midBaseY) : s.lowBaseY;
    }

    // Retain the actual ground, fog, cloud types and covers. A missing
    // or incompatible sample falls through to the original clearance rule.
    private static void alignHeights(LayerStack s, LayerStack lifted, boolean low, boolean mid) {
        if (low && (lifted.lowType != s.lowType || !(lifted.lowCover > 0))) return;
        if (mid && !(lifted.midCover > 0)) return;
        if (s.highCover > 0 && !(lifted.highCover > 0)) return;
        if (low) {
            s.lowBaseY = lifted.lowBaseY;
            s.lowTopY = lifted.lowTopY;
        }
        if (mid) {
            s.midBaseY = lifted.midBaseY;
            s.midTopY = lifted.midTopY;
        }
        if (s.highCover > 0) {
            s.highBaseY = lifted.highBaseY;
            s.highTopY = lifted.highTopY;
        }
    }

    static double lift(double raised, double datum, double y, double d2) {
        // The highest free Y can be one above the highest buildable block.
        if (!(y + CloudGeometry.CLEARANCE > raised) || y > CloudGeometry.TOP_Y + 1 || d2 >= OUTER * OUTER) return raised;
        double t = d2 <= INNER * INNER ? 1 : (OUTER - Math.sqrt(d2)) / INNER;
        return Math.max(raised, datum + (y + CloudGeometry.CLEARANCE - datum) * t * t * (3 - 2 * t));
    }
}

package org.cheesefries.weather;

import org.realisticworldgen.client.clouds.GroundSnapshot;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.SceneSnapshot;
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
        if (ground == null || ground.knownChunks() == 0 || !Double.isFinite(x) || !Double.isFinite(z)) return;
        boolean low = s.lowCover > 0 && s.lowType != LayerStack.FOG && s.lowType != LayerStack.NONE;
        boolean mid = s.midCover > 0;
        if (!low && !mid && !(s.highCover > 0)) return;
        double floor = Math.min(low ? s.lowBaseY : Double.POSITIVE_INFINITY,
                mid ? s.midBaseY : Double.POSITIVE_INFINITY);
        if (!low && !mid) floor = s.highBaseY;
        if (!(floor < CloudGeometry.TOP_Y + CloudGeometry.CLEARANCE)) return;
        int x0 = Math.max(ground.minChunkX(), (int) Math.ceil((x - OUTER - 8) / 16));
        int x1 = Math.min(ground.minChunkX() + ground.side() - 1, (int) Math.floor((x + OUTER - 8) / 16));
        if (x0 > x1) return;
        int z0 = Math.max(ground.minChunkZ(), (int) Math.ceil((z - OUTER - 8) / 16));
        int z1 = Math.min(ground.minChunkZ() + ground.side() - 1, (int) Math.floor((z + OUTER - 8) / 16));
        double datum = Math.min(floor, CloudGeometry.SEA_Y + CloudGeometry.CLEARANCE);
        double raised = floor;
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

    static double lift(double raised, double datum, double y, double d2) {
        // The highest free Y can be one above the highest buildable block.
        if (!(y + CloudGeometry.CLEARANCE > raised) || y > CloudGeometry.TOP_Y + 1 || d2 >= OUTER * OUTER) return raised;
        double t = d2 <= INNER * INNER ? 1 : (OUTER - Math.sqrt(d2)) / INNER;
        return Math.max(raised, datum + (y + CloudGeometry.CLEARANCE - datum) * t * t * (3 - 2 * t));
    }
}

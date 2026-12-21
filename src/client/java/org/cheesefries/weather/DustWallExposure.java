package org.cheesefries.weather;

import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AirBudget;

public final class DustWallExposure {
    private static final int CREST = 110;

    private DustWallExposure() {}

    public static boolean reachesSnow(double y, int top) {
        // GroundParticle.tint starts at floor(y - .2) and searches down 26 blocks.
        return y >= top + 1.0 && Math.floor(y - .2) - top <= 26;
    }

    public static double crestShare(double height) {
        return AirBudget.fade(height, CREST, 130);
    }

    public static double at(Air.State state, double x, double z, double dx, double dz,
                            double ground, double strength) {
        if (strength <= 0) return 0;
        // DustWallLook.edgeDensity tapers the outer 30% of each half of a 420-block front.
        // The existing fog share already accounts for distance along the wind.
        double across = Math.abs((state.z - z) * dx - (state.x - x) * dz);
        double local = strength * AirBudget.fade(across, 147, 210);
        if (local == 0 || state.y <= ground + CREST) return local;

        // The sheets rise up to 110 blocks, with rolling billows reaching just under 130.
        // A loaded ridge can carry the curtains higher than the centre of the wall.
        if (LeafSurface.loaded(state.level, state.x, state.z)) {
            int top = state.top((int) Math.floor(state.x), (int) Math.floor(state.z));
            ground = Math.max(ground, top + 1.0);
        }
        return local * crestShare(state.y - ground);
    }
}

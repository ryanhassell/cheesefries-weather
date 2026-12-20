package org.cheesefries.weather;

import org.realisticworldgen.client.Air;

/** Client tick history for one camera. The current bed survey always owns the target. */
public final class WaterTransition {
    private final float[] color = new float[3];
    private boolean wet, holding;
    private long lastWet;
    private double x, y, z, murk, cast;

    public void clear() {
        wet = holding = false;
    }

    // Called after WaterLight surveys, before AirSky eases the two optical strengths or clears them in air.
    public boolean tick(Air.State state, boolean arrival, double previousMurk, double previousCast, float[] tint) {
        if (!state.underwater) {
            if (wet) {
                murk = previousMurk;
                cast = previousCast;
                holding = true;
                wet = false;
            }
            if (holding && !nearSurface(state)) holding = false;
            return false;
        }

        boolean resume = holding && !arrival && nearSurface(state);
        // With no previous cast there is no visible hue to interpolate. A clear survey
        // may still hold an older tint array or the zeroed array from startup.
        if (arrival || (!wet && !resume) || state.time < lastWet || (resume ? cast : previousCast) <= .001) {
            System.arraycopy(tint, 0, color, 0, 3);
        } else if (state.time != lastWet) {
            // Match the normal 20-tick bed survey interval. Use one fraction across RGB.
            float span = 0;
            for (int i = 0; i < 3; i++) span = Math.max(span, Math.abs(tint[i] - color[i]));
            float fraction = span > 1f / 32 ? (1f / 32) / span : 1;
            for (int i = 0; i < 3; i++) color[i] += fraction * (tint[i] - color[i]);
        }
        x = state.x;
        y = state.y;
        z = state.z;
        lastWet = state.time;
        wet = true;
        holding = false;
        return resume;
    }

    // Allow up to four ticks above the water in the same one-block neighborhood.
    private boolean nearSurface(Air.State state) {
        double dx = state.x - x, dy = state.y - y, dz = state.z - z;
        return state.time > lastWet && state.time - lastWet <= 5 && dx * dx + dy * dy + dz * dz <= 1;
    }

    public double resumeMurk(double target) { return Math.min(murk, target); }
    public double resumeCast(double target) { return Math.min(cast, target); }
    public float tint(int channel, float original) { return wet ? color[channel] : original; }
}

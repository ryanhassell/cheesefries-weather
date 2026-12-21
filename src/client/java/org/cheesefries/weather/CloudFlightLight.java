package org.cheesefries.weather;

import org.realisticworldgen.client.clouds.CloudPalette;
import org.realisticworldgen.client.clouds.HazeModel;
import org.realisticworldgen.client.clouds.gpu.CloudFrameValues;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;

/** Keep one missing window from relighting every cloud face in the same frame. */
public final class CloudFlightLight {
    // A full change takes at most 16 ticks after the first missed tick.
    private static final float STEP = 1f / 16;
    private boolean tracked, covered, easing;
    private long source, generation, tick;
    private double x, y, z;
    private float shown, raw;

    public void clear() {
        tracked = easing = false;
    }

    public float update(float darkness, AtmosphereNow now, double eyeX, double eyeY, double eyeZ) {
        if (!now.ready() || !(now.staleFactor() > 0) || !Double.isFinite(eyeX)
                || !Double.isFinite(eyeY) || !Double.isFinite(eyeZ)) {
            clear();
            return darkness;
        }
        long dt = now.gameTime() - tick;
        double dx = eyeX - x, dy = eyeY - y, dz = eyeZ - z;
        if (source != now.sourceId() || generation != now.generation() || dt < 0 || dt > 1
                || dx * dx + dy * dy + dz * dz > 64 * 64) clear();

        boolean local = SkyTravel.covered(now, eyeX, eyeZ);
        // Only a trusted, local observation can seed the history. A distant
        // storm clamped to the edge of a packet never enters the palette.
        if (!tracked && !local) return darkness;
        raw = darkness;
        float target = local ? darkness : 0;
        if (tracked && (easing || local != covered)) {
            if (dt == 0) return shown;
            boolean firstMiss = covered && !local;
            if (!firstMiss) shown = Math.clamp(target, shown - STEP, shown + STEP);
            easing = shown != target;
        } else {
            shown = target;
        }
        tracked = true;
        covered = local;
        source = now.sourceId();
        generation = now.generation();
        tick = now.gameTime();
        x = eyeX;
        y = eyeY;
        z = eyeZ;
        return shown;
    }

    // The router also uses the palette rain fraction for optical depth. Give
    // the independent flight haze limiter its exact, unmodified inputs.
    public void restoreHaze(CloudFrameValues frame, double underDeck) {
        if (!tracked || shown == raw) return;
        double rain = CloudPalette.lightRainFromSkyDarkness(raw);
        frame.inverseVisibility = (float) (1 / HazeModel.lengthBlocks(rain, underDeck));
        frame.hazeScaleHeight = (float) HazeModel.heightBlocks(rain);
    }
}

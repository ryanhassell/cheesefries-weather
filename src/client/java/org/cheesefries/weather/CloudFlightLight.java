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
    private float shown, raw, shownWet;

    public void clear() {
        tracked = easing = false;
    }

    public float palette(float darkness, AtmosphereNow now, double x, double y, double z) {
        float wet = CloudLook.wet(now);
        float shownLight = update(CloudLook.shade(darkness, wet), wet, now, x, y, z);
        raw = darkness; // keep the independent visibility calculation on the original sample
        return shownLight;
    }

    public float update(float darkness, AtmosphereNow now, double eyeX, double eyeY, double eyeZ) {
        return update(darkness, 0, now, eyeX, eyeY, eyeZ);
    }

    public void daylight(CloudFrameValues frame) {
        if (tracked) CloudLook.daylight(frame, shownWet);
    }

    float update(float darkness, float wet, AtmosphereNow now, double eyeX, double eyeY, double eyeZ) {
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
        float targetWet = local ? wet : 0;
        if (tracked && (easing || local != covered)) {
            if (dt == 0) return shown;
            boolean firstMiss = covered && !local;
            if (!firstMiss) {
                shown = Math.clamp(target, shown - STEP, shown + STEP);
                shownWet = Math.clamp(targetWet, shownWet - STEP, shownWet + STEP);
            }
            easing = shown != target || shownWet != targetWet;
        } else {
            shown = target;
            shownWet = targetWet;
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

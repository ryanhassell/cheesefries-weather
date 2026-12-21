package org.cheesefries.weather;

import org.realisticworldgen.client.clouds.gpu.CloudFrameValues;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;

/** Ease only the shader's aerial haze at a packet boundary under an existing deck. */
public final class CloudFlightHaze {
    private boolean tracked, covered, easing;
    private long source, generation, tick;
    private double x, y, z;
    private float inverse, height;

    public void clear() {
        tracked = easing = false;
    }

    public void update(CloudFrameValues frame, AtmosphereNow now, double eyeX, double eyeY, double eyeZ) {
        if (!now.ready() || !(now.staleFactor() > 0) || !Double.isFinite(eyeX)
                || !Double.isFinite(eyeY) || !Double.isFinite(eyeZ)) {
            clear();
            return;
        }
        long dt = now.gameTime() - tick;
        double dx = eyeX - x, dy = eyeY - y, dz = eyeZ - z;
        if (source != now.sourceId() || generation != now.generation() || dt < 0 || dt > 1
                || dx * dx + dy * dy + dz * dz > 64 * 64) clear();

        boolean local = SkyTravel.covered(now, eyeX, eyeZ);
        if (!tracked && !local) return; // Never seed a transition from a missing or distant window.
        if (tracked && (easing || local != covered)) {
            // Keep the trusted optical values through one lost tick. A repeated render
            // during that tick or a pause must not spend another step.
            boolean hold = dt == 0 || (covered && !local);
            float target = frame.inverseVisibility, scale = frame.hazeScaleHeight;
            frame.inverseVisibility = hold ? inverse : Math.clamp(target, inverse / 1.18f, inverse * 1.18f);
            frame.hazeScaleHeight = hold ? height : Math.clamp(scale, height / 1.09f, height * 1.09f);
            easing = frame.inverseVisibility != target || frame.hazeScaleHeight != scale;
        }
        inverse = frame.inverseVisibility;
        height = frame.hazeScaleHeight;
        tracked = true;
        covered = local;
        source = now.sourceId();
        generation = now.generation();
        tick = now.gameTime();
        x = eyeX;
        y = eyeY;
        z = eyeZ;
    }
}

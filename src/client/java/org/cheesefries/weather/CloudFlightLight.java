package org.cheesefries.weather;

import org.realisticworldgen.client.AtmosphereSkyMapping;
import org.realisticworldgen.client.clouds.CloudPalette;
import org.realisticworldgen.client.clouds.CloudStyleRouter;
import org.realisticworldgen.client.clouds.HazeModel;
import org.realisticworldgen.client.clouds.gpu.CloudFrameValues;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;

/** Keep one missing window from relighting every cloud face in the same frame. */
public final class CloudFlightLight {
    private static final float FULL_THUNDER = (float) AtmosphereSkyMapping.thunderLevel(1, false);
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
        daylight(frame, 0);
    }

    public void daylight(CloudFrameValues frame, float skyThunder) {
        if (!tracked) return;
        CloudLook.daylight(frame, shownWet);
        // The sky can already be under a thunderhead while the rain shaft
        // still misses the camera. Match its eased light during the handover.
        // Spare night and dark rain palettes. A dark wet deck has about
        // .40 red ambient. Keep 30% of the excess to retain sunlit relief.
        if (frame.styleId != CloudStyleRouter.STYLE_A || !(skyThunder > 0) || !(frame.topR > .40f)) return;
        float t = Math.min(1, skyThunder / FULL_THUNDER);
        float gain = 1 - t * t * (3 - 2 * t) * .70f * (frame.topR - .40f) / frame.topR;
        frame.topR *= gain;
        frame.topG *= gain;
        frame.topB *= gain;
        frame.sideR *= gain;
        frame.sideG *= gain;
        frame.sideB *= gain;
        frame.bottomR *= gain;
        frame.bottomG *= gain;
        frame.bottomB *= gain;
        frame.lightR *= gain;
        frame.lightG *= gain;
        frame.lightB *= gain;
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

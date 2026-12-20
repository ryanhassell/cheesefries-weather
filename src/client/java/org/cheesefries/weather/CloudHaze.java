package org.cheesefries.weather;

import org.realisticworldgen.client.clouds.CloudPalette;
import org.realisticworldgen.client.clouds.HazeModel;

/** Limit a single tick's change in the visibility length used by the cloud shader. */
public final class CloudHaze {
    private CloudHaze() {}

    public static double limit(double previous, double next, double darkness, double slider) {
        if (!(slider > 0) || previous == next) return next;
        double rain = CloudPalette.lightRainFromSkyDarkness(darkness);
        double clear = HazeModel.lengthBlocks(rain);
        double from = HazeModel.lengthBlocks(rain, previous * slider);
        double to = HazeModel.lengthBlocks(rain, next * slider);
        // For exp(-distance / length), a ratio of 1.18 changes the unsnapped
        // haze by at most .061, just under two of the shader's 32 steps.
        double length = Math.clamp(to, from / 1.18, from * 1.18);
        if (length == to) return next;
        double span = clear - HazeModel.lengthBlocks(rain, 1);
        return (clear - length) / (span * slider);
    }
}

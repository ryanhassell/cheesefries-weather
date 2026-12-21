package org.cheesefries.weather;

import org.realisticworldgen.client.AtmosphereSkyMapping;
import org.realisticworldgen.client.clouds.CloudPalette;
import org.realisticworldgen.client.clouds.HazeModel;

/** Keep the terrain and shader fog ramps continuous as cloud cover changes. */
public final class CloudHaze {
    private CloudHaze() {}

    /** On a covered jump, use the same gap as the terrain smoother. While the mesh is
     * unavailable, only clear if even a deck touching the camera cannot produce haze. */
    public static boolean outsideDeckHaze(AtmosphereSkyMapping.Input input, double base, double cover) {
        return arrivalCeiling(input, base, cover) == 0;
    }

    /** Highest haze the destination can support. With no mesh yet, a deck
     * touching the eye gives the upper bound for the known cover and light. */
    public static double arrivalCeiling(AtmosphereSkyMapping.Input input, double base, double cover) {
        if (!input.ready() || !Double.isFinite(input.skyDarkness()) || !Double.isFinite(cover)) return 1;
        double gap = base - input.cameraY();
        return AtmosphereSkyMapping.underDeckWeight(Double.isFinite(gap) ? gap : 0,
                cover, input.skyDarkness());
    }

    // WG eases the deck to 20 blocks and the other visibility limits to 24. Compare
    // their fractions on the same scale before taking the minimum. At two chunks,
    // reading a 12-block span as an 8-block span exaggerates the deck by 50%.
    public static double deckVisibility(double end, double range) {
        if (end >= range) return range;
        double span = range - AtmosphereSkyMapping.deckEnd(1, range);
        if (!(span > 0)) return end;
        double weight = Math.clamp((range - end) / span, 0, 1);
        return range - weight * (range - AtmosphereSkyMapping.visibilityEnd(0, range));
    }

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

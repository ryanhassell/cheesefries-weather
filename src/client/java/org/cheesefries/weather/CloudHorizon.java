package org.cheesefries.weather;

import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.planet.PlanetConfig.Topology;
import org.realisticworldgen.planet.atmosphere.AtmosMicrophysics;
import org.realisticworldgen.planet.atmosphere.FrameQuantizer;
import org.realisticworldgen.planet.atmosphere.WeatherFrame;
import org.realisticworldgen.planet.atmosphere.WeatherSample;

/** Keep the geometry of visible cloud when a packet contributes only a trace. */
public final class CloudHorizon {
    private CloudHorizon() {}

    // The sampler interpolates cover, but reads the nearest cell's type from only
    // one frame. NONE at the midpoint can otherwise turn a deck into loose puffs.
    public static byte fallback(byte type, WeatherSample sample, Object window, double x, double z) {
        if (type != LayerStack.CUMULUS || sample.lowType != LayerStack.NONE
                || !(sample.cloudLow > AtmosMicrophysics.CLOUD_TYPE_MIN + FrameQuantizer.COVER_STEP * .5)
                || sample.cloudConvective > 0 || !(window instanceof WeatherFrame f)) return type;
        int i = f.globalColumnOf(x) - f.originX(), j = f.globalRowOf(z) - f.originZ();
        if (f.topology() == Topology.WRAPPED) {
            i = Math.floorMod(i, f.globalCellsX());
            j = Math.floorMod(j, f.globalCellsZ());
        }
        if (i < 1 || i >= f.cellsX() - 1 || j < 1 || j >= f.cellsZ() - 1) return type;
        // Consult the immutable packet only for this ambiguous case. Keep
        // the existing fallback on mixed, foggy, or entirely untyped neighbourhoods.
        byte deck = type;
        float strongest = 0;
        for (int row = j - 1; row <= j + 1; row++) {
            for (int col = i - 1; col <= i + 1; col++) {
                byte cell = (byte) f.value(f.index(col, row), WeatherFrame.Field.LOW_TYPE);
                if (cell == LayerStack.NONE) continue;
                if (cell != LayerStack.STRATUS && cell != LayerStack.STRATOCUMULUS) return type;
                if (row == j && col == i) continue;
                float cover = f.value(f.index(col, row), WeatherFrame.Field.CLOUD_LOW);
                if (cover > strongest) {
                    strongest = cover;
                    deck = cell;
                }
            }
        }
        return deck;
    }

    // A missing layer inherits the other side's heights. Approach that same
    // limit continuously, keeping the normal two-cell blend for established layers.
    public static void overlap(LayerStack near, LayerStack far, double t, LayerStack out) {
        if (!near.nimbostratus && near.lowType == LayerStack.FOG && near.lowCover > 0 && far.lowCover > 0) {
            // The far packet has no fog flag. Its airborne slab must fade out
            // before the type flips, without inheriting fog density or ground Y.
            if (t < .5) {
                out.lowCover = (float) ((1 - 2 * t) * far.lowCover);
                out.lowBaseY = far.lowBaseY;
                out.lowTopY = far.lowTopY;
            } else {
                // TileColumns interpolates cover before picking a type. Leave
                // one coarse sample (256 blocks, a quarter of the standard
                // overlap) between the two kinds of cover. The near weight at
                // 3/4 is smoothstep(3/4) = 27/32. Fog top stays independent.
                out.lowCover = (float) (near.lowCover * Math.max(0, (32 * t - 27) / 5));
            }
        } else if (!near.nimbostratus && near.lowType != LayerStack.FOG) {
            double low = weight(near.lowCover, far.lowCover, t);
            if (low != t) {
                out.lowBaseY = mix(near.lowBaseY, far.lowBaseY, low);
                out.lowTopY = mix(near.lowTopY, far.lowTopY, low);
                out.lowType = low >= .5 ? near.lowType : far.lowType;
            }
        }
        if (!near.nimbostratus) {
            double mid = weight(near.midCover, far.midCover, t);
            if (mid != t) {
                out.midBaseY = mix(near.midBaseY, far.midBaseY, mid);
                out.midTopY = mix(near.midTopY, far.midTopY, mid);
            }
        }
        double high = weight(near.highCover, far.highCover, t);
        if (high != t) {
            out.highBaseY = mix(near.highBaseY, far.highBaseY, high);
            out.highTopY = mix(near.highTopY, far.highTopY, high);
        }
    }

    private static double weight(float near, float far, double t) {
        double threshold = AtmosMicrophysics.CLOUD_TYPE_MIN;
        if (!(near > 0 && far > 0) || near >= threshold && far >= threshold) return t;
        double a = t * Math.min(near, threshold);
        return a / (a + (1 - t) * Math.min(far, threshold));
    }

    private static float mix(float near, float far, double t) {
        return (float) (t * near + (1 - t) * far);
    }
}

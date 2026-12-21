package org.cheesefries.weather;

import java.util.function.Supplier;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.planet.atmosphere.CloudGeometry;
import org.realisticworldgen.planet.atmosphere.WeatherSample;

/** One display space for airborne layers. Ground fog and storm cells stay in world space. */
public final class CloudAltitude {
    private CloudAltitude() {}

    /** Distinguishes the transformed source from fixtures and legacy skies. */
    public interface Raised {}

    // Scope all samples in one sky query, including timeline correction frames.
    // Server, worker and precipitation queries keep the physical column.
    private static final ScopedValue<Boolean> EYE = ScopedValue.newInstance();

    public static boolean camera() {
        return EYE.isBound();
    }

    public static WeatherSample camera(Supplier<WeatherSample> query) {
        return camera(true, query);
    }

    // OFF is still a camera query. Unbinding the scope would restore physical
    // cloud immersion at the unshifted simulation height instead.
    public static WeatherSample camera(boolean showDecks, Supplier<WeatherSample> query) {
        return ScopedValue.where(EYE, showDecks).call(query::get);
    }

    public static boolean decksHidden() {
        return EYE.isBound() && !EYE.get();
    }

    private static final double LIFT = 128;
    private static final double FULL = 704;
    // Leave headroom below the coarsest eight-bit cloud map ceiling (Y 991).
    private static final double END = 960;

    public static double display(double y) {
        if (y <= FULL) return y + LIFT;
        return y >= END ? y : y + (END - y) * (LIFT / (END - FULL));
    }

    public static double physical(double y) {
        if (y <= FULL + LIFT) return y - LIFT;
        return y >= END ? y : END - (END - y) * ((END - FULL) / (END - FULL - LIFT));
    }

    // Above the regional tropopause the sampler can compress the entire
    // stack below a local peak. Restore clearance before mapping the stack.
    public static double clearance(double ground, double base) {
        if (!Double.isFinite(ground)) return 0;
        return Math.max(0, Math.min(ground, CloudGeometry.TOP_Y + 1) + CloudGeometry.CLEARANCE - base);
    }

    public static void raise(LayerStack s, double ground) {
        boolean low = s.lowCover > 0 && s.lowType != LayerStack.NONE && s.lowType != LayerStack.FOG;
        double base = low ? s.lowBaseY : s.midCover > 0 ? s.midBaseY : s.highBaseY;
        double shift = clearance(ground, base);
        double lowerTop = Math.max(low ? s.lowTopY : Double.NEGATIVE_INFINITY,
                s.midCover > 0 ? s.midTopY : Double.NEGATIVE_INFINITY);
        if (low) {
            s.lowBaseY = (float) display(s.lowBaseY + shift);
            s.lowTopY = (float) display(s.lowTopY + shift);
        }
        if (s.midCover > 0) {
            s.midBaseY = (float) display(s.midBaseY + shift);
            s.midTopY = (float) display(s.midTopY + shift);
        }
        if (s.highCover > 0) {
            // The coarse window's cirrus datum can lie below a high plateau.
            double highShift = Math.max(shift + Math.max(0, lowerTop - s.highBaseY),
                    clearance(ground, s.highBaseY));
            s.highBaseY = (float) display(s.highBaseY + highShift);
            s.highTopY = (float) display(s.highTopY + highShift);
        }
    }
}

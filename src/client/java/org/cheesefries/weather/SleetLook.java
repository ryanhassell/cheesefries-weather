package org.cheesefries.weather;

import org.realisticworldgen.planet.atmosphere.AtmosphereNow;

/** Ice pellets take a share of existing snow draws. No separate precipitation budget. */
public final class SleetLook {
    private SleetLook() {}

    // LocalSnow still spends the displayed snow during a clock hold and recovery.
    // Both parts of that same camera sample already include the timeline blend and fade.
    public static double fraction(AtmosphereNow now) {
        if (!now.ready() || !(now.staleFactor() > 0)) return 0;
        return fraction(now.camera().snow(), now.camera().sleet());
    }

    public static double fraction(double snow, double sleet) {
        if (!Double.isFinite(snow) || !Double.isFinite(sleet) || snow <= 0 || sleet <= 0) return 0;
        return Math.min(1, sleet / snow);
    }

    /** Use the accepted spawn, leaving the shared particle random sequence alone. */
    public static double draw(long tick, double x, double z) {
        long bits = tick * 0x9e3779b97f4a7c15L ^ Double.doubleToLongBits(x)
                ^ Long.rotateLeft(Double.doubleToLongBits(z), 27);
        bits = (bits ^ bits >>> 30) * 0xbf58476d1ce4e5b9L;
        bits = (bits ^ bits >>> 27) * 0x94d049bb133111ebL;
        return ((bits ^ bits >>> 31) >>> 11) * 0x1.0p-53;
    }

    public record Motion(double x, double y, double z) {}

    /** Denser than drifting flakes and smaller and slower than the separate hail stones. */
    public static Motion motion(double windX, double windZ, double draw) {
        double norm = Math.hypot(windX, windZ);
        double fall = -.17 - .055 * draw;
        if (!(norm > 0) || !Double.isFinite(norm)) return new Motion(0, fall, 0);
        double scale = Math.min(3.5, .46 / norm);
        return new Motion(windX * scale, fall, windZ * scale);
    }

    static final int SKIP_TICKS = 6;

    /** Use the velocity after native gravity and drag. A fully blocked move stops vanilla physics permanently. */
    static double rebound(double velocityY, double descent, int ticksLeft) {
        if (ticksLeft < SKIP_TICKS || !(descent > 1e-5) || !(velocityY < 0)
                || !Double.isFinite(velocityY) || !Double.isFinite(descent)) return 0;
        double lift = Math.min(.13, -.24 * velocityY);
        return lift > .04 ? lift : 0;
    }
}

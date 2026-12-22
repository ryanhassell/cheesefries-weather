package org.cheesefries.weather;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;
import org.realisticworldgen.planet.atmosphere.VortexParams;
import org.realisticworldgen.planet.atmosphere.VortexView;
import org.realisticworldgen.planet.atmosphere.WeatherSampler;

/** SV-6d, visual roll only. One lookup per published view shared by nearby hulls, never a wind sample. */
public final class CycloneRoll {
    private final ArrayList<VortexView> storms = new ArrayList<>();
    private final double[] sides = new double[2];
    private WeakReference<AtmosphereNow> observed = new WeakReference<>(null);
    private double strength, hereX, hereZ;

    private static double fade(double x) {
        double t = Math.clamp(x, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static double offset(double d, double span) {
        return span > 0 ? d - Math.rint(d / span) * span : d;
    }

    public double strength(AtmosphereNow now, double x, double z) {
        if (!now.ready() || now.holding() || !(now.staleFactor() > 0) || now.frameB() == null
                || now.frameB().sourceId() != now.sourceId() || !Double.isFinite(now.weatherTick())) return 0;
        double wind = now.feet().windSpeed() * WeatherSampler.TICKS_PER_SECOND;
        if (!(wind > 17) || !Double.isFinite(wind)) return 0;
        if (!Double.isFinite(x) || !Double.isFinite(z)) return 0;
        if (observed.get() == now) {
            // The player can be moved between client ticks. Do not take the previous swell along.
            double dx = x - hereX, dz = z - hereZ;
            return dx * dx + dz * dz < 96 * 96 ? strength : 0;
        }

        var b = now.frameB();
        boolean wrap = WeatherSampler.wrapSides(b, sides);
        WeatherSampler.vortices(now.frameA(), b, x, z, VortexParams.PACKET_CYCLONE_REACH, now.weatherTick(), storms);
        double gale = 0;
        for (int i = 0; i < storms.size(); ++i) {
            var v = storms.get(i);
            if (!v.isCyclone() || !(v.r17 > 0) || !(v.presence > 0)) continue;
            double dx = offset(x - v.x, wrap ? sides[0] : 0);
            double dz = offset(z - v.z, wrap ? sides[1] : 0);
            double distance = Math.hypot(dx, dz);
            if (distance < v.r17) gale = Math.max(gale, v.presence * fade(4 * (1 - distance / v.r17)));
        }
        storms.clear(); // The sampler owns the views.
        observed = new WeakReference<>(now);
        hereX = x;
        hereZ = z;
        strength = Math.min(gale, 1) * fade((wind - 17) / 23) * fade(1 - now.jumpBlend());
        return strength;
    }

    /** Nearby hulls share a travelling swell. Side-on waves roll the hull more than bow-on waves. */
    public static float degrees(double strength, double distanceSquared, double tick, double x, double z, float yaw) {
        if (!(strength > 0) || !(distanceSquared < 96 * 96)) return 0;
        double heading = Math.toRadians(yaw);
        double a = Math.sin(0.147 * tick - 0.21 * x - 0.08 * z) * Math.cos(heading - 0.364);
        double b = Math.sin(0.201 * tick + 0.12 * x - 0.38 * z) * Math.sin(heading - 0.306);
        double angle = strength * fade((96 * 96 - distanceSquared) / (96 * 96 - 64 * 64)) * (4.5 * a + 1.5 * b);
        return Double.isFinite(angle) ? (float) Math.clamp(angle, -6, 6) : 0;
    }
}

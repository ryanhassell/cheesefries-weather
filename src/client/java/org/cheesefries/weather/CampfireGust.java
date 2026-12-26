package org.cheesefries.weather;

import org.realisticworldgen.planet.WeatherWindPolicy;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;
import org.realisticworldgen.planet.atmosphere.WeatherSampler;

/** A brief bend low in an exposed smoke column. The published feet wind includes gust rings. */
public final class CampfireGust {
    public static final int END = 36;

    private CampfireGust() {}

    private static double smooth(double value) {
        double t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Multiplier for one horizontal travel step. Never accumulate this into particle velocity. */
    public static double scale(AtmosphereNow now, long tick, int age, double distanceSquared, double x, double z) {
        if (age <= 0 || age >= END || !(distanceSquared < 24 * 24)
                || !now.ready() || now.gameTime() != tick || now.holding() || now.jumpBlend() != 0
                || !(now.staleFactor() > 0) || !Double.isFinite(now.weatherTick())) return 0;
        var wind = now.feet();
        double speed = wind.windSpeed();
        double metres = speed * WeatherSampler.TICKS_PER_SECOND;
        double start = WeatherWindPolicy.START_METRES_PER_SECOND;
        if (!(metres > start) || !Double.isFinite(metres) || !SkyTravel.covered(now, x, z)) return 0;
        double strength = smooth((metres - start) / (WeatherWindPolicy.FULL_METRES_PER_SECOND - start));
        double lift = smooth(age / 8.) * smooth((END - age) / 12.);
        double nearby = smooth((24 * 24 - distanceSquared) / (24 * 24 - 16 * 16.));
        return .048 * strength * lift * nearby / speed;
    }

    @FunctionalInterface
    public interface Passage { boolean clear(int dx, int dz); }

    /** Trace from the centre of the fire toward the wind over WeatherShelter's eight blocks.
     *  Check both side cells at a corner so a diagonal gust cannot slip through a chimney. */
    public static boolean open(double windX, double windZ, Passage path) {
        double speed = Math.hypot(windX, windZ);
        if (!(speed > 0) || !Double.isFinite(speed)) return false;
        int sx = (int) -Math.signum(windX), sz = (int) -Math.signum(windZ);
        double ax = Math.abs(windX), az = Math.abs(windZ);
        double endX = 8 * (ax / speed), endZ = 8 * (az / speed);
        double nextX = .5, nextZ = .5;
        int x = 0, z = 0;
        while (nextX <= endX || nextZ <= endZ) {
            // Compare half-cell distances by cross multiplication. Summing rounded travel
            // times can split an exact corner (e.g. 3:1 wind) and miss a shelter block.
            double tx = nextX * az, tz = nextZ * ax;
            boolean crossX = tx <= tz, crossZ = tz <= tx;
            if (crossX && crossZ && (!path.clear(x + sx, z) || !path.clear(x, z + sz))) return false;
            if (crossX) { x += sx; nextX++; }
            if (crossZ) { z += sz; nextZ++; }
            if (!path.clear(x, z)) return false;
        }
        return true;
    }
}

package org.cheesefries.weather;

import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.client.RainColumnWind;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.WeakHashMap;

/** Camera-relative limits of the square precipitation grid. */
public final class PrecipitationEdge {
    private static final float MIN_HAZARD_ALPHA = .12f;
    private float widthX, widthZ;

    // WG consumes its own wind once at prepare. Match its extraction, even if a
    // newer sample arrives meanwhile. Skipped frames must not keep a world alive.
    private record Frame(WeakReference<Object> level, RainColumnWind.Offset slope, float gain) {}
    private final WeakHashMap<WeatherRenderState, Frame> frames = new WeakHashMap<>();
    private RainColumnWind.Offset slope;
    private List<ColumnInstance> rain;
    private float rainGain = 1;

    // particle.fsh drops fragments below .1 after multiplying vertex and texture alpha.
    // A receding local shower can still be active at .053 displayed intensity. Lift only
    // the low end, smoothly rejoining vanilla at .25 without boosting moderate rain.
    private static float lightRainGain(float intensity) {
        if (!(intensity > 0 && intensity < .25f)) return 1;
        float t = 1 - 4 * intensity;
        return 1 + 3 * t * t * t;
    }

    public synchronized void discard(WeatherRenderState state) {
        frames.remove(state);
    }

    public void capture(WeatherRenderState state, Object level, AtmosphereNow.Player sample) {
        // Ignore the same fading packet residue as WG's CameraRain.
        float epsilon = Math.ulp(1f);
        boolean hazard = sample.freezingRain() > epsilon || sample.hailMm() > epsilon
                || sample.lightningPotential() > epsilon;
        capture(state, level, sample.windX(), sample.windZ(), hazard);
    }

    public void capture(WeatherRenderState state, Object level, double windX, double windZ) {
        capture(state, level, windX, windZ, false);
    }

    private synchronized void capture(WeatherRenderState state, Object level, double windX, double windZ, boolean hazard) {
        float gain = lightRainGain(state.intensity);
        // WG can admit hazardous liquid below the ordinary shower range. At radius
        // three, .12 * (1 - .5 / 9) still packs to 28, enough for alpha-233 streaks
        // to survive particle.fsh. Scale before distance, lens and edge fades.
        if (hazard && state.intensity > 0 && state.intensity * gain < MIN_HAZARD_ALPHA)
            gain = MIN_HAZARD_ALPHA / Math.max(state.intensity, Float.MIN_NORMAL);
        boolean calm = windX == 0 && windZ == 0;
        if (calm && gain == 1) {
            frames.remove(state);
            return;
        }
        // At radius <= 10 even the full 20-block column at 60 degrees is
        // below WG's 40-block cap, so one block gives the slope of every quad.
        var tilt = calm ? null : RainColumnWind.top(windX, windZ, 1, 0, true);
        frames.put(state, new Frame(new WeakReference<>(level), tilt, gain));
    }

    public synchronized void begin(WeatherRenderState state, Object level) {
        Frame frame = frames.remove(state);
        if (frame != null && !frame.level.refersTo(level)) frame = null;
        slope = frame == null ? null : frame.slope;
        rainGain = frame == null ? 1 : frame.gain;
        rain = frame == null ? null : state.rainColumns;
    }

    public float widthX() { return widthX; }
    public float widthZ() { return widthZ; }

    /** Only reached with positive column intensity. Planet snow has its own wind-driven particles. */
    public static Biome.Precipitation columnPhase(Biome.Precipitation phase, boolean liquidGrid) {
        return liquidGrid && phase == Biome.Precipitation.SNOW ? Biome.Precipitation.RAIN : phase;
    }

    public static void omitCenter(List<ColumnInstance> columns, Vec3 camera) {
        if (columns.isEmpty()) return;
        // The vanilla 32x32 direction table starts at (-16, -16) and divides
        // by zero at its centre. After a camera jump an old grid can also
        // address a different row or miss the table altogether. Check each
        // axis before vertex counts and rain/snow offsets are computed.
        int x = (int) Math.floor(camera.x), z = (int) Math.floor(camera.z);
        columns.removeIf(column -> {
            long dx = (long) column.x() - x, dz = (long) column.z() - z;
            return (dx == 0 && dz == 0) || dx < -16 || dx >= 16 || dz < -16 || dz >= 16;
        });
    }

    /** Prepare the unit width tangent and opacity once per column, before the renderer writes its vertices. */
    public float prepare(float original, ColumnInstance column, Vec3 camera, int radius) {
        return prepare(original, column, camera, radius, null);
    }

    public float prepare(float original, ColumnInstance column, Vec3 camera, int radius, List<ColumnInstance> columns) {
        double x = column.x() + .5 - camera.x;
        double z = column.z() + .5 - camera.z;
        double length = Math.sqrt(x * x + z * z);
        widthX = length > 0 ? (float) (-z / length) : 0;
        widthZ = length > 0 ? (float) (x / length) : 0;
        if (rainGain != 1 && columns == rain) original *= rainGain;
        float opacity = alpha(original, Math.abs(x), Math.abs(z), radius);
        if (slope == null || columns != rain || opacity == 0) return opacity;
        // The original fade protects the grid centre at the foot of the
        // column. A tilted quad can also pass through the eye several rows
        // away. Fade its one-block width there without rotating the quad.
        double y = Math.clamp(camera.y, column.bottomY(), column.topY());
        double height = y - column.bottomY();
        double distance = Math.max(Math.abs(camera.y - y),
                Math.max(Math.abs(x + height * slope.x()), Math.abs(z + height * slope.z())));
        return distance >= 1 ? opacity : Math.min(opacity, original * smooth((distance - .5) * 2));
    }

    private static float alpha(float original, double x, double z, int radius) {
        double distance = Math.max(x, z);
        if (distance < 1) return original * smooth((distance - .5) * 2);
        if (distance <= radius - .5) return original;
        // Opposite rows trade opacity over one block. Weight each axis
        // independently so diagonal movement also fades the corners.
        return original * smooth(radius + .5 - x) * smooth(radius + .5 - z);
    }

    private static float smooth(double t) {
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        return (float) (t * t * (3 - 2 * t));
    }
}

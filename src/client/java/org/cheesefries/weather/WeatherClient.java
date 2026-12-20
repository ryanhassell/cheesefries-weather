package org.cheesefries.weather;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.minecraft.client.particle.FallingLeavesParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.fog.FogData;
import org.cheesefries.weather.mixin.AtmosphereSkyAccess;
import org.cheesefries.weather.mixin.LeafDriftAccess;
import org.realisticworldgen.client.AirSky;
import org.realisticworldgen.client.AtmosphereSkyMapping;
import org.realisticworldgen.client.CloudFog;
import org.realisticworldgen.client.FogDensity;
import org.realisticworldgen.client.FogDensityOption;
import org.realisticworldgen.client.WeatherVisuals;

/** One client-local weather layer. Section workers only use the stateless rapid functions. */
public final class WeatherClient implements ClientModInitializer, WeatherVisuals {
    private static final double SEA_BANK = .63;
    private double windX, windZ, wet, gale;
    private double riverWindX, riverWindZ, lodgedShare;

    @Override public void onInitializeClient() {
        WeatherVisuals.install(this);
        Runnable resetSky = AtmosphereSkyAccess::cheesefries$forgetSky;
        ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register(levelChange(resetSky));
        // Same-dimension respawn adds a replacement player without calling setLevel.
        // Clear the old view before the first frame, even with no intervening dry tick.
        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof LocalPlayer) resetCamera(resetSky);
        });
    }

    ClientLevelEvents.AfterClientLevelChange levelChange(Runnable resetSky) {
        return (minecraft, level) -> resetCamera(resetSky);
    }

    private void resetCamera(Runnable resetSky) {
        resetSky.run();
        AirSky.forget();
        CloudFog.capture(null);
        wind(0, 0, 0);
    }

    @Override public int foamBand(int packed, int x, int z) {
        if ((packed & 0xc0) == 0 || (packed & 63) < 30) return 0;
        // Vary the edges of a rapid, never brighten a whole reach because it is fast.
        double breaking = (packed & 63) / 63.0;
        int mix = x * 0x1f123bb5 ^ z * 0x5f356495;
        mix ^= mix >>> 16;
        mix *= 0x7feb352d;
        double crest = (mix >>> 24) / 255.0;
        // Leave troughs at the biome colour even at peak intensity.
        return (int) Math.clamp((breaking - .30) * (8 * crest - 2.2), 0, 3);
    }

    @Override public int tint(int rgb, int band) {
        int amount = Math.clamp(band, 0, 3) * 3;
        if (amount == 0) return rgb;
        int result = rgb & 0xff000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int c = (rgb >>> shift) & 255;
            int light = Math.max(c, shift == 16 ? 202 : shift == 8 ? 232 : 241);
            result |= (c + ((light - c) * amount + 50) / 100) << shift;
        }
        return result;
    }

    private static double unit(double x) { return Double.isFinite(x) ? Math.clamp(x, 0, 1) : 0; }
    private static double smooth(double x) { return x * x * (3 - 2 * x); }

    private static float shorten(float original, double target, double share) {
        if (!(target < original) || !Float.isFinite(original)) return original;
        return (float) (original + (target - original) * share);
    }

    @Override public void mist(FogData fog, double sea, double ground, double cloud, double visibility, double range) {
        // All three sensors can describe one fog bank. Compose optical depth once.
        double far = fog.environmentalEnd;
        if (!Double.isFinite(range) || range <= 0 || !(far > 0) || !Double.isFinite(far)) return;
        double layer = Math.max(SEA_BANK * unit(sea), .48 * unit(ground));
        // A thin deck must not pull the terrain in as fast as it tints the sky. Smoothstep
        // applies nearly three times the optical depth of a quadratic at the outer edge.
        double deck = unit(cloud);
        double density = Math.max(smooth(layer), deck * deck);
        // The WG smoother rebases visibility over [minimum, range], not [0, range].
        // A saturated reading must mean the same thing after a render-distance change.
        double minimum = AtmosphereSkyMapping.visibilityEnd(0, range);
        if (visibility >= 0 && visibility < range && range > minimum) {
            double loss = unit((range - visibility) / (range - minimum));
            // Equal steps in the short remaining visibility span (only 8 blocks at two
            // chunks) should shorten the horizon by equal proportions. Interpolate
            // log distance, then convert back to density for the common fog calculation.
            double span = far / 64;
            // Visibility alone can describe the same bank. Only the deck or hazard
            // terms should drive a stronger whiteout.
            double visibilityDensity = Math.expm1(loss * Math.log1p(smooth(SEA_BANK) * span)) / span;
            density = Math.max(density, visibilityDensity);
        }
        if (density <= 0) return;
        // Render distance has its own fade. Start from each incoming horizon, which may be
        // much farther away, so that a trace of mist cannot snap distant terrain or clouds.
        double depth = Math.min(far, Math.max(48, 1 / (1 / far + density / 64)));
        fog.environmentalEnd = (float) depth;
        // Keep the incoming fade width in proportion. A fixed start can meet the end
        // after the density slider is applied, turning a moving bank into a hard wall.
        if (fog.environmentalStart > 0) {
            fog.environmentalStart = (float) (depth * Math.min(fog.environmentalStart / far, 1 - .76 * density));
        } else if (fog.environmentalStart < 0 && fog.environmentalEnd < far) {
            // Vanilla rain starts behind the camera. Preserve its near opacity as the
            // horizon contracts. WG only scales decreases in start distance. This
            // start increases toward zero, so use the final horizon here, including 0%.
            double slider = FogDensityOption.density();
            float end = FogDensity.end((float) far, fog.environmentalEnd, slider, FogDensity.minEnd(deck, slider));
            fog.environmentalStart *= end / far;
        }
        double pull = Math.max(0, range - depth);
        double cover = smooth(deck);
        double shade = Math.max(cover, density);
        fog.skyEnd = shorten(fog.skyEnd, range - .72 * pull, shade);
        double target = range - .55 * pull;
        // The cloud range can be much longer than terrain range. Blend the square roots
        // to keep the last few steps from consuming the remaining horizon all at once.
        float horizon = fog.cloudEnd;
        fog.cloudEnd = shorten(horizon, target, density);
        if (cover > 0 && target < horizon && Float.isFinite(horizon)) {
            double fraction = 1 + cover * (Math.sqrt(target / horizon) - 1);
            fog.cloudEnd = Math.min(fog.cloudEnd, (float) (horizon * fraction * fraction));
        }
        // Keep the local sky's luminance and time of day. A night fog never glows white.
        float l = .213f * fog.color.x + .715f * fog.color.y + .072f * fog.color.z;
        float mix = (float)(shade * .24);
        fog.color.set(fog.color.x + (l - fog.color.x) * mix,
                fog.color.y + (l - fog.color.y) * mix, fog.color.z + (l - fog.color.z) * mix, fog.color.w);
    }

    @Override public void wind(double x, double z, double rain) {
        // AtmosphereTimeline sends blocks/tick. Compress the *magnitude* smoothly so gusts
        // still register above 1.5 m/s and oblique winds keep their bearing.
        double speed = Math.hypot(x, z);
        if (!Double.isFinite(speed)) speed = x = z = 0;
        // LeafDrift already applies its own water drag to raw blocks per tick.
        riverWindX = x;
        riverWindZ = z;
        // Lodged drift converges to .10 * wind instead of the normal .03.
        // A fresh gust must not accelerate a resting leaf past either its free
        // drift or WG's still-water speed (.006 blocks per tick).
        lodgedShare = speed > .20 ? .06 / speed : .30;
        double scale = .075 / (.30 + speed);
        windX = x * scale;
        windZ = z * scale;
        // Only gale shedding uses this ramp (4 to 17 m/s). Seasonal and vanilla drops are separate.
        gale = smooth(unit((speed - .20) / .65));
        wet = unit(rain);
    }

    public void riverWind(LeafDriftAccess state) {
        double share = state.cheesefries$lodged() ? lodgedShare : 1;
        state.cheesefries$windX(riverWindX * share);
        state.cheesefries$windZ(riverWindZ * share);
    }

    @Override public double shedding(double rate) {
        if (!(rate > 0) || !Double.isFinite(rate)) return 0;
        return Math.min(.85, rate * .08) * gale * (1 - .50 * wet);
    }

    @Override public Flight flight(double phase) { return new Leaf(Double.isFinite(phase) ? phase % (2 * Math.PI) : 0); }
    @Override public void carry(Particle p, double phase) {
        if (p instanceof FallingLeavesParticle && p instanceof WindLeaf leaf) leaf.cheesefries$release(flight(phase));
    }

    /** A river leaf passing over a drop starts with its last delivered drift.
     *  Keep the flutter phase independent of the spin accumulated on the water. */
    public static Flight leaveCurrent(Flight flight, double dx, double dz, float roll) {
        if (flight instanceof Leaf leaf) {
            leaf.vx = dx;
            leaf.vz = dz;
            leaf.rollOffset = roll - leaf.roll;
            leaf.roll = roll;
        }
        return flight;
    }

    private final class Leaf implements Flight {
        private final double phase, response, frequency, axisX, axisZ;
        private double vx, vy = -.012, vz;
        private int ticks;
        private float roll, rollOffset;
        Leaf(double angle) {
            phase = angle;
            roll = tilt(0, flutter(0));
            response = .115 + .035 * Math.cos(angle * 3);
            frequency = .15 + .035 * Math.sin(angle * 5);
            axisX = Math.cos(angle);
            axisZ = Math.sin(angle);
        }
        private double flutter(double t) {
            return Math.sin(t + phase + .6 * Math.sin(.34 * t + phase));
        }
        private float tilt(double t, double flutter) {
            return (float)(phase + .76 * flutter + .21 * Math.sin(.6 * t + phase));
        }
        @Override public void step() {
            double t = ++ticks * frequency;
            double flutter = flutter(t);
            double gust = 1 + .14 * Math.sin(.42 * t + phase);
            double carry = gust * (1.72 - .34 * wet);
            double sway = (.038 - .013 * wet) * flutter;
            vx += (windX * carry + axisX * sway - vx) * response;
            vz += (windZ * carry + axisZ * sway - vz) * response;
            // Tilting edge-on presents less area to the air. Wet leaves settle faster.
            double terminal = .044 + .026 * flutter * flutter + .022 * wet;
            vy += (-terminal - vy) * .16;
            roll = tilt(t, flutter) + rollOffset;
        }
        public double vx() { return vx; }
        public double vy() { return vy; }
        public double vz() { return vz; }
        public float roll() { return roll; }
    }
}

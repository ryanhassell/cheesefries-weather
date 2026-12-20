package org.cheesefries.weather;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.fog.FogData;
import org.realisticworldgen.client.WeatherVisuals;

/** One client-local weather layer. Section workers only use the stateless rapid functions. */
public final class WeatherClient implements ClientModInitializer, WeatherVisuals {
    private double windX, windZ, wet;

    @Override public void onInitializeClient() { WeatherVisuals.install(this); }

    @Override public int foamBand(int packed, int x, int z) {
        if ((packed & 0xc0) == 0) return 0;
        // Vary the edges of a rapid, never brighten a whole reach because it is fast.
        double breaking = (packed & 63) / 63.0;
        int mix = x * 0x1f123bb5 ^ z * 0x5f356495;
        mix ^= mix >>> 16;
        mix *= 0x7feb352d;
        double crest = (mix >>> 24) / 255.0;
        return (int) Math.clamp((breaking - .30) * (2.1 + 3.7 * crest), 0, 3);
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

    @Override public void mist(FogData fog, double sea, double ground, double cloud, double visibility, double range) {
        // All three sensors can describe one fog bank. Compose optical depth once.
        double obscured = range > 0 && Double.isFinite(range) ? unit(1 - visibility / range) : 0;
        double layer = Math.max(.63 * unit(sea), .48 * unit(ground));
        double weight = Math.max(layer, Math.max(.8 * obscured, unit(cloud)));
        if (weight <= .001 || !Double.isFinite(range) || range <= 0) return;
        double density = weight * weight * (3 - 2 * weight);
        double far = Math.min(range, fog.environmentalEnd);
        if (!(far > 0)) return;
        // A continuous horizon rolloff. Short view distances keep their near field clear.
        double depth = Math.min(far, Math.max(48, far / (1 + density * far / 64)));
        float end = (float) depth;
        fog.environmentalEnd = Math.min(fog.environmentalEnd, end);
        fog.environmentalStart = Math.min(fog.environmentalStart, (float)(depth * (.78 - .54 * density)));
        fog.skyEnd = Math.min(fog.skyEnd, (float)(range + (depth - range) * .72));
        fog.cloudEnd = Math.min(fog.cloudEnd, (float)(range + (depth - range) * .55));
        // Keep the local sky's luminance and time of day. A night fog never glows white.
        float l = .213f * fog.color.x + .715f * fog.color.y + .072f * fog.color.z;
        float mix = (float)(density * .24);
        fog.color.set(fog.color.x + (l - fog.color.x) * mix,
                fog.color.y + (l - fog.color.y) * mix, fog.color.z + (l - fog.color.z) * mix, fog.color.w);
    }

    @Override public void wind(double x, double z, double rain) {
        windX = Double.isFinite(x) ? Math.clamp(x, -.075, .075) : 0;
        windZ = Double.isFinite(z) ? Math.clamp(z, -.075, .075) : 0;
        wet = unit(rain);
    }

    @Override public double shedding(double rate) {
        return Math.min(.85, Math.max(0, rate) * .08) * (1 - .50 * wet);
    }

    @Override public Flight flight(double phase) { return new Leaf(phase); }
    @Override public void carry(Particle p, double phase) {
        if (p instanceof WindLeaf leaf) leaf.cheesefries$release(flight(phase));
    }

    private final class Leaf implements Flight {
        private final double phase, response, frequency, axisX, axisZ;
        private double vx, vy = -.012, vz;
        private int ticks;
        private float roll;
        Leaf(double angle) {
            phase = angle;
            roll = (float) angle;
            response = .115 + .035 * Math.cos(angle * 3);
            frequency = .15 + .035 * Math.sin(angle * 5);
            axisX = Math.cos(angle);
            axisZ = Math.sin(angle);
        }
        @Override public void step() {
            double t = ++ticks * frequency;
            double flutter = Math.sin(t + phase + .6 * Math.sin(.34 * t + phase));
            double gust = 1 + .14 * Math.sin(.42 * t + phase);
            double carry = gust * (1.72 - .34 * wet);
            double sway = (.038 - .013 * wet) * flutter;
            vx += (windX * carry + axisX * sway - vx) * response;
            vz += (windZ * carry + axisZ * sway - vz) * response;
            // Tilting edge-on presents less area to the air. Wet leaves settle faster.
            double terminal = .044 + .026 * flutter * flutter + .022 * wet;
            vy += (-terminal - vy) * .16;
            roll = (float)(phase + .76 * flutter + .21 * Math.sin(.6 * t + phase));
        }
        public double vx() { return vx; }
        public double vy() { return vy; }
        public double vz() { return vz; }
        public float roll() { return roll; }
    }
}

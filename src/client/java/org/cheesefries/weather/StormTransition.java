package org.cheesefries.weather;

import net.minecraft.client.renderer.fog.FogData;
import org.realisticworldgen.client.clouds.HazeModel;

public final class StormTransition {
    private StormTransition() {}

    @FunctionalInterface
    public interface Policy {
        void apply(FogData fog, double strength, double sand, double snow);
    }

    public static void limit(FogData fog, float terrain, float sky, float cloud, double amount, double density) {
        if (!(amount > 0) || !(terrain > 0) || !Float.isFinite(terrain)) return;
        // WG clamps the sky and cloud horizons to terrain immediately, even when
        // they started much farther away. Retain 3/4 on the first .0125 step.
        double x = 1 + 11 * amount;
        double retained = Math.max(0, 1 - 2 * amount) / (x * x);
        fog.environmentalEnd = limitGain(terrain, fog.environmentalEnd, density);
        fog.skyEnd = limitGain(sky, horizon(sky, fog.skyEnd, retained), density);
        fog.cloudEnd = limitGain(cloud, horizon(cloud, fog.cloudEnd, retained), density);
    }

    private static float limitGain(float incoming, float end, double density) {
        // Above 100%, the first storm step can already halve the entire remaining
        // distance again. Ramp that extra density in over the open-air interval.
        // Preserve WG's full gain at the start of the cloud whiteout ramp.
        double whiteout = HazeModel.WHITEOUT_RAMP_END * density;
        if (density > 1 && end > whiteout && end < incoming && Float.isFinite(incoming)) {
            double loss = (incoming - end) / (incoming - whiteout);
            double gain = 1 + (density - 1) * loss * loss;
            double target = end / gain;
            // Invert both branches of FogDensity.start before WG runs its slider.
            double input = Math.min(target * density, incoming - (incoming - target) / density);
            return Math.max(end, (float) input);
        }
        return end;
    }

    private static float horizon(float incoming, float applied, double retained) {
        if (!(applied < incoming) || !Float.isFinite(incoming)) return applied;
        return Math.max(applied, (float) (incoming * retained));
    }

    public static void blend(FogData fog, double strength, double sand, double snow, Policy policy) {
        // The paired event smoother keeps total obscurity while the two weather types
        // exchange weight. Evaluate both endpoints from the same incoming fog interval.
        // On a cancelled handover both types decay at once. The combined smoother
        // can lag well behind them and must not hold fog until the last trace exits.
        strength = Math.min(strength, sand + snow);
        float start = fog.environmentalStart, end = fog.environmentalEnd;
        float sky = fog.skyEnd, cloud = fog.cloudEnd;
        policy.apply(fog, strength, 0, strength);
        float snowStart = fog.environmentalStart, snowEnd = fog.environmentalEnd;
        fog.environmentalStart = start;
        fog.environmentalEnd = end;
        fog.skyEnd = sky;
        fog.cloudEnd = cloud;
        float r = fog.color.x, g = fog.color.y, b = fog.color.z;
        policy.apply(fog, strength, strength, 0);
        float share = (float) (sand / (sand + snow));
        fog.environmentalStart = lerp(snowStart, fog.environmentalStart, share);
        fog.environmentalEnd = lerp(snowEnd, fog.environmentalEnd, share);
        fog.skyEnd = Math.min(sky, fog.environmentalEnd);
        fog.cloudEnd = Math.min(cloud, fog.environmentalEnd);
        // The sand policy includes dust tint. The separate blizzard tint runs later.
        fog.color.set(lerp(r, fog.color.x, share), lerp(g, fog.color.y, share),
                lerp(b, fog.color.z, share), fog.color.w);
    }

    private static float lerp(float a, float b, float t) { return a == b ? a : a + (b - a) * t; }
}

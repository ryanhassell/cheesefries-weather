package org.cheesefries.weather;

import net.minecraft.client.renderer.fog.FogData;

public final class StormTransition {
    private StormTransition() {}

    @FunctionalInterface
    public interface Policy {
        void apply(FogData fog, double strength, double sand, double snow);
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

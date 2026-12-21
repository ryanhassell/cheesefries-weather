package org.cheesefries.weather;

import net.minecraft.client.renderer.fog.FogData;
import org.realisticworldgen.client.FogDensity;
import org.realisticworldgen.client.clouds.gpu.CloudFrameValues;

/** Render-only attenuation of everyday air. Storm hazards are applied afterwards. */
public final class OrdinaryFog {
    private OrdinaryFog() {}

    // Two successive sources (bank and approaching front) together shorten
    // the original horizon by less than 1% even at the 200% slider setting.
    public static final float SHARE = .002f;

    private static float trace(float original, float changed) {
        if (original == changed || !Float.isFinite(original) || !Float.isFinite(changed)) return original;
        return original + (changed - original) * SHARE;
    }

    // Reduce the final change, not the source density. A tiny density can
    // still obscure a long sightline after the reciprocal-distance mapping.
    public static void mist(FogData fog, FogDensity.Snapshot before) {
        fog.environmentalStart = trace(before.start(), fog.environmentalStart);
        fog.environmentalEnd = trace(before.end(), fog.environmentalEnd);
        fog.skyEnd = trace(before.skyEnd(), fog.skyEnd);
        fog.cloudEnd = trace(before.cloudEnd(), fog.cloudEnd);
        fog.color.set(trace(before.r(), fog.color.x), trace(before.g(), fog.color.y),
                trace(before.b(), fog.color.z), fog.color.w);
    }

    // Vanilla's default atmospheric interval starts at the eye and ends at 1024.
    // Preserve short, deliberate biome limits. Blend inverse distance across
    // interpolated biome edges so walking across one cannot switch the veil on.
    public static float terrainEnd(float end, double slider) {
        if (!(end > 512) || !Float.isFinite(end)) return end;
        // Full rain at 200% removes 1.024 blocks from the default end.
        double t = Math.min(1, (end - 512) / (1022.0 - 512));
        double blend = t * t * (3 - 2 * t);
        // Keep a finite interval for downstream storm and slider calculations.
        double density = Math.max(1.0 / 65536, SHARE * FogDensity.clamp(slider));
        return (float) Math.min(Float.MAX_VALUE, end / (1 - blend * (1 - density)));
    }

    public static float rain(float multiplier, double slider) {
        return multiplier * SHARE * (float) FogDensity.clamp(slider);
    }

    // Only the aerial term. Preserve the separate whiteout uniform for
    // submerged cameras, status effects, blizzards and sandstorms.
    public static void aerial(CloudFrameValues frame, double slider) {
        frame.inverseVisibility *= .0005f * (float) FogDensity.clamp(slider);
    }
}

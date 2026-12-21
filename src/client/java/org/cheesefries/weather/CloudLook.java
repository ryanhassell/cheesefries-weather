package org.cheesefries.weather;

import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.gpu.CloudFrameValues;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;
import org.realisticworldgen.planet.atmosphere.CloudGeometry;

/** Visual cloud distribution. Never writes to the frame used by precipitation or gameplay. */
public final class CloudLook {
    private CloudLook() {}

    private static float unit(float x) {
        return x > 0 && Float.isFinite(x) ? Math.min(1, x) : 0;
    }

    private static float smooth(float x) {
        float t = unit(x);
        return t * t * (3 - 2 * t);
    }

    public static float wet(float rain, float snow) {
        // Intensities encode each phase as 1 - exp(-rate / P0). Combine
        // their transmissions to match the total rate in the distant grid.
        float intensity = 1 - (1 - unit(rain)) * (1 - unit(snow));
        return smooth((intensity - .05f) / .65f);
    }

    public static float wet(AtmosphereNow now) {
        return wet(now.camera().rain(), now.camera().snow());
    }

    public static float distantWet(double rate) {
        return rate > 0 && Double.isFinite(rate) ? wet((float) -Math.expm1(-rate / CloudGeometry.P0), 0) : 0;
    }

    // Allocate one area budget across the three decks. Preserve zeroes, texture variation
    // and the fog density channel. The wet end lets a downpour close the sky again.
    public static void distribute(LayerStack out, float wet) {
        boolean fog = out.lowType == LayerStack.FOG;
        float low = fog ? 0 : unit(out.lowCover);
        float mid = unit(out.midCover);
        float high = unit(out.highCover);
        // The sampler caps fair cumulus at .35 already. Applying the broad
        // deck curve a second time would turn the growing domes into flakes.
        boolean fair = out.lowType == LayerStack.CUMULUS;
        float a = fair ? .56f * low : low * (.12f + .12f * low);
        if (fair && low > 0 && out.lowTopY > out.lowBaseY) {
            out.lowTopY = Math.max(out.lowTopY, out.lowBaseY + 48 + 48 * Math.min(1, low / .35f));
        }
        float b = mid * (.065f + .08f * mid);
        float c = high * (.035f + .06f * high);
        float sum = a + b + c;
        float scale = sum > .24f ? .24f / sum : 1;
        float dry = (1 - wet) * scale;
        if (!fog) out.lowCover = a * dry + low * wet;
        out.midCover = b * dry + mid * wet;
        out.highCover = c * dry + high * wet * .65f;
    }

    // The renderer derives both rain shading and ambient occlusion from this one
    // input. Dry cloud shadow should have little effect on a sunlit bank.
    public static float shade(float darkness, float wet) {
        return unit(darkness) * (.12f + .88f * wet);
    }

    public static void daylight(CloudFrameValues view, float wet) {
        // The ambient palette already contains the day/night and twilight curves.
        float lift = (1 - wet) * smooth((view.topR - .25f) / .54f);
        if (!(lift > 0)) return;
        view.bottomR += .18f * lift;
        view.bottomG += .19f * lift;
        view.bottomB += .20f * lift;
        view.sideR += .04f * lift;
        view.sideG += .04f * lift;
        view.sideB += .04f * lift;
    }
}

package org.cheesefries.weather;

import net.minecraft.core.Holder;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.clock.ClockInstance;
import net.minecraft.world.clock.ClockTimeMarkers;
import net.minecraft.world.timeline.Timeline;

import static net.minecraft.world.attribute.EnvironmentAttributes.STAR_ANGLE;
import static net.minecraft.world.attribute.EnvironmentAttributes.STAR_BRIGHTNESS;

/** Sample the dimension's own repeating sky at its midnight marker without advancing the world clock. */
record MidnightSky(long totalTicks) implements ClockInstance {
    @Override public float partialTick() { return 0; }
    @Override public float rate() { return 0; }
    @Override public boolean isPaused() { return true; }

    // Called only on entering the below-horizon hint, not on each sky frame.
    static StarGuide.Aim lookup(int index, Iterable<Holder<Timeline>> timelines, EnvironmentAttributeMap base) {
        Timeline sky = null;
        for (var holder : timelines) {
            var track = holder.value();
            boolean angle = track.attributes().contains(STAR_ANGLE);
            boolean brightness = track.attributes().contains(STAR_BRIGHTNESS);
            if (!angle && !brightness) continue;
            // Multiple or independently clocked layers need not repeat together.
            if (sky != null || !angle || !brightness || track.periodTicks().isEmpty()) return null;
            sky = track;
        }
        if (sky == null) return null;
        int[] midnight = {-1};
        sky.registerTimeMarkers((key, marker) -> {
            if (ClockTimeMarkers.MIDNIGHT.equals(key)) midnight[0] = marker.ticks();
        });
        if (midnight[0] < 0) return null;
        var clock = new MidnightSky(midnight[0]);
        float degrees = sky.createTrackSampler(STAR_ANGLE, ignored -> clock)
                .applyTimeBased(base.applyModifier(STAR_ANGLE, STAR_ANGLE.defaultValue()), 0);
        float stars = sky.createTrackSampler(STAR_BRIGHTNESS, ignored -> clock)
                .applyTimeBased(base.applyModifier(STAR_BRIGHTNESS, STAR_BRIGHTNESS.defaultValue()), 0);
        return StarGuide.midnight(index, degrees, stars);
    }
}

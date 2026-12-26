package org.cheesefries.weather;

import java.util.concurrent.atomic.AtomicReference;
import org.joml.Matrix4f;

/** A brief, unsaved bearing for a shooting star that actually crossed the eyepiece. */
final class MeteorWatch {
    record Crossing(long tick, float x, float y, float z) {
        String direction() { return StarGuide.compass(Math.toDegrees(Math.atan2(-x, z))); }
        int elevation() { return (int) Math.round(Math.toDegrees(Math.asin(Math.clamp(y, -1f, 1f)))); }
    }

    // Stay comfortably inside the round part of the lens, including portrait windows.
    static float radius(float fov, int width, int height) {
        if (!(fov > 0 && fov < 180) || width <= 0 || height <= 0) return 0;
        return .70f * Math.min(1, width / (float) height) * (float) Math.tan(Math.toRadians(fov) / 2);
    }

    static Crossing project(double tick, NightSky.Meteor streak, Matrix4f view, float radius,
                            float light, float clear) {
        if (!(radius > 0 && light >= .25f && clear >= .99f && light * streak.intensity() >= .25f)) return null;
        // Project the head at local (0,0,100) using the exact model-view submitted for this draw.
        float x = 100 * view.m20() + view.m30(), y = 100 * view.m21() + view.m31();
        float depth = -(100 * view.m22() + view.m32());
        if (!(depth > 0 && x * x + y * y < radius * radius * depth * depth)) return null;
        var world = streak.orient(new Matrix4f());
        return new Crossing((long) tick, world.m20(), world.m21(), world.m22());
    }

    static boolean clearSky(float low, float mid, float high, float storm, float fog) {
        return low + mid + high + storm < .5f && fog < .25f;
    }

    // A fast crossing can fit between two client ticks. Retain the first bright head, never the tail.
    private final AtomicReference<Crossing> pending = new AtomicReference<>();
    private long lastWindow = Long.MIN_VALUE;

    void offer(Crossing hit) {
        if (hit != null) pending.compareAndSet(null, hit);
    }

    Crossing poll(long now) {
        if (pending.get() == null) return null;
        var hit = pending.getAndSet(null);
        if (hit == null || now - hit.tick() > 2 || hit.tick() > now + 1) return null;
        long window = Math.floorDiv(hit.tick(), NightSky.WINDOW);
        if (lastWindow == window) return null;
        lastWindow = window;
        return hit;
    }

    void reset(boolean worldChanged) {
        if (pending.get() != null) pending.set(null);
        if (worldChanged) lastWindow = Long.MIN_VALUE;
    }
}

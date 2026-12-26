package org.cheesefries.weather;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MeteorWatchTests {
    private static final float LENS = MeteorWatch.radius(70f / 8, 1440, 840);

    @Test void drawnHeadCrossesTheLensAtRealMeteorTimes() {
        int caught = 0;
        for (int window = 0; window < 32; window++) {
            for (long tick = (long) window * NightSky.WINDOW; tick < (window + 1L) * NightSky.WINDOW; tick++) {
                var star = NightSky.meteor(tick + .5);
                if (star == null || star.intensity() < .5f) continue;
                // Independent reference for the existing mesh transform and the actual head at +Z.
                var world = new Matrix4f().rotateY(star.yaw()).rotateX(-star.altitude())
                        .rotateZ(star.roll()).rotateY(star.travel()).transformPosition(new Vector3f(0, 0, 100));
                var view = new Matrix4f().lookAlong(world, new Vector3f(0, 1, 0));
                var hit = MeteorWatch.project(tick + .5, star, star.orient(view), LENS, 1, 1);
                assertNotNull(hit);
                assertEquals(tick, hit.tick());
                assertEquals(world.x / 100, hit.x(), 1e-5);
                assertEquals(world.z / 100, hit.z(), 1e-5);
                assertEquals(Math.toDegrees(Math.asin(world.y / 100)), hit.elevation(), .501);
                var behind = new Matrix4f().lookAlong(world.negate(), new Vector3f(0, 1, 0));
                assertNull(MeteorWatch.project(tick, star, star.orient(behind), LENS, 1, 1));
                caught++;
                break;
            }
        }
        assertEquals(32, caught);
    }

    @Test void zoomPortraitRimAndTailAloneDoNotCount() {
        var star = new NightSky.Meteor(0, 0, 0, 0, 1);
        var offset = new Matrix4f().rotateY((float) Math.toRadians(178));
        assertNotNull(MeteorWatch.project(5, star, offset, LENS, 1, 1));
        assertNull(MeteorWatch.project(5, star, offset, MeteorWatch.radius(70f / 20, 1440, 840), 1, 1));
        assertNull(MeteorWatch.project(5, star, offset, MeteorWatch.radius(70f / 8, 840, 1440), 1, 1));
        var tail = new Matrix4f().lookAlong(new Vector3f(-10, 0, 100), new Vector3f(0, 1, 0));
        assertNull(MeteorWatch.project(5, star, tail, LENS, 1, 1));
        assertEquals(0, MeteorWatch.radius(Float.NaN, 1440, 840));
        assertEquals(0, MeteorWatch.radius(70, 1440, 0));
    }

    @Test void clearNightOnlyWithBrightHeadAndActiveLens() {
        var star = new NightSky.Meteor(0, 0, 0, 0, 1);
        var view = new Matrix4f().rotateY((float) Math.PI);
        assertNull(MeteorWatch.project(5, star, view, LENS, NightSky.light(0, 1), 1));
        assertNull(MeteorWatch.project(5, star, view, LENS, NightSky.light(.5f, .8f), .8f));
        assertNull(MeteorWatch.project(5, star, view, 0, 1, 1));
        assertNull(MeteorWatch.project(5, new NightSky.Meteor(0,0,0,0,.1f), view, LENS, 1, 1));
        assertTrue(MeteorWatch.clearSky(.04f, .1f, .1f, 0, .02f));
        assertFalse(MeteorWatch.clearSky(0, .8f, 0, 0, 0));
        assertFalse(MeteorWatch.clearSky(.2f, .2f, .2f, 0, 0));
        assertFalse(MeteorWatch.clearSky(0, 0, 0, .7f, 0));
        assertFalse(MeteorWatch.clearSky(0, 0, 0, 0, 1));
        assertEquals("E", new MeteorWatch.Crossing(0, 1, 0, 0).direction());
        assertEquals("SW", new MeteorWatch.Crossing(0, -1, 0, 1).direction());
    }

    @Test void northDoesNotFlipAtTheSignedYawSeam() {
        for (float x : new float[]{-.001f, -0f, 0f, .001f}) {
            assertEquals("N", new MeteorWatch.Crossing(0, x, 0, -1).direction());
        }
        assertEquals("NW", new MeteorWatch.Crossing(0, -.707f, 0, -.707f).direction());
        assertEquals("NE", new MeteorWatch.Crossing(0, .707f, 0, -.707f).direction());
    }

    @Test void oneReadingPerPassNoReplayAfterDroppingScopeOrSwitchingWorlds() {
        var watch = new MeteorWatch();
        var first = new MeteorWatch.Crossing(500, 0, 1, 0);
        var next = new MeteorWatch.Crossing(501, 1, 0, 0);
        watch.offer(first);
        watch.offer(next);
        assertSame(first, watch.poll(501));
        watch.reset(false);
        watch.offer(next);
        assertNull(watch.poll(502));
        watch.offer(first);
        watch.reset(true);
        assertNull(watch.poll(501));
        watch.offer(first);
        assertNull(watch.poll(504));
        watch.offer(first);
        assertNull(watch.poll(0));
        watch.offer(next);
        assertSame(next, watch.poll(502));
        var later = new MeteorWatch.Crossing(500 + NightSky.WINDOW, 0, 1, 0);
        watch.offer(later);
        assertSame(later, watch.poll(later.tick()));
    }
}

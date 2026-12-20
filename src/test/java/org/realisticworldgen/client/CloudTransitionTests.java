package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.realisticworldgen.client.clouds.CloudDistanceFade;
import org.realisticworldgen.client.clouds.CloudOptionValues.CloudStyle;
import org.realisticworldgen.client.clouds.CloudSmoothing;
import org.realisticworldgen.client.clouds.CloudStyleSwitch;
import org.realisticworldgen.client.clouds.CloudStyleSwitch.Created;
import org.realisticworldgen.client.clouds.CloudStyleSwitch.Device;
import org.realisticworldgen.client.clouds.CloudStyleSwitch.Inputs;
import org.realisticworldgen.client.clouds.HazeModel;
import org.realisticworldgen.client.clouds.style.b.StyleBBackend;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.clouds.CloudOptionValues.CloudStyle.*;

/** Exercise the paired World Generator's routing and fade math without a graphics device. */
class CloudTransitionTests {
    private static final class Backend {
        boolean ready;
        int closes;
    }

    private final CloudStyleSwitch<Backend> router = new CloudStyleSwitch<>(new CloudStyleSwitch.Backends<Backend>() {
        public Created<Backend> create(CloudStyle style) { return Created.of(new Backend()); }
        public boolean nearReady(Backend backend) { return backend.ready; }
        public String fallbackReason(Backend backend) { return null; }
        public void close(Backend backend) { backend.closes++; }
    });

    private void frame(CloudStyle style, long millis) {
        router.update(new Inputs(true, false, style, 1, millis, Device.DISCRETE));
    }

    @Test void drawsOldStyleUntilReplacementIsReady() {
        frame(VANILLA_EVOLVED, 0);
        var old = router.active();
        frame(PUFFY_VOXEL, 50);
        var next = router.pending();
        frame(PUFFY_VOXEL, 100);
        assertSame(old, router.active());
        assertEquals(0, old.closes);
        next.ready = true;
        frame(PUFFY_VOXEL, 150);
        assertSame(next, router.active());
        assertNull(router.pending());
        assertEquals(1, old.closes);
        assertEquals(0, next.closes);
    }

    @Test void reselectingCurrentStyleCancelsOnlyTheWarmup() {
        frame(PUFFY_VOXEL, 0);
        var old = router.active();
        frame(SOFT_VOLUMETRIC, 50);
        var cancelled = router.pending();
        frame(PUFFY_VOXEL, 100);
        assertNull(router.pending());
        assertSame(old, router.active());
        assertEquals(0, old.closes);
        assertEquals(1, cancelled.closes);
    }

    @Test void newSourceDiscardsBothOldBackends() {
        frame(VANILLA_EVOLVED, 0);
        var old = router.active();
        frame(PUFFY_VOXEL, 50);
        var pending = router.pending();
        router.update(new Inputs(true, false, PUFFY_VOXEL, 2, 100, Device.DISCRETE));
        assertTrue(router.takeTornDown());
        assertEquals(1, old.closes);
        assertEquals(1, pending.closes);
        assertNotSame(pending, router.active());
        assertEquals(PUFFY_VOXEL, router.activeStyle());
        assertNull(router.pending());
    }

    @Test void drawFailureDefersDisposalAndFallsBackOnce() {
        frame(SOFT_VOLUMETRIC, 0);
        var failed = router.active();
        router.fail(failed, "draw failed");
        assertEquals(0, failed.closes);
        frame(SOFT_VOLUMETRIC, 50);
        assertEquals(1, failed.closes);
        assertEquals(PUFFY_VOXEL, router.activeStyle());
        assertEquals(PUFFY_VOXEL, router.takeNotices().getFirst().effective());
        frame(SOFT_VOLUMETRIC, 100);
        assertTrue(router.takeNotices().isEmpty());
        assertNull(router.pending());
        router.retry(SOFT_VOLUMETRIC);
        frame(SOFT_VOLUMETRIC, 150);
        assertEquals(SOFT_VOLUMETRIC, router.pendingStyle());
    }

    @Test @Tag("wg-followup") void neverPromoteAnUnreadyMeshAtTwoSeconds() throws NoSuchMethodException {
        frame(PUFFY_VOXEL, 0);
        frame(VANILLA_EVOLVED, 50);
        var warming = router.pending();
        long elapsed = CloudStyleSwitch.HANDOVER_MILLIS;
        frame(VANILLA_EVOLVED, 50 + elapsed);
        // 4e5f54a makes a 40-tick handover during a 60-tick fade and inherits an always-ready Puffy backend.
        System.out.printf("Cloud warmup at %d ms (%d ticks at 20 TPS), fade %.0f ticks, ready=%s, "
                        + "active=%s, pending=%s, timeouts=%d, Puffy nearReady declared by %s%n",
                elapsed, elapsed / 50, CloudSmoothing.FADE_IN_TICKS, warming.ready,
                router.activeStyle(), router.pendingStyle(), router.timedOut(),
                StyleBBackend.class.getMethod("nearReady").getDeclaringClass().getSimpleName());
        assertEquals(PUFFY_VOXEL, router.activeStyle());
        assertSame(warming, router.pending());
        assertEquals(StyleBBackend.class, StyleBBackend.class.getMethod("nearReady").getDeclaringClass());
        warming.ready = true;
        frame(VANILLA_EVOLVED, 100 + elapsed);
        assertSame(warming, router.active());
    }

    @Test void distanceFadeIsSmoothAcrossBothEdges() {
        assertEquals(128, CloudDistanceFade.fadeEnd(2));
        double end = CloudDistanceFade.fadeEnd(12);
        assertEquals(384, end);
        assertEquals(288, CloudDistanceFade.fadeStart(end));
        assertEquals(.5, CloudDistanceFade.opacity(336, end));
        double previous = 1;
        for (int x = 287; x <= 385; x++) {
            double opacity = CloudDistanceFade.opacity(x, end);
            assertTrue(opacity <= previous && previous - opacity < .016);
            previous = opacity;
        }
        assertEquals(0, previous);
    }

    @Test @Tag("wg-followup") void changingViewDistanceDoesNotPopAStationaryCloud() throws Exception {
        var advance = CloudDistanceFade.class.getDeclaredMethod("advanceRenderDistance", int.class, long.class);
        advance.setAccessible(true);
        double original = CloudDistanceFade.fadeEnd();
        try {
            CloudDistanceFade.setRenderDistance(4);
            double opacity = CloudDistanceFade.opacity(216, CloudDistanceFade.fadeEnd());
            for (int chunks : new int[]{24, 4}) {
                for (int i = 0; i < 150; i++) {
                    advance.invoke(null, chunks, 50_000_000L);
                    double next = CloudDistanceFade.opacity(216, CloudDistanceFade.fadeEnd());
                    assertTrue(Math.abs(next - opacity) < .10);
                    opacity = next;
                }
                assertEquals(CloudDistanceFade.fadeEnd(chunks), CloudDistanceFade.fadeEnd());
            }
        } finally {
            CloudDistanceFade.set(original);
        }
    }

    @Test @Tag("wg-followup") void fastGraphicsAndViewChangesKeepTheVisibleDeckThroughWarmup() throws Exception {
        var advance = CloudDistanceFade.class.getDeclaredMethod("advanceRenderDistance", int.class, long.class);
        advance.setAccessible(true);
        double original = CloudDistanceFade.fadeEnd();
        try {
            frame(SOFT_VOLUMETRIC, 0);
            var deck = router.active();
            deck.ready = true;
            CloudDistanceFade.setRenderDistance(24);
            double oldEnd = CloudDistanceFade.fadeEnd(), largest = 0;
            for (int i = 1; i <= 260; i++) {
                boolean fast = i <= 50 || i > 130;
                router.update(new Inputs(true, fast, SOFT_VOLUMETRIC, 1, i * 50L, Device.DISCRETE));
                if (i == 1 || i == 131) assertEquals(VANILLA_EVOLVED, router.pendingStyle());
                if (i == 51) assertNull(router.pending());
                if (i == 185) router.pending().ready = true;
                if (i <= 185) assertSame(deck, router.active());
                else assertEquals(VANILLA_EVOLVED, router.activeStyle());
                assertEquals(0, router.active().closes);
                advance.invoke(null, i <= 130 ? 4 : 24, 50_000_000L);
                double end = CloudDistanceFade.fadeEnd();
                for (int x = 80; x < 768; x += 16) {
                    double a = CloudDistanceFade.opacity(x + .125, oldEnd);
                    double b = CloudDistanceFade.opacity(x - .125, end);
                    largest = Math.max(largest, Math.abs(a - b));
                }
                oldEnd = end;
            }
            assertEquals(1, deck.closes);
            assertEquals(CloudDistanceFade.fadeEnd(24), oldEnd);
            System.out.printf("Fast graphics and 24 to 4 to 24 chunks, maximum opacity step %.5f%n", largest);
            assertTrue(largest < .10);
        } finally {
            CloudDistanceFade.set(original);
        }
    }

    @Test void whiteoutMatchesCloudColorAndShaderWeight() {
        assertEquals(1, HazeModel.whiteout(48));
        assertEquals(.5, HazeModel.whiteout(72));
        assertEquals(0, HazeModel.whiteout(96));
        double previous = 1;
        for (int end = 47; end <= 97; end++) {
            double weight = HazeModel.whiteout(end);
            assertTrue(weight <= previous && previous - weight < .032);
            int gray = (int) Math.round(255 * weight);
            assertEquals(gray * 0x010101, CloudFog.mix(0, 0xffffff, 0, 384, end));
            previous = weight;
        }
    }
}

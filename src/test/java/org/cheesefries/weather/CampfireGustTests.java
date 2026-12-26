package org.cheesefries.weather;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.PlanetConfig;
import org.realisticworldgen.planet.atmosphere.*;

import static org.junit.jupiter.api.Assertions.*;

class CampfireGustTests {
    static WeatherFrame frame(int step, float wind) {
        var grid = new AtmosGrid(1, 17, 512, 8, 8704, PlanetConfig.Topology.BOUNDED);
        var diagnostics = new AtmosDiagnostics(grid.count());
        Arrays.fill(diagnostics.hMeanY, 64);
        Arrays.fill(diagnostics.windX, wind);
        return FrameQuantizer.build(new AtmosState(step, 100, grid.count()), diagnostics, grid, 101, 0, 0, 0);
    }

    static AtmosphereNow sample(WeatherFrame frame, float x, float z, double jump, boolean held) {
        var feet = new AtmosphereNow.Player(0,0,0,x/20,z/20,0,0,0,0,0,0,0,0,0,0,0,0);
        return new AtmosphereNow(true,101,1,50,50,jump,1,1,held,frame,frame,0,0,
                feet,feet,List.of(),List.of());
    }

    @Test void wireWindDropsBackThroughTheSevereThreshold() {
        var timeline = new AtmosphereTimeline();
        var site = new AtmosphereTimeline.Probe(0, 64, 0, 64);
        double peak = 0, end = 0;
        for (int t = 0; t <= 660; t++) {
            if (t % 100 == 0) {
                var clock = new WindowCodec.Clock(t, t, 1);
                var packet = WindowCodec.encode(frame(t / 100, t < 300 ? 45 : 0), null, clock);
                timeline.offerWindow(t, WindowCodec.decode(packet));
            }
            var now = timeline.advance(t, site, site);
            // Sample the same young plume age as the displayed timeline corrects toward calm.
            double dx = CampfireGust.scale(now, t, 12, 0, 0, 0) * now.feet().windX();
            if (t == 260) peak = dx;
            if (t > 300) {
                assertTrue(dx <= peak + 1e-9);
                if (t > 301) assertTrue(dx <= end + 1e-9);
                end = dx;
            }
        }
        assertTrue(peak > .045 && peak <= .0480001);
        assertEquals(0, end);
    }

    @Test void youngPlumeFollowsWindChangesWithoutMomentumOrLifetimeExtension() {
        var frame = frame(0, 0);
        var east = sample(frame, 45, 0, 0, false);
        var north = sample(frame, 0, -45, 0, false);
        var calm = sample(frame, 0, 0, 0, false);
        double total = 0;
        for (int age = 1; age <= 330; age++) {
            double dx = CampfireGust.scale(east, 50, age, 0, 0, 0) * east.feet().windX();
            assertTrue(dx >= 0 && dx <= .0480001);
            if (age >= 36) assertEquals(0, dx);
            total += dx;
            var turn = age < 10 ? east : age < 20 ? north : calm;
            double step = CampfireGust.scale(turn, 50, age, 0, 0, 0);
            if (age < 10) assertTrue(step * turn.feet().windX() > 0);
            else if (age < 20) assertTrue(step * turn.feet().windZ() < 0);
            else assertEquals(0, step);
        }
        assertEquals(1.248, total, 1e-8);
    }

    @Test void noFallbackForStaleDistantOrUncoveredSamples() {
        var frame = frame(0, 0);
        for (var now : List.of(AtmosphereNow.EMPTY, sample(frame, 28, 0, 0, false),
                sample(frame, 45, 0, 0, true), sample(frame, 45, 0, .1, false),
                sample(frame, Float.NaN, 0, 0, false), sample(null, 45, 0, 0, false)))
            assertEquals(0, CampfireGust.scale(now, 50, 12, 0, 0, 0));
        var gale = sample(frame, 45, 0, 0, false);
        assertEquals(0, CampfireGust.scale(gale, 51, 12, 0, 0, 0));
        assertEquals(0, CampfireGust.scale(gale, 50, 12, 0, 5000, 0));
        assertEquals(0, CampfireGust.scale(gale, 50, 12, 576, 0, 0));
        assertTrue(CampfireGust.scale(gale, 50, 12, 400, 0, 0) < CampfireGust.scale(gale, 50, 12, 0, 0, 0));
    }

    @Test void obliqueWireGustChecksBothSidesOfTheCornerOnlyAtTheTie() {
        // Decoded wind from packed components (105, 35) at 0.36 m/s per step.
        double x = 1.89f, z = .63f;
        assertEquals(3 * z, x);
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            CampfireGust.Passage west = (a, b) -> a != -2 * sx || b != 0;
            CampfireGust.Passage northWest = (a, b) -> a != -sx || b != -sz;
            assertFalse(CampfireGust.open(sx * x, sz * z, west));
            assertFalse(CampfireGust.open(sx * x, sz * z, northWest));
            assertTrue(CampfireGust.open(sx * x, sz * (z + 1e-7), west));
            assertTrue(CampfireGust.open(sx * x, sz * (z - 1e-7), northWest));
        }
    }

    @Test void windbreakSheltersTheLeeAndAChimneyCannotLeakAcrossCorners() {
        assertFalse(CampfireGust.open(1, 0, (x, z) -> x != -3));
        assertTrue(CampfireGust.open(-1, 0, (x, z) -> x != -3));
        assertTrue(CampfireGust.open(1, 0, (x, z) -> x != -9));
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            if (x == 0 && z == 0) continue;
            assertFalse(CampfireGust.open(x, z, (a, b) -> Math.abs(a) + Math.abs(b) != 1));
            int[] probes = {0};
            assertTrue(CampfireGust.open(x, z, (a, b) -> ++probes[0] <= 18));
            assertEquals(x * z == 0 ? 8 : 18, probes[0]);
        }
    }
}

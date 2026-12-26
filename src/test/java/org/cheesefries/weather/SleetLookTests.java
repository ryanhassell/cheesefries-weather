package org.cheesefries.weather;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.PlanetConfig;
import org.realisticworldgen.planet.atmosphere.*;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class SleetLookTests {
    private static WindowCodec.Window sleetWindow(int step, int game) {
        var grid = new AtmosGrid(1, 17, 512, 8, 17 * 512, PlanetConfig.Topology.BOUNDED);
        var state = new AtmosState(step, 100, grid.count());
        var diag = new AtmosDiagnostics(grid.count());
        Arrays.fill(state.ts, -7);
        Arrays.fill(state.ta, -10);
        Arrays.fill(diag.tDay, -.5f);
        Arrays.fill(diag.hMeanY, 190);
        Arrays.fill(diag.precip, .013f);
        var frame = FrameQuantizer.build(state, diag, grid, 101, 0, 0, 0);
        return WindowCodec.decode(WindowCodec.encode(frame, null, new WindowCodec.Clock(game, frame.tick(), 1)));
    }

    @Test void aClockCorrectionCannotTurnContinuousPelletsIntoFlakes() {
        var timeline = new AtmosphereTimeline();
        var eye = new AtmosphereTimeline.Probe(0, 241.62, 0, 240);
        assertEquals(0, SleetLook.fraction(AtmosphereNow.EMPTY));
        int held = 0, blending = 0;
        for (int tick = 0; tick <= 500; tick++) {
            if (tick == 0 || tick == 100) timeline.offerWindow(tick, sleetWindow(tick / 100, tick));
            if (tick == 300) timeline.offerClock(new WindowCodec.Clock(tick, 1300, 1));
            if (tick == 400) timeline.offerWindow(tick, sleetWindow(14, tick));
            var view = timeline.advance(tick, eye, eye);
            if (tick < 250) continue;
            if (view.holding()) held++;
            if (view.jumpBlend() > 0) blending++;
            assertTrue(view.camera().snow() > .1);
            assertEquals(view.camera().snow(), view.camera().sleet());
            assertEquals(1, SleetLook.fraction(view), "pellet share at tick " + tick);
        }
        assertTrue(held > 0 && blending > 0);
    }

    @Test void onlyThePelletShareWithinSnowCanConvert() {
        assertEquals(0, SleetLook.fraction(0, .2));
        assertEquals(0, SleetLook.fraction(1, 0));
        assertEquals(0, SleetLook.fraction(.3, Double.NaN));
        assertEquals(0, SleetLook.fraction(Double.NaN, .1));
        assertEquals(.25, SleetLook.fraction(.8, .2));
        assertEquals(1, SleetLook.fraction(.5, .7));
    }

    @Test void mixedPhaseSubstitutesWithinTheOriginalBudget() {
        int ice = 0;
        for (int tick = 0; tick < 512; tick++) {
            double draw = SleetLook.draw(tick, 15.625, -18.1875);
            assertEquals(draw, SleetLook.draw(tick, 15.625, -18.1875));
            assertTrue(draw >= 0 && draw < 1);
            if (draw < SleetLook.fraction(.8, .2)) ice++;
        }
        assertEquals(128, ice, 28);
    }

    @Test void pelletsFallBetweenSnowAndHailWithoutExtremeDrift() {
        for (double wind : new double[]{0, .03, -1, 300, Double.NaN, Double.POSITIVE_INFINITY}) {
            var speed = SleetLook.motion(wind, 0, .45);
            assertTrue(speed.y() < -.10 && speed.y() > -.24);
            assertTrue(Math.hypot(speed.x(), speed.z()) <= .460001);
            if (Double.isFinite(wind)) assertEquals(Math.signum(wind), Math.signum(speed.x()));
        }
    }

    @Test void aBlockedOrExpiringPelletDoesNotRebound() {
        assertEquals(0, SleetLook.rebound(-.8, 0, 30));
        assertEquals(0, SleetLook.rebound(-.8, 1e-6, 30));
        assertEquals(0, SleetLook.rebound(-.8, .3, SleetLook.SKIP_TICKS - 1));
        assertEquals(0, SleetLook.rebound(.3, .3, 10));
        assertEquals(0, SleetLook.rebound(-.04, .03, 10));
        assertEquals(0, SleetLook.rebound(Double.NaN, .2, 10));
        assertEquals(0, SleetLook.rebound(-.3, Double.POSITIVE_INFINITY, 10));
    }

    @Test void firstSkipLosesEnergyAndReturnsWithinTheReservedLifetime() {
        for (double impact : new double[]{.24, .46, .70, .95, 2}) {
            double v = SleetLook.rebound(-impact, .12, SleetLook.SKIP_TICKS);
            assertTrue(v > .04 && v <= .13 && v < impact);
            // 26.4.1 Particle.tick applies gravity before movement, then friction.
            double height = 0, apex = 0;
            for (int i = 0; i < SleetLook.SKIP_TICKS; i++) {
                v -= .04;
                height += v;
                apex = Math.max(apex, height);
                if (height <= 0) break;
                v *= .98f;
            }
            assertTrue(apex > 0 && apex < .15);
            assertTrue(height <= 0);
        }
    }
}

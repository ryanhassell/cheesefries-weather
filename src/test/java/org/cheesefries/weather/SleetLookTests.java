package org.cheesefries.weather;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SleetLookTests {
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

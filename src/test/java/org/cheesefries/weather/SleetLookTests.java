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
}

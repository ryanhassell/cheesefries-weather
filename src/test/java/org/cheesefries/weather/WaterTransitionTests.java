package org.cheesefries.weather;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AirWater;

import static org.junit.jupiter.api.Assertions.*;

class WaterTransitionTests {
    private static final float[] SILT = {.3f, .3f, .2f};
    private static final float[] TANNIN = {.26f, .19f, .09f};
    private static final float[] FLOUR = {.42f, .66f, .68f};
    private static final float[] KELP = {.13f, .33f, .26f};

    private final WaterTransition water = new WaterTransition();
    private final Air.State state = new Air.State();

    private boolean sample(boolean wet, float[] tint, double cast) {
        state.time++;
        state.underwater = wet;
        state.y = wet ? 63.88 : 63.90;
        return water.tick(state, false, 1, cast, tint);
    }

    @Test void briefBobbingPreservesAnExistingBankWithoutDarkeningCleanerWater() {
        for (int gap : new int[]{1, 2, 4, 5, 20}) {
            water.clear();
            assertFalse(sample(true, SILT, 0));
            for (int i = 0; i < gap; i++) {
                assertFalse(sample(false, SILT, i == 0 ? .7 : 0));
                assertEquals(.99f, water.tint(0, .99f));
            }
            boolean resume = sample(true, SILT, 0);
            assertEquals(gap <= 4, resume);
            if (resume) {
                for (float end : new float[]{6, 10, 24, 48, 96}) {
                    assertEquals(Math.min(10, end), AirWater.end(end, water.resumeMurk(1)));
                    assertEquals(end, AirWater.end(end, water.resumeMurk(0)));
                }
                assertEquals(.7, water.resumeCast(.7));
                assertEquals(.3, water.resumeCast(.3));
                assertEquals(0, water.resumeCast(0));
            }
            assertFalse(sample(true, SILT, .7));
        }
    }

    @Test void walkingAwayRollingBackOrChangingLevelDiscardsTheOldBank() {
        sample(true, SILT, 0);
        state.x = 2;
        sample(false, SILT, .7);
        state.x = 0;
        assertFalse(sample(true, FLOUR, 0));
        assertEquals(FLOUR[2], water.tint(2, 0));
        sample(false, FLOUR, .7);
        state.time -= 3;
        assertFalse(sample(true, SILT, 0));
        sample(false, SILT, .7);
        water.clear();
        assertFalse(sample(true, KELP, 0));
        assertEquals(KELP[0], water.tint(0, 0));
    }

    @Test void aNewSurveyEasesColorOncePerTickAndReachesTheNextBedBeforeResampling() {
        float[][] beds = {SILT, TANNIN, FLOUR, KELP, {.34f, .425f, .385f}};
        for (var start : beds) for (var target : beds) {
            water.clear();
            sample(true, start, 0);
            float[] previous = start.clone();
            for (int t = 1; t <= 20; t++) {
                sample(true, target, .7);
                for (int channel = 0; channel < 3; channel++) {
                    float now = water.tint(channel, 0);
                    assertTrue(Math.abs(now - previous[channel]) <= .031251);
                    assertTrue(Math.abs(now - target[channel]) <= Math.abs(previous[channel] - target[channel]));
                    previous[channel] = now;
                }
                water.tick(state, false, 1, .7, target);
                for (int i = 0; i < 3; i++) assertEquals(previous[i], water.tint(i, 0));
            }
            assertArrayEquals(target, previous, 1e-6f);
        }
    }

    @Test void disjointBedWaitsForARealSurveyAndKeepsTheLongTravelPolicy() {
        for (int sign : new int[]{-1, 1}) {
            water.clear();
            state.x = sign * .25;
            state.z = 0;
            sample(true, SILT, 0);
            assertFalse(water.leftBed(state, 4));
            water.surveyedBed(state);
            state.x += sign * 9;
            assertFalse(water.leftBed(state, 4), "same tick");
            state.time++;
            state.x -= sign;
            assertFalse(water.leftBed(state, 4), "shared edge column");
            state.x += sign;
            assertTrue(water.leftBed(state, 4));
            sample(true, SILT, .7);
            state.time++;
            assertTrue(water.leftBed(state, 4), "waiting for loaded columns");
            water.surveyedBed(state);
            assertFalse(water.leftBed(state, 4));
            state.z = 16;
            assertTrue(water.leftBed(state, 4));
            state.z = 128;
            assertFalse(water.leftBed(state, 4), "defer to covered teleport");
            state.z = 16;
            state.underwater = false;
            assertFalse(water.leftBed(state, 4));
        }
    }

    @Test void freshWaterAndSubmergedTeleportDoNotBorrowAnOldColor() {
        sample(true, TANNIN, .7);
        sample(true, FLOUR, 0);
        assertEquals(FLOUR[2], water.tint(2, 0));
        state.x += 128;
        state.time++;
        assertFalse(water.tick(state, true, .55, .55, TANNIN));
        assertEquals(TANNIN[2], water.tint(2, 0));
    }
}

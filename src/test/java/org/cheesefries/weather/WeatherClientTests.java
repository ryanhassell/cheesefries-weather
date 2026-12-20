package org.cheesefries.weather;

import net.minecraft.client.renderer.fog.FogData;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.WeatherVisuals;

import static org.junit.jupiter.api.Assertions.*;

class WeatherClientTests {
    private final WeatherClient client = new WeatherClient();

    @Test void untouchedWaterWithoutRapids() {
        for (int x = -20; x <= 20; x++) {
            for (int inactive = 0; inactive <= 63; inactive++) {
                assertEquals(0, client.foamBand(inactive, x, -5));
            }
            for (int kind = 1; kind <= 3; kind++) {
                assertEquals(0, client.foamBand((kind << 6) | 18, x, 7));
            }
        }
        assertEquals(0xaf2266cc, client.tint(0xaf2266cc, 0));
    }

    @Test void highlightsAreLocalStableAndBounded() {
        int clear = 0, dark = 0, light = 0;
        for (int x = -32; x < 32; x++) {
            int b = client.foamBand(255, x, -11);
            assertEquals(b, client.foamBand(255, x, -11));
            if (b == 0) clear++;
            if (b == 1) dark++;
            if (b == 3) light++;
            assertTrue(b >= 0 && b <= 3);
            int tint = client.tint(0xad204881, b);
            assertEquals(0xad, tint >>> 24);
            assertTrue((tint & 255) <= 139);
            assertTrue(((tint >> 16) & 255) <= 53);
        }
        assertTrue(clear > 0 && dark > 0 && light > 0);
        assertEquals(0xffffffff, client.tint(0xffffffff, 3));
    }

    private static FogData clear() {
        var f = new FogData();
        f.color.set(.06f, .08f, .14f, .72f);
        f.environmentalStart = 80;
        f.environmentalEnd = f.cloudEnd = f.skyEnd = 256;
        return f;
    }

    @Test void clearWeatherAndInvalidSamplesLeaveVanillaAlone() {
        var f = clear();
        client.mist(f, 0, 0, 0, 256, 256);
        client.mist(f, Double.NaN, 0, 0, Double.NaN, 256);
        assertEquals(80, f.environmentalStart);
        assertEquals(256, f.environmentalEnd);
        assertEquals(clear().color, f.color);
    }

    @Test void overlappingObservationsDoNotStackOrLightUpTheNight() {
        var f = clear();
        var other = clear();
        client.mist(f, 1, 1, 0, 256, 256);
        client.mist(other, 1, 0, 0, 256, 256);
        assertEquals(other.environmentalEnd, f.environmentalEnd);
        assertTrue(f.environmentalEnd < 256 && f.environmentalEnd >= 48);
        assertEquals(other.color, f.color);
        assertTrue(f.color.x < .1f && f.color.z < .15f);
        assertEquals(.72f, f.color.w);
    }

    @Test void noLayerCanLengthenRestrictedVisibility() {
        var f = clear();
        f.environmentalStart = 1;
        f.environmentalEnd = 9;
        f.skyEnd = f.cloudEnd = 8;
        client.mist(f, 1, 1, 1, 0, 256);
        assertTrue(f.environmentalStart <= 1 && f.environmentalEnd <= 9);
        assertTrue(f.skyEnd <= 8 && f.cloudEnd <= 8);
    }

    @Test void strongerMistChangesDistanceGradually() {
        double previous = 256;
        for (int i = 0; i <= 100; i++) {
            var f = clear();
            client.mist(f, 0, 0, i / 100.0, 256, 256);
            assertTrue(f.environmentalStart <= f.environmentalEnd);
            assertTrue(f.environmentalEnd <= previous && previous - f.environmentalEnd < 8);
            previous = f.environmentalEnd;
        }
    }

    @Test void gustsTurnLeavesGraduallyAndNeverLaunchThem() {
        client.wind(.9, 0, 0);
        var leaf = client.flight(.8);
        leaf.step();
        assertTrue(Math.abs(leaf.vx()) < .035);
        for (int i = 0; i < 90; i++) {
            leaf.step();
            assertTrue(Math.hypot(leaf.vx(), leaf.vz()) < .2);
            assertTrue(leaf.vy() < 0);
        }
        assertTrue(leaf.vx() > .05);
        client.wind(-.9, 0, 0);
        leaf.step();
        assertTrue(leaf.vx() > 0);
        for (int i = 0; i < 50; i++) leaf.step();
        assertTrue(leaf.vx() < -.05);
    }

    @Test void wetLeavesFallFasterAndGalesDoNotFillTheScreen() {
        var wet = new WeatherClient();
        wet.wind(0, 0, 1);
        var a = wet.flight(2);
        var b = client.flight(2);
        var c = client.flight(5);
        for (int i = 0; i < 80; i++) {a.step(); b.step(); c.step();}
        assertTrue(a.vy() < b.vy());
        assertNotEquals(b.roll(), c.roll());
        client.wind(.9, 0, 0);
        wet.wind(.9, 0, 1);
        assertTrue(wet.shedding(20) > 0);
        assertTrue(wet.shedding(20) < client.shedding(20));
        assertTrue(client.shedding(20) < 1);
        assertEquals(0, client.shedding(0));
    }

    @Test void liveWindDistinguishesBreezesFromStormsEvenAtTheSameCrownBid() {
        // AtmosphereTimeline publishes m/s divided by 20. WG can saturate its bid at 1.5 m/s.
        client.wind(.20, 0, 0);
        assertEquals(0, client.shedding(20));
        var breeze = client.flight(1);
        for (int i = 0; i < 80; i++) breeze.step();
        client.wind(.50, 0, 0);
        double brisk = client.shedding(20);
        client.wind(.90, 0, 0);
        assertTrue(brisk > 0 && brisk < client.shedding(20));
        var gale = client.flight(1);
        for (int i = 0; i < 80; i++) gale.step();
        assertTrue(gale.vx() > breeze.vx() + .025);
    }

    @Test void diagonalGustKeepsItsBearingAndHasNoReleaseSnap() {
        client.wind(2, 1, 0);
        // Same phase in still air isolates the sway from the wind response.
        var calm = new WeatherClient();
        for (int i = 0; i < 36; i++) {
            double phase = i * Math.PI / 18;
            var a = client.flight(phase);
            var b = calm.flight(phase);
            for (int tick = 0; tick < 300; tick++) {
                float previous = a.roll();
                a.step();
                b.step();
                assertTrue(Math.abs(a.roll() - previous) < .20, "release/roll at " + tick);
                assertEquals(a.vx() - b.vx(), 2 * (a.vz() - b.vz()), 1e-10);
                assertTrue(Math.hypot(a.vx(), a.vz()) < .19);
                assertTrue(a.vy() < 0);
            }
        }
    }

    @Test void invalidInputsNeverPoisonMotionOrTheSharedParticleBudget() {
        client.wind(Double.NaN, Double.POSITIVE_INFINITY, Double.NaN);
        assertEquals(0, client.shedding(Double.NaN));
        assertEquals(0, client.shedding(Double.POSITIVE_INFINITY));
        var leaf = client.flight(Double.NaN);
        leaf.step();
        assertTrue(Double.isFinite(leaf.vx() + leaf.vy() + leaf.vz() + leaf.roll()));
    }

    @Test void absentLayerDoesNotChangeTheWorldGenerator() {
        var off = new WeatherVisuals() {};
        var f = clear();
        off.mist(f, 1, 1, 1, 0, 256);
        assertEquals(256, f.environmentalEnd);
        assertEquals(0, off.foamBand(255, 4, 9));
        assertEquals(0, off.shedding(20));
        assertNull(off.flight(0));
    }
}

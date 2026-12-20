package org.realisticworldgen.client;

import org.cheesefries.weather.WeatherClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.realisticworldgen.fabric.RiverCurrentPackets.Column;
import org.realisticworldgen.surf.SurfField;
import org.realisticworldgen.surf.SurfLook;
import org.realisticworldgen.surf.SurfSampler;
import org.realisticworldgen.surf.SurfView;

import java.util.Arrays;
import java.util.Random;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class RiverIntegrationTests {
    private final WeatherClient client = new WeatherClient();

    private static Column column(int rapid) {
        return new Column(0, 52, 63, Short.MAX_VALUE, (short) 0, (short) 40000, (byte) rapid);
    }

    @Test void rapidResendsRemeshOnlyWhenTheInstalledBandChanges() {
        var previous = WeatherVisuals.current();
        try {
            WeatherVisuals.install(new WeatherVisuals() {});
            assertFalse(RiverWaterLook.needsRemesh(column(0), column(255), 5, 19));
            client.onInitializeClient();
            assertSame(client, WeatherVisuals.current());
            for (int x = -16; x < 16; x++) {
                int last = 0;
                for (int packed = 1; packed <= 255; packed++) {
                    int band = client.foamBand(packed, x, -15);
                    if ((packed & 63) != 0) assertTrue(band >= last);
                    assertEquals(band != last,
                            RiverWaterLook.needsRemesh(column(packed - 1), column(packed), x, -15));
                    last = band;
                }
            }
        } finally {
            WeatherVisuals.install(previous);
        }
    }

    @Test void rapidsPreserveUntintedCellsEvenInTheStrongestReach() {
        int[] bands = new int[4];
        for (int x = -32; x < 32; x++) for (int z = -32; z < 32; z++) {
            int band = client.foamBand(255, x, z);
            bands[band]++;
            assertEquals(band, client.foamBand((byte) 255, x, z));
            assertEquals(band, client.foamBand(127, x, z));
            assertEquals(band, client.foamBand(191, x, z));
            assertEquals(0, client.foamBand(63, x, z));
        }
        System.out.println("Peak rapid bands, 64 x 64 " + Arrays.toString(bands));
        assertTrue(bands[0] > 1024 && bands[0] < 3072);
        assertTrue(bands[3] > 0 && bands[3] < 1024);
        for (int b = 0; b < bands.length; b++) {
            int tint = client.tint(0xad204881, b);
            System.out.printf("Tint band %d = %08x%n", b, tint);
            assertEquals(0xad, tint >>> 24);
            assertTrue(((tint >>> 16) & 255) <= 48);
        }
    }

    @Test void actualColumnClassHonoursCoverageAndLipRegardlessOfFlowSpeed() {
        int[] range = {52, 63};
        assertEquals(-1, RiverWaterLook.classFor(null, 63, 1, 0, 0));
        assertEquals(-1, RiverWaterLook.classFor(range, 51, 1, 0, 0));
        assertEquals(-1, RiverWaterLook.classFor(range, 64 + RiverWaterLook.LIP, 1, 0, 0));
        assertEquals(-1, RiverWaterLook.classFor(range, 63, Double.NaN, 0, 0));
        for (int y = 52; y <= 63 + RiverWaterLook.LIP; y++) {
            assertTrue(RiverWaterLook.classFor(range, y, 1, 0, 0) > 0);
        }
    }

    @Test @Tag("wg-followup") void onlyPositiveBandsReadAboveAndSubmergedCellsStayUntinted() throws Exception {
        // This package-private fast path was absent in the original preview. Keep that jar compilable.
        var surface = RiverWaterLook.class.getDeclaredMethod("surfaceBand", int.class, BooleanSupplier.class);
        int[] reads = {0};
        for (int x = -32; x < 32; x++) for (int packed = 0; packed < 256; packed++) {
            int request = client.foamBand(packed, x, -7);
            int before = reads[0];
            for (boolean covered : new boolean[]{false, true}) {
                BooleanSupplier above = () -> { reads[0]++; return covered; };
                assertEquals(covered ? 0 : request, surface.invoke(null, request, above));
            }
            assertEquals(request == 0 ? 0 : 2, reads[0] - before);
        }
    }

    private static SurfField flatReach(int originX) {
        // Inland, sunless, no ocean waves. Fix a fast flow, then inject broken water into the
        // same synthetic field to isolate the overlay drawn after the fluid mesh.
        var field = SurfField.build(new SurfSampler() {
            public int waterTop(int x, int z) { return 78; }
            public int floorTop(int x, int z) { return 74; }
            public int flags(int x, int z) { return 0; }
        }, originX, -32, 64, 63, 1, 0, 0);
        Arrays.fill(field.flowX, 1);
        Arrays.fill(field.speed, 6);
        return field;
    }

    @Test void aCameraAndFieldCrossingTheChunkSeamKeepTheSameRapidHighlights() {
        var spot = new SurfLook.Spot();
        for (int boundary : new int[]{-512, 0, 512, 32768}) {
            var old = flatReach(boundary - 32);
            var next = flatReach(boundary - 16);
            Arrays.fill(old.broken, 1);
            Arrays.fill(next.broken, 1);
            var before = new SurfView().at(4).eye(boundary - .001, 82, 0).distance(96);
            var after = new SurfView().at(4).eye(boundary + .001, 82, 0).distance(96);
            for (int x = boundary - 8; x < boundary + 8; x++) {
                for (int z = -16; z < 16; z++) {
                    int alpha = SurfLook.surf(old, null, spot, before, x, z, 1) >>> 24;
                    assertEquals(alpha, SurfLook.surf(next, null, spot, before, x, z, 1) >>> 24);
                    assertEquals(alpha, SurfLook.surf(next, null, spot, after, x, z, 1) >>> 24);
                }
            }
        }
    }

    @Test void separateCoreOverlayDependsOnBreakingWaterNotSpeedAlone() {
        var field = flatReach(-32);
        var view = new SurfView().at(4).eye(0, 82, 0).distance(96);
        var spot = new SurfLook.Spot();
        for (float broken : new float[]{0, .5f, 1}) {
            Arrays.fill(field.broken, broken);
            int sum = 0, max = 0;
            for (int x = -16; x < 16; x++) for (int z = -16; z < 16; z++) {
                int alpha = SurfLook.surf(field, null, spot, view, x, z, 1) >>> 24;
                sum += alpha;
                max = Math.max(max, alpha);
            }
            System.out.printf("Core surf broken %.1f mean alpha %.2f/255 max %d/255%n", broken, sum / 1024.0, max);
            if (broken == 0) assertEquals(0, max);
            else assertTrue(sum > 0 && max < 255);
        }
    }

    @Test void routedLeafHandsOffFlightToCurrentThenFallsOffBank() {
        var rng = new Random(243);
        client.wind(.8, 0, 0);
        var s = LeafDrift.State.falling(.8, 0, 1, rng);
        var flight = client.flight(s.phi);
        double y = 69, surface = 63.875;
        // As in RiverLeafParticle.tick, WG steps first. Only a leaf still in FALL takes a flight step.
        while (y > surface) {
            LeafDrift.step(s, y, LeafDrift.Sample.DRY, rng);
            assertEquals(LeafDrift.Mode.FALL, s.mode);
            flight.step();
            s.vx = flight.vx();
            s.vy = flight.vy();
            s.vz = flight.vz();
            y += s.vy;
        }
        double airSpeed = s.vx;
        assertTrue(airSpeed > 0);
        var current = new LeafDrift.Sample(surface, -.12, .03);
        LeafDrift.step(s, y, current, rng);
        assertEquals(LeafDrift.Mode.FLOAT, s.mode);
        assertEquals(surface - .02, y + s.vy, 1e-8);
        assertEquals(airSpeed + (-.12 + .03 * .8 - airSpeed) * .15, s.vx, 1e-8);
        for (int i = 0; i < 20; i++) {
            LeafDrift.step(s, surface - .02, current, rng);
            LeafDrift.afterMove(s, s.speed(), rng);
        }
        assertTrue(s.vx < 0 && s.vz > 0);
        LeafDrift.step(s, surface - .02, LeafDrift.Sample.DRY, rng);
        assertEquals(LeafDrift.Mode.FALL, s.mode);
    }

    @Test @Tag("wg-followup") void directlyOverWaterTheRealFlightAdapterPreservesTheStartingRoll() throws Exception {
        assertTrue(AutumnLeaves.nearWater(-9, 68, 17, .9, 0,
                (x, z, low, high) -> x == -9 && z == 17 && low <= 63 && high >= 63));
        var advance = RiverLeafParticle.class.getDeclaredMethod("advanceFlight",
                WeatherVisuals.Flight.class, LeafDrift.State.class);
        var drift = LeafDrift.State.falling(.9, 0, 1, new Random(243));
        client.wind(.9, 0, 0);
        var leaf = client.flight(drift.phi);
        for (int tick = 0; tick < 50; tick++) {
            float previous = leaf.roll();
            assertEquals(previous, advance.invoke(null, leaf, drift));
            assertTrue(Math.abs(leaf.roll() - previous) < .2);
            assertEquals(leaf.vx(), drift.vx);
            assertEquals(leaf.vy(), drift.vy);
            assertEquals(leaf.vz(), drift.vz);
        }
    }

    @Test @Tag("wg-followup") void seedingAndCrownSheddingAgreeOnTheWindThreshold() throws Exception {
        var upstream = RiverLeafDrift.class.getDeclaredMethod("galeSeed", boolean.class, double.class, double.class);
        for (int ms = 0; ms <= 45; ms++) {
            double speed = ms / 20.0;
            client.wind(speed, 0, 0);
            double seed = (double) upstream.invoke(null, true, speed, 0);
            double bid = AutumnLeaves.leafRates(14, 0, 0, AutumnLeaves.galeIntensity(true, speed, 0)).gale();
            assertEquals(ms > 4, seed > 0);
            assertEquals(seed > 0, client.shedding(bid) > 0);
        }
    }
}

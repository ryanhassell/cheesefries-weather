package org.realisticworldgen.planet.atmosphere;

import org.cheesefries.weather.CloudHorizon;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.planet.PlanetConfig.Topology;

import static org.junit.jupiter.api.Assertions.*;

class CloudHorizonTests {
    private static WeatherFrame packet(int tick, int centreCover, byte neighbour, Topology topology) {
        int side = 32;
        byte[] grid = new byte[side * side * WeatherFrame.CELL_BYTES];
        for (int i = 0; i < side * side; i++) {
            int offset = i * WeatherFrame.CELL_BYTES;
            boolean centre = i == 16 * side + 17;
            grid[offset] = (byte) (centre ? centreCover : 224);
            grid[offset + 13] = (byte) (centre ? 90 : 63);
            grid[offset + 14] = 12;
            grid[offset + 17] = centre ? (centreCover == 12 ? LayerStack.NONE : LayerStack.STRATUS) : neighbour;
        }
        var frame = new WeatherFrame(tick / 100, tick, 42, 0, 0, side, side, side, side, 512, topology,
                0, 0, .25f, grid, new CellRec[0], new SysRec[0], 0);
        return WeatherFrame.packetWindow(frame, 16, 16);
    }

    @Test void nearestCellCrossesTheTypeThresholdButTheSurroundingDeckPersists() {
        for (Topology topology : new Topology[]{Topology.BOUNDED, Topology.WRAPPED}) {
            var a = packet(100, 12, LayerStack.STRATUS, topology);
            var b = packet(200, 13, LayerStack.STRATUS, topology);
            double x = topology == Topology.WRAPPED ? 768 + 16384 : 768;
            var sample = new WeatherSample();
            sample.textureless = true;
            WeatherSampler.sample(a, b, x, 63, 256, Double.NaN, 149.99, null, sample);
            float cover = sample.cloudLow;
            assertTrue(cover > .45);
            assertEquals(LayerStack.NONE, sample.lowType);
            assertEquals(LayerStack.STRATUS, CloudHorizon.fallback(LayerStack.CUMULUS, sample, b, x, 256));
            assertEquals(LayerStack.NONE, sample.lowType);
            WeatherSampler.sample(a, b, x, 63, 256, Double.NaN, 150.01, null, sample);
            assertEquals(cover, sample.cloudLow, .00001);
            assertEquals(LayerStack.STRATUS, sample.lowType);
        }
    }

    @Test void doNotInventDecksOrOverrideFogConvectionAndExplicitTypes() {
        var s = new WeatherSample();
        s.cloudLow = .5f;
        var deck = packet(200, 13, LayerStack.STRATUS, Topology.BOUNDED);
        for (byte type : new byte[]{LayerStack.NONE, LayerStack.CUMULUS, LayerStack.FOG}) {
            var other = packet(200, 13, type, Topology.BOUNDED);
            assertEquals(LayerStack.CUMULUS, CloudHorizon.fallback(LayerStack.CUMULUS, s, other, 768, 256));
        }
        assertEquals(LayerStack.CUMULUS, CloudHorizon.fallback(LayerStack.CUMULUS, s, null, 768, 256));
        assertEquals(LayerStack.CUMULUS, CloudHorizon.fallback(LayerStack.CUMULUS, s, deck, 4352, 256));
        for (byte type : new byte[]{LayerStack.CUMULUS, LayerStack.FOG}) {
            s.lowType = type;
            assertEquals(type, CloudHorizon.fallback(type, s, deck, 768, 256));
        }
        s.lowType = LayerStack.NONE;
        s.cloudConvective = .1f;
        assertEquals(LayerStack.CUMULUS, CloudHorizon.fallback(LayerStack.CUMULUS, s, deck, 768, 256));
        s.cloudConvective = 0;
        s.cloudLow = .05f;
        assertEquals(LayerStack.CUMULUS, CloudHorizon.fallback(LayerStack.CUMULUS, s, deck, 768, 256));
    }

    @Test void traceCoverApproachesTheOtherSlabWithoutChangingCover() {
        var ridge = new LayerStack();
        var flat = new LayerStack();
        ridge.lowType = LayerStack.CUMULUS;
        flat.lowType = LayerStack.STRATOCUMULUS;
        ridge.lowCover = ridge.midCover = ridge.highCover = .0000004f;
        flat.lowCover = flat.midCover = flat.highCover = 1;
        ridge.lowBaseY = 326; ridge.lowTopY = 366;
        flat.lowBaseY = 171; flat.lowTopY = 231;
        ridge.midBaseY = 376; ridge.midTopY = 406;
        flat.midBaseY = 291; flat.midTopY = 331;
        ridge.highBaseY = 562; ridge.highTopY = 590;
        flat.highBaseY = 463; flat.highTopY = 493;
        for (boolean reverse : new boolean[]{false, true}) {
            var out = new LayerStack();
            out.lowCover = out.midCover = out.highCover = .5000002f;
            out.lowType = LayerStack.CUMULUS;
            CloudHorizon.overlap(reverse ? flat : ridge, reverse ? ridge : flat, .5, out);
            assertEquals(171, out.lowBaseY, .002);
            assertEquals(231, out.lowTopY, .002);
            assertEquals(LayerStack.STRATOCUMULUS, out.lowType);
            assertEquals(291, out.midBaseY, .002);
            assertEquals(331, out.midTopY, .002);
            assertEquals(463, out.highBaseY, .002);
            assertEquals(493, out.highTopY, .002);
            assertEquals(.5000002f, out.lowCover);
            assertEquals(.5000002f, out.midCover);
            assertEquals(.5000002f, out.highCover);
        }
    }

    @Test void groundFogDoesNotBecomeACloudWallAtTheWindowMidpoint() {
        var near = new LayerStack().clear(63);
        near.lowType = LayerStack.FOG;
        near.lowCover = 1;
        near.lowTopY = near.fogTopY = 92;
        var far = new LayerStack().clear(63);
        far.lowBaseY = 135;
        far.lowTopY = 189;
        for (byte type : new byte[]{LayerStack.STRATOCUMULUS, LayerStack.CUMULUS}) {
            far.lowType = type;
            far.lowCover = type == LayerStack.CUMULUS ? .4f : 224 / 255f;
            float previous = far.lowCover;
            for (int x = 1; x < 1024; x++) {
                double u = x / 1024.0, t = u * u * (3 - 2 * u);
                // AtmosphereCloudSource.blend selects one type after mixing both covers.
                var out = new LayerStack();
                out.lowType = t < .5 ? type : LayerStack.FOG;
                out.lowCover = (float) (t * near.lowCover + (1 - t) * far.lowCover);
                out.lowBaseY = (float) (t * near.lowBaseY + (1 - t) * far.lowBaseY);
                out.lowTopY = (float) (t * near.lowTopY + (1 - t) * far.lowTopY);
                out.fogTopY = near.fogTopY;
                CloudHorizon.overlap(near, far, t, out);
                assertEquals(near.fogTopY, out.fogTopY);
                if (x < 512) {
                    assertEquals(type, out.lowType);
                    assertTrue(out.lowCover > 0 && out.lowCover <= previous);
                    assertEquals(far.lowBaseY, out.lowBaseY);
                    assertEquals(far.lowTopY, out.lowTopY);
                } else {
                    assertEquals(LayerStack.FOG, out.lowType);
                    if (x <= 768) assertEquals(0f, out.lowCover);
                }
                if (x <= 512) assertTrue(Math.abs(previous - out.lowCover) < .003);
                previous = out.lowCover;
            }
            assertEquals(near.lowCover, previous, .0001);
        }
    }

    @Test void leaveEstablishedOrAbsentLayersAndJoinedDecksAlone() {
        var a = new LayerStack();
        var b = new LayerStack();
        var out = new LayerStack();
        out.lowBaseY = 199;
        out.midBaseY = 250;
        b.lowCover = b.midCover = .9f;
        for (float cover : new float[]{0, .05f, .8f}) {
            a.lowCover = a.midCover = cover;
            CloudHorizon.overlap(a, b, .5, out);
            assertEquals(199, out.lowBaseY);
            assertEquals(250, out.midBaseY);
        }
        a.lowCover = a.midCover = .001f;
        a.nimbostratus = true;
        CloudHorizon.overlap(a, b, .5, out);
        assertEquals(199, out.lowBaseY);
        assertEquals(250, out.midBaseY);
        a.nimbostratus = false;
        a.lowType = LayerStack.FOG;
        CloudHorizon.overlap(a, b, .5, out);
        assertEquals(199, out.lowBaseY);
    }
}

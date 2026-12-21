package org.cheesefries.weather;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.CloudPalette;
import org.realisticworldgen.client.clouds.gpu.CloudFrameValues;
import org.realisticworldgen.planet.atmosphere.CloudGeometry;
import static org.junit.jupiter.api.Assertions.*;

class CloudLookTests {
    private static LayerStack scene(float low, float mid, float high) {
        var layers = new LayerStack();
        layers.lowType = LayerStack.STRATOCUMULUS;
        layers.lowCover = low;
        layers.midCover = mid;
        layers.highCover = high;
        layers.lowBaseY = 120;
        layers.highTopY = 540;
        return layers;
    }

    @Test void mixedPhaseAgreesAcrossTheNearFarBoundary() {
        for (int i = 0; i <= 100; i++) {
            double rate = i * CloudGeometry.P0 / 100;
            for (double phase : new double[]{0, .25, .5, .75, 1}) {
                float rain = (float) -Math.expm1(-rate * phase / CloudGeometry.P0);
                float snow = (float) -Math.expm1(-rate * (1 - phase) / CloudGeometry.P0);
                assertEquals(CloudLook.distantWet(rate), CloudLook.wet(rain, snow), 1e-6);
            }
        }
    }

    @Test void fairCloudsKeepTheirGrowingTopsAndSeparateBases() {
        var layer = scene(.35f, 0, 0);
        layer.lowType = LayerStack.CUMULUS;
        layer.lowTopY = layer.lowBaseY + 12;
        CloudLook.distribute(layer, 0);
        assertEquals(.196f, layer.lowCover, 1e-6f);
        assertEquals(120, layer.lowBaseY);
        assertTrue(layer.lowTopY - layer.lowBaseY >= 90);
    }

    @Test void dryDecksShareOneBudget() {
        for (int i=0; i<=20; i++) for (int j=0; j<=20; j++) for (int k=0; k<=20; k++) {
            LayerStack out = scene(i/20f, j/20f, k/20f);
            CloudLook.distribute(out, 0);
            assertTrue(out.lowCover + out.midCover + out.highCover <= .240001f);
            assertEquals(i > 0, out.lowCover > 0);
            assertEquals(j > 0, out.midCover > 0);
            assertEquals(k > 0, out.highCover > 0);
            assertEquals(120, out.lowBaseY);
            assertEquals(540, out.highTopY);
        }
    }

    @Test void wetNearAndFarMeetAndOnlyHeavyRainClosesTheSky() {
        float prev = 0;
        for (int i=0; i<=100; i++) {
            float rain = i/100f;
            float wet = CloudLook.wet(rain, 0);
            assertEquals(wet,CloudLook.wet(0,rain));
            if(i<100) assertEquals(wet, CloudLook.distantWet(-Math.log1p(-rain)*CloudGeometry.P0), .00001);
            LayerStack out = scene(1,1,1);
            CloudLook.distribute(out, wet);
            assertTrue(out.lowCover >= prev && out.lowCover <= 1);
            if(i>0) assertTrue(out.lowCover-prev < .025f);
            if(i==15) assertTrue(out.lowCover + out.midCover + out.highCover < .54);
            prev=out.lowCover;
        }
        assertEquals(1,prev);
    }

    @Test void noFakeRainOrFogLoss() {
        LayerStack out = scene(.9f,0,0);
        out.lowType = LayerStack.FOG;
        out.fogTopY = 87;
        CloudLook.distribute(out,CloudLook.wet(Float.NaN,Float.POSITIVE_INFINITY));
        assertEquals(.9f,out.lowCover);
        assertEquals(87,out.fogTopY);
        assertEquals(0,out.midCover);
        assertEquals(0,out.highCover);
        assertEquals(0,CloudLook.distantWet(Double.NaN));
    }

    @Test void brighterDaytimeUnderfacesWithoutGlowingAtNight() {
        for(int style=0;style<3;style++) for(int time:new int[]{6000,18000}) for(float wet:new float[]{0,1}) {
            double darkness = CloudLook.shade(.8f,wet);
            var v = CloudFrameValues.of(new CloudFrameValues.Inputs(time,CloudPalette.lightRainFromSkyDarkness(darkness),
                    0,0,512,72,63,2048,0,style,8,darkness),0);
            float bottom=v.bottomR,side=v.sideR;
            CloudLook.daylight(v,wet);
            if(wet==1 || time==18000) {
                assertEquals(bottom,v.bottomR);
                assertEquals(side,v.sideR);
            } else assertTrue(v.bottomR>bottom && v.sideR>side);
        }
    }
}

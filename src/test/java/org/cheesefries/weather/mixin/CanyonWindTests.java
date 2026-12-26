package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.Air;

import static org.junit.jupiter.api.Assertions.*;

class CanyonWindTests {
    private static final String GRIT = "ambient.slot_canyon.grain";

    private static float call(Air.State s, String id, float gain) throws Exception {
        var hook = CanyonWindMixin.class.getDeclaredMethod("cheesefries$canyonWind", Air.State.class,
                String.class, double.class, double.class, double.class, float.class, float.class, Operation.class);
        hook.setAccessible(true);
        float[] heard = {0};
        Operation<Boolean> gate = args -> {
            assertArrayEquals(new Object[]{s, id, 3.5, 68.5, -2.5, args[5], .97F}, args);
            assertEquals(0, heard[0]);
            heard[0] = (float) args[5];
            return false;
        };
        assertEquals(false, hook.invoke(new CanyonWindMixin() {}, s, id, 3.5, 68.5, -2.5, gain, .97F, gate));
        return heard[0];
    }

    @Test void gritTracksPhysicalWindInsteadOfPeakingInABreeze() throws Exception {
        var s = new Air.State();
        s.localWeather = true;
        for (double speed : new double[]{0, 1.9, 6.4, Double.NaN, Double.POSITIVE_INFINITY}) {
            s.wind = speed / 20;
            assertEquals(0, call(s, GRIT, 1.08F));
        }
        s.wind = 15.2 / 20;
        assertEquals(.0375F, call(s, GRIT, 1.08F), 1e-6F);
        for (double speed : new double[]{24, 40}) {
            s.wind = speed / 20;
            assertEquals(.075F, call(s, GRIT, 1.08F));
            assertEquals(.01F, call(s, GRIT, .01F));
        }
    }

    @Test void noGritInDeepShelterOrUnderwaterAndOtherVoicesPassThrough() throws Exception {
        var s = new Air.State();
        s.localWeather = true;
        s.wind = 1.2;
        s.underground = true;
        assertEquals(0, call(s, GRIT, 1.08F));
        s.underground = false;
        s.underwater = true;
        assertEquals(0, call(s, GRIT, 1.08F));
        assertEquals(.75F, call(s, "ambient.salar.crack", .75F));
        s.localWeather = false;
        assertEquals(.4F, call(s, GRIT, .4F));
    }
}

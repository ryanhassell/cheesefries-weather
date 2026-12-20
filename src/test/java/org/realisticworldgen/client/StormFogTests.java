package org.realisticworldgen.client;

import net.minecraft.client.renderer.fog.FogData;
import org.cheesefries.weather.WeatherClient;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

class StormFogTests {
    private static Method handler() throws Exception {
        var method = Class.forName("org.cheesefries.weather.mixin.StormFogMixin").getDeclaredMethod(
                "cheesefries$stormStart", FogData.class, FogDensity.Snapshot.class, double.class,
                double.class, CallbackInfo.class);
        method.setAccessible(true);
        return method;
    }

    private static FogData rain(double amount) {
        var fog = new FogData();
        fog.environmentalStart = -160 * (float) amount;
        fog.environmentalEnd = 1024 - 256 * (float) amount;
        fog.skyEnd = 256;
        fog.cloudEnd = 2048;
        fog.color.set(.3f, .4f, .5f, 1);
        return fog;
    }

    private static double near(FogData fog, double distance) {
        return (distance - fog.environmentalStart) / (fog.environmentalEnd - fog.environmentalStart);
    }

    @Test void addedStormLimitsKeepTheIncomingCameraOpacityAcrossTheSlider() throws Exception {
        var client = new WeatherClient();
        var hook = handler();
        var option = FogDensityOption.OPTION;
        var value = option.getClass().getDeclaredField("value");
        value.setAccessible(true);
        var saved = option.get();
        try {
            for (int step = 0; step <= 40; step++) {
                value.set(option, step);
                double slider = FogDensityOption.density();
                for (double rain : new double[]{.15, .5, 1}) {
                    for (double deck : new double[]{0, .5, 1}) {
                        for (boolean sand : new boolean[]{true, false}) {
                            for (double strength : new double[]{0, .15, .45, .75, 1}) {
                                var fog = rain(rain);
                                var before = FogDensity.Snapshot.of(fog);
                                double eye = near(fog, 0);
                                client.mist(fog, 0, 0, deck, 256, 256);
                                AirSky.applyEventFog(fog, strength, sand ? strength : 0, sand ? 0 : strength);
                                double obscurity = Math.max(deck, strength);
                                FogDensity.scale(fog, before, slider, obscurity);
                                var scaled = FogDensity.Snapshot.of(fog);
                                // Plain JUnit has no Mixin transformation. Run the actual return hook.
                                hook.invoke(null, fog, before, slider, obscurity, null);
                                assertEquals(eye, near(fog, 0), 1e-6);
                                assertTrue(near(fog, 2) > eye);
                                assertEquals(scaled.end(), fog.environmentalEnd);
                                assertEquals(scaled.skyEnd(), fog.skyEnd);
                                assertEquals(scaled.cloudEnd(), fog.cloudEnd);
                                if (step == 0) assertEquals(before, FogDensity.Snapshot.of(fog));
                                if (step == 20 && strength == 1)
                                    assertEquals(sand ? 8 : 10, fog.environmentalEnd);
                            }
                        }
                    }
                }
            }
        } finally {
            value.set(option, saved);
        }
    }

    @Test void anExistingCloserLimitAndAnAboveZeroStartStayUntouched() throws Exception {
        var hook = handler();
        for (float start : new float[]{-3, 0, 2}) {
            var fog = rain(1);
            fog.environmentalStart = start;
            fog.environmentalEnd = 6;
            var before = FogDensity.Snapshot.of(fog);
            hook.invoke(null, fog, before, 1., 1., null);
            assertEquals(before, FogDensity.Snapshot.of(fog));
            if (start >= 0) {
                fog.environmentalEnd = 4;
                hook.invoke(null, fog, before, 1., 1., null);
                assertEquals(start, fog.environmentalStart);
            }
        }
    }
}

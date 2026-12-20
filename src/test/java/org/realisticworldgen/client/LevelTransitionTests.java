package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.world.level.material.FogType;
import org.cheesefries.weather.WeatherClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;

class LevelTransitionTests {
    private final WeatherClient client = new WeatherClient();
    private final WeatherVisuals previous = WeatherVisuals.current();
    private AtmosphereSkyMapping.Smoother sky;
    private ClientLevelEvents.AfterClientLevelChange change;

    private static Field field(Class<?> owner, String name) throws Exception {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @BeforeEach void arriveInStorm() throws Exception {
        // Plain JUnit has no Mixin transformer. Bind the invoker's actual target here.
        var callback = WeatherClient.class.getDeclaredMethod("levelChange", Runnable.class);
        callback.setAccessible(true);
        change = (ClientLevelEvents.AfterClientLevelChange) callback.invoke(client, (Runnable) AtmosphereSky::forget);
        WeatherVisuals.install(client);
        sky = (AtmosphereSkyMapping.Smoother) field(AtmosphereSky.class, "SMOOTHER").get(null);
        AtmosphereSky.forget();
        AirSky.forget();
        storm();
        CloudFog.capture(frame());
    }

    private void storm() throws Exception {
        var input = new AtmosphereSkyMapping.Input(true, 1, 1, true, 8, 1, 1, 130, 84, 256);
        for (int tick = 0; tick < 60; tick++) sky.step(input);
        field(AtmosphereSky.class, "running").setBoolean(null, true);
        field(AirSky.class, "bank").setDouble(null, 1);
        field(AirSky.class, "eventSand").setDouble(null, 1);
        field(AirSky.class, "eventObscurity").setDouble(null, 1);
        client.wind(1, 0, 1);
    }

    private static FogData frame() {
        var fog = new FogData();
        fog.environmentalEnd = 1024;
        fog.cloudEnd = 2048;
        fog.skyEnd = 256;
        fog.color.set(.2f, .3f, .6f, 1);
        AirSky.apply(fog, FogType.NONE);
        return fog;
    }

    @AfterEach void restore() {
        WeatherVisuals.install(previous);
        AirSky.forget();
        AtmosphereSky.forget();
        CloudFog.capture(null);
    }

    @Test void repeatedFramesKeepTheStormUntilTheLevelChanges() throws Exception {
        for (int frame = 0; frame < 20; frame++) {
            assertEquals(8, frame().environmentalEnd);
            assertEquals(8, CloudFog.environmentalEnd());
            assertEquals(1, sky.cloudShare());
            assertTrue(client.shedding(20) > 0);
        }
        change.afterLevelChange(null, null);
        assertFalse(field(AtmosphereSky.class, "running").getBoolean(null));
        assertEquals(Double.POSITIVE_INFINITY, CloudFog.environmentalEnd());
        assertEquals(0, AirSky.bank());
        assertEquals(0, sky.cloudShare());
        assertEquals(0, sky.rain());
        assertEquals(0, sky.thunder());
        assertEquals(0, client.shedding(20));

        new Air.State().beginLevel(new Object(), new Object());
        field(AtmosphereSky.class, "running").setBoolean(null, true);
        for (int tick = 1; tick <= 60; tick++) {
            sky.step(AtmosphereSkyMapping.Input.clear(256));
            var fog = frame();
            assertEquals(1024, fog.environmentalEnd, "stale fog at tick " + tick);
            assertEquals(2048, fog.cloudEnd);
            assertEquals(256, fog.skyEnd);
        }
        storm();
        assertEquals(8, frame().environmentalEnd);
        assertEquals(1, sky.cloudShare());
    }

    @Test void underwaterTintExpiresBeforeTheFirstDestinationTick() throws Exception {
        field(WaterLight.class, "under").setBoolean(null, true);
        field(WaterLight.class, "tintShare").setFloat(null, .7f);
        field(AirSky.class, "murk").setDouble(null, 1);
        var fog = new FogData();
        fog.environmentalEnd = fog.skyEnd = fog.cloudEnd = 64;
        AirSky.apply(fog, FogType.WATER);
        assertEquals(10, fog.environmentalEnd);
        change.afterLevelChange(null, null);
        change.afterLevelChange(null, null);
        assertFalse(WaterLight.under());
        assertEquals(0, WaterLight.tintShare());
        fog.environmentalEnd = fog.skyEnd = fog.cloudEnd = 64;
        AirSky.apply(fog, FogType.WATER);
        assertEquals(64, fog.environmentalEnd);
    }
}

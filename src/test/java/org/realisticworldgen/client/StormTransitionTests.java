package org.realisticworldgen.client;

import net.minecraft.client.renderer.fog.FogData;
import org.cheesefries.weather.StormTransition;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.PlanetConfig.Topology;
import org.realisticworldgen.planet.WeatherEventState;
import org.realisticworldgen.planet.atmosphere.SkyTravelTests;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.planet.WeatherEventState.Kind.BLIZZARD;
import static org.realisticworldgen.planet.WeatherEventState.Kind.SANDSTORM;

class StormTransitionTests {
    private static Field field(String name) throws Exception {
        var field = AirSky.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static FogData scene() {
        var fog = new FogData();
        fog.environmentalEnd = 1024;
        fog.cloudEnd = 2048;
        fog.skyEnd = 256;
        fog.color.set(.2f, .3f, .6f, .75f);
        return fog;
    }

    @Test void localGloomUsesTheSameCameraCoverageAsRain() throws Exception {
        var method = Class.forName("org.cheesefries.weather.mixin.StormTransitionMixin")
                .getDeclaredMethod("cheesefries$localGloom", double.class, Air.State.class);
        method.setAccessible(true);
        var previous = AtmosphereView.player();
        var air = new Air.State();
        double gloom = AirStorm.gloom(.91, 0, 1);
        assertTrue(gloom > 0);
        try {
            for (var topology : new Topology[]{Topology.BOUNDED, Topology.WRAPPED}) {
                var west = SkyTravelTests.window(topology, 0, 4);
                var east = SkyTravelTests.window(topology, 4, 4);
                for (double alpha : new double[]{0, .5, 1}) {
                    var now = SkyTravelTests.sample(west, east, alpha);
                    AtmosphereView.publishForTest(now);
                    for (double x : new double[]{-.125, .125, 256, 1024.125}) {
                        air.x = x;
                        air.localWeather = true;
                        assertEquals(CameraRain.covered(now, x, 0) ? gloom : 0,
                                (double) method.invoke(null, gloom, air));
                        air.localWeather = false;
                        assertEquals(gloom, (double) method.invoke(null, gloom, air));
                    }
                }
            }
        } finally {
            AtmosphereView.publishForTest(previous);
        }
    }

    @Test void openingAndShelteringKeepTheDistantBandFromSnapping() {
        for (boolean dust : new boolean[]{true, false}) {
            for (double slider : new double[]{1, 2}) {
                var last = scene();
                for (int tick = 1; tick <= 160; tick++) {
                    double amount = Math.min(tick, 160 - tick) * AirSky.EASE;
                    var fog = scene();
                    var before = FogDensity.Snapshot.of(fog);
                    AirSky.applyEventFog(fog, amount, dust ? amount : 0, dust ? 0 : amount);
                    float end = fog.environmentalEnd;
                    StormTransition.limit(fog, before.end(), before.skyEnd(), before.cloudEnd(), amount, slider);
                    FogDensity.scale(fog, before, slider, amount);
                    if (slider == 1 || end <= 96 * slider)
                        assertEquals(FogDensity.end(before.end(), end, slider, FogDensity.minEnd(amount, slider)),
                                fog.environmentalEnd, "default and whiteout must match the original policy");
                    if (tick == 1 || tick == 159) assertTrue(fog.cloudEnd > 1300);
                    if (tick == 80) assertEquals(fog.environmentalEnd, fog.cloudEnd);
                    if (tick == 160) assertEquals(before, FogDensity.Snapshot.of(fog));
                    double delta = Math.min(1, 288 / fog.environmentalEnd) - Math.min(1, 288 / last.environmentalEnd);
                    assertTrue(Math.abs(delta) < .4, "terrain at tick " + tick + " jumped by " + delta);
                    last = fog;
                }
            }
        }
    }

    @Test void higherDensityNeverOpensTheHorizonOrClearsIncomingMist() {
        for (int tick = 1; tick <= 40; tick++) {
            double amount = tick * AirSky.EASE;
            for (int sky : new int[]{128, 256, 384, 512}) {
                for (float prior : new float[]{1024, 768, 320, 96, 5}) {
                    var last = scene();
                    last.skyEnd = sky;
                    for (int step = 0; step <= 40; step++) {
                        var fog = scene();
                        fog.skyEnd = sky;
                        var before = FogDensity.Snapshot.of(fog);
                        fog.environmentalEnd = prior;
                        AirSky.applyEventFog(fog, amount, amount, 0);
                        double slider = FogDensityOption.density(step);
                        StormTransition.limit(fog, prior, sky, before.cloudEnd(), amount, slider);
                        assertTrue(fog.environmentalEnd <= prior);
                        FogDensity.scale(fog, before, slider, amount);
                        assertTrue(fog.environmentalEnd <= last.environmentalEnd + .001);
                        assertTrue(fog.skyEnd <= last.skyEnd + .001);
                        assertTrue(fog.cloudEnd <= last.cloudEnd + .001);
                        last = fog;
                    }
                }
            }
        }
    }

    @Test void traceDustAtTheWallEdgeCannotBorrowBlizzardStrength() throws Exception {
        var mixin = Class.forName("org.cheesefries.weather.mixin.StormTransitionMixin");
        var hook = mixin.getDeclaredMethod("cheesefries$wallShare",
                org.spongepowered.asm.mixin.injection.callback.CallbackInfo.class);
        var shadow = mixin.getDeclaredField("eventSand");
        hook.setAccessible(true);
        shadow.setAccessible(true);
        var sand = field("eventSand");
        var snow = new WeatherEventState(BLIZZARD, .5f, 0, false, 25);
        var clearOfWall = scene();
        AirSky.applyEventFog(clearOfWall, .5, 0, .5);
        try {
            for (double distance : new double[]{160, 159.875, 80, 0}) {
                AirSky.forget();
                SandLook.set(new SandLook.Wall(-distance, 0, -distance, 0, 1, 0, 63, 1, .84f, .68f, .46f),
                        distance);
                for (int tick = 0; tick < 90; tick++) {
                    AirSky.tickEventFog(snow, false, false, true);
                    // Apply the return hook to the paired smoother's field without a Mixin loader.
                    shadow.setDouble(null, sand.getDouble(null));
                    hook.invoke(null, new Object[]{null});
                    sand.setDouble(null, shadow.getDouble(null));
                    assertEquals(AirSky.eventDust(), sand.getDouble(null), 1e-8);
                }
                double dust = sand.getDouble(null);
                assertEquals(DustWallLook.fogShare(distance), dust, 1e-8);
                var fog = scene();
                if (dust > .001) StormTransition.blend(fog, Math.max(.5, dust), dust, .5, AirSky::applyEventFog);
                else AirSky.applyEventFog(fog, .5, dust, .5);
                if (distance > 159) assertEquals(clearOfWall.environmentalEnd, fog.environmentalEnd);
                else assertTrue(fog.environmentalEnd < clearOfWall.environmentalEnd);
            }
        } finally {
            shadow.setDouble(null, 0);
            AirSky.forget();
        }
    }

    @Test void snowAndSandHandoversKeepTheHorizonBetweenTheirOwnLimits() throws Exception {
        var strength = field("eventObscurity");
        var sand = field("eventSand");
        var snow = field("eventBlizzard");
        var events = new WeatherEventState[]{new WeatherEventState(BLIZZARD, 1, 0, false, 22),
                new WeatherEventState(SANDSTORM, 1, 0, false, 22)};
        try {
            for (int from = 0; from <= 1; from++) {
                AirSky.forget();
                double last = 0;
                for (int tick = -90; tick <= 90; tick++) {
                    AirSky.tickEventFog(events[tick <= 0 ? from : 1 - from], false, false, true);
                    if (tick < 0) continue;
                    var fog = scene();
                    double opacity = strength.getDouble(null);
                    double dust = sand.getDouble(null), ice = snow.getDouble(null);
                    if (dust > .001 && ice > .001)
                        StormTransition.blend(fog, opacity, dust, ice, AirSky::applyEventFog);
                    else AirSky.applyEventFog(fog, opacity, dust, ice);
                    assertTrue(fog.environmentalEnd >= 10 && fog.environmentalEnd <= 15);
                    if (tick > 0) assertEquals(last, fog.environmentalEnd, .1, "tick " + tick);
                    assertEquals(fog.environmentalEnd, fog.skyEnd);
                    assertEquals(fog.environmentalEnd, fog.cloudEnd);
                    assertEquals(.75f, fog.color.w);
                    last = fog.environmentalEnd;
                }
            }
        } finally {
            AirSky.forget();
        }
    }

    @Test void cancellingMidTransitionReleasesTheLastTracesOfBothStorms() {
        float previous = 0;
        for (int tick = 0; tick < 35; tick++) {
            double sand = (35 - tick) * .0125, snow = sand + .005;
            var fog = scene();
            StormTransition.blend(fog, .88 - tick * .0125, sand, snow, AirSky::applyEventFog);
            assertTrue(fog.environmentalEnd >= previous);
            assertTrue(fog.environmentalEnd < 2 * previous || tick == 0);
            previous = fog.environmentalEnd;
        }
        assertTrue(previous > 384, "last overlapping tick should already be clearing");
    }

    @Test void aShorterIncomingRestrictionAlwaysWins() {
        var fog = scene();
        fog.environmentalStart = -1;
        fog.environmentalEnd = 5;
        fog.skyEnd = 4;
        fog.cloudEnd = 3;
        StormTransition.blend(fog, 1, .5, .5, AirSky::applyEventFog);
        assertEquals(-1, fog.environmentalStart);
        assertEquals(5, fog.environmentalEnd);
        assertEquals(4, fog.skyEnd);
        assertEquals(3, fog.cloudEnd);
    }

    @Test void sandColorsTheSceneOnceAndStandaloneDustIsRetained() throws Exception {
        var mixin = Class.forName("org.cheesefries.weather.mixin.StormTransitionMixin");
        var tail = mixin.getDeclaredMethod("cheesefries$remainingDust", double.class);
        tail.setAccessible(true);
        var sand = mixin.getDeclaredField("eventSand");
        var obscurity = mixin.getDeclaredField("eventObscurity");
        sand.setAccessible(true);
        obscurity.setAccessible(true);
        try {
            for (double amount : new double[]{.0125, .25, .5, .75, .88, 1}) {
                sand.setDouble(null, amount);
                obscurity.setDouble(null, amount);
                var fog = scene();
                var separate = scene();
                SandstormFogPolicy.apply(fog, amount);
                SandstormFogPolicy.tint(separate, amount);
                assertEquals(separate.color, fog.color, "paired policy already adds the wall tint");
                var once = FogDensity.Snapshot.of(fog);
                SandstormFogPolicy.tint(fog, (double) tail.invoke(null, amount));
                assertEquals(once, FogDensity.Snapshot.of(fog));
                sand.setDouble(null, 0);
                assertEquals(amount, (double) tail.invoke(null, amount));
                obscurity.setDouble(null, 0);
                assertEquals(amount, (double) tail.invoke(null, amount));
            }
        } finally {
            sand.setDouble(null, 0);
            obscurity.setDouble(null, 0);
        }
    }
}

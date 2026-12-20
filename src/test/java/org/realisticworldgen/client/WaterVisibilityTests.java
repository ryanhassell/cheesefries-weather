package org.realisticworldgen.client;

import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.FogType;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.BlueGrottoOptics;
import org.realisticworldgen.planet.BlueGrottos;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WaterVisibilityTests {
    private static Field field(Class<?> type, String name) throws Exception {
        var f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    @Test void dryBanksDoNotContributeToEitherBedCountAtPositiveOrNegativeHeights() throws Exception {
        var mixin = Class.forName("org.cheesefries.weather.mixin.WaterTravelMixin");
        var skip = mixin.getDeclaredMethod("cheesefries$dryBank", boolean.class, Air.State.class);
        skip.setAccessible(true);
        var cursor = field(mixin, "POS");
        var saved = cursor.get(null);
        var pos = new BlockPos.MutableBlockPos();
        var state = new Air.State();
        try {
            cursor.set(null, pos);
            for (int eye : new int[]{-10, 0, 63}) for (double height : new double[]{0, .01, .99}) {
                state.y = eye + height;
                for (int depth : new int[]{0, 1, 2, 39}) {
                    pos.set(-16, eye - depth, 15);
                    assertEquals(depth == 0, skip.invoke(null, false, state));
                    assertEquals(true, skip.invoke(null, true, state));
                }
            }
        } finally {
            cursor.set(null, saved);
        }
    }

    private static FogData scene(float end) {
        var fog = new FogData();
        fog.color.set(.48f, .6f, .8f, .7f);
        fog.environmentalStart = -3;
        fog.environmentalEnd = end;
        fog.skyEnd = 96;
        fog.cloudEnd = 192;
        return fog;
    }

    @Test void onlyImmersedCameraGetsGrottoLightAndSedimentFog() throws Exception {
        AirSky.forget();
        try {
            field(WaterLight.class, "under").setBoolean(null, true);
            var light = (double[]) field(WaterLight.class, "light").get(null);
            AirWater.light(12, true, 6, light);
            field(AirSky.class, "murk").setDouble(null, 1);
            var plain = scene(64);
            AirSky.apply(plain, FogType.WATER);
            assertEquals(10, plain.environmentalEnd);
            assertEquals(10, plain.skyEnd);
            assertEquals(10, plain.cloudEnd);
            assertEquals(-3, plain.environmentalStart);
            assertEquals(.48 * light[0], plain.color.x, 1e-6);

            field(BlueGrottoLight.class, "strength").setDouble(null, 1);
            var blue = scene(6);
            AirSky.apply(blue, FogType.WATER);
            assertEquals(6, blue.environmentalEnd);
            assertTrue(blue.color.z > plain.color.z && blue.color.x < plain.color.x);
            assertEquals(.7f, blue.color.w);
            for (var medium : List.of(FogType.LAVA, FogType.POWDER_SNOW)) {
                var other = scene(3);
                AirSky.apply(other, medium);
                assertEquals(FogDensity.Snapshot.of(scene(3)), FogDensity.Snapshot.of(other));
                assertEquals(scene(3).color, other.color);
            }
        } finally {
            AirSky.forget();
        }
        var clear = scene(64);
        AirSky.apply(clear, FogType.WATER);
        assertEquals(scene(64).color, clear.color);
        assertEquals(64, clear.environmentalEnd);
        assertEquals(0, BlueGrottoLight.strength());
        assertTrue(AirSky.keepSpeck());
    }

    @Test void sedimentCannotTurnTheVanillaNegativeWaterStartIntoExtraCameraFog() throws Exception {
        var mixin = Class.forName("org.cheesefries.weather.mixin.UnderwaterFogMixin");
        var murk = field(mixin, "murk");
        var hook = mixin.getDeclaredMethod("cheesefries$waterStart", FogData.class, FogType.class,
                org.spongepowered.asm.mixin.injection.callback.CallbackInfo.class);
        hook.setAccessible(true);
        try {
            double full = AirWater.turbidity(1, 0, 0, 0, 1);
            // 26.3 defaults to -8..96, with a .25 minimum vision multiplier on entry.
            for (float far : new float[]{6, 10, 24, 48, 96}) {
                double previous = 0;
                for (int step = 0; step <= 80; step++) {
                    double amount = full * step / 80;
                    murk.setDouble(null, amount);
                    var fog = scene(far);
                    fog.environmentalStart = AirWater.start(-8, amount);
                    var color = new org.joml.Vector4f(fog.color);
                    hook.invoke(null, fog, FogType.WATER, null);
                    assertEquals(far, fog.environmentalEnd);
                    assertEquals(color, fog.color);
                    double end = AirWater.end(far, amount);
                    double start = fog.environmentalStart;
                    assertEquals(8 / (far + 8.), -start / (end - start), 1e-6);
                    double atTwo = (2 - start) / (end - start);
                    assertTrue(atTwo >= previous - 1e-6);
                    previous = atTwo;
                    if (far <= 10) assertEquals(-8, start);
                    if (step == 80) assertEquals(Math.min(10, far), end);
                }
            }
            for (var medium : FogType.values()) {
                var fog = scene(96);
                if (medium == FogType.WATER) fog.environmentalStart = 2;
                var original = FogDensity.Snapshot.of(fog);
                hook.invoke(null, fog, medium, null);
                assertEquals(original, FogDensity.Snapshot.of(fog));
            }
        } finally {
            murk.setDouble(null, 0);
        }
    }

    @Test void submergedPortalClearsMurkAndReportsWhenTheNextSurveyRuns() throws Exception {
        var depth = field(WaterLight.class, "depthGate");
        var bed = field(WaterLight.class, "bedGate");
        var sky = field(WaterLight.class, "sky");
        var roof = field(WaterLight.class, "roofed");
        try {
            depth.setInt(null, WaterLight.DEPTH_GATE);
            bed.setInt(null, WaterLight.BED_GATE);
            roof.setBoolean(null, true);
            sky.setInt(null, 0);
            field(WaterLight.class, "under").setBoolean(null, true);
            field(WaterLight.class, "turbidity").setDouble(null, 1);
            AirSky.forget();
            assertFalse(WaterLight.under());
            assertEquals(0, WaterLight.turbidity());
            if (depth.getInt(null) > 1 && bed.getInt(null) > 1) {
                // Neither survey runs. A null level is sufficient until the countdown expires.
                var air = new Air.State();
                air.underwater = true;
                WaterLight.tick(air);
                System.out.printf("Wet portal into clear sky: initial light %.2f, survey counters %d and %d%n",
                        WaterLight.light(0), depth.getInt(null), bed.getInt(null));
            }
            EffectProbe.check(depth.getInt(null) <= 1 && bed.getInt(null) <= 1,
                    "wet portal should remeasure light and sediment on arrival");
            EffectProbe.check(!roof.getBoolean(null) && sky.getInt(null) == 15,
                    "wet portal inherited the old roof or sky light");
        } finally {
            depth.setInt(null, 0);
            bed.setInt(null, 0);
            sky.setInt(null, 15);
            roof.setBoolean(null, false);
            AirSky.forget();
        }
    }

    @Test void liveGrottoDaylightNeedsACompleteUnderwaterPathInTheCameraColumn() {
        record Source(int x, int y, int z) implements BlueGrottoOptics.Source {}
        var columns = List.of(new Source(-2, 60, 0), new Source(-1, 60, 0), new Source(0, 60, 0));
        BlueGrottoOptics.LiveWater clear = (x, y, z) -> true;
        var nodes = BlueGrottoOptics.tree(columns, -2, 60, 0, 6, 24, clear);
        assertEquals(3, nodes.size());
        double t = BlueGrottoOptics.transmission(nodes, -2, 60, 0, 0, 60, 0, clear);
        assertEquals(Math.exp(-2.0 / 6), t, 1e-6);
        assertEquals(t, BlueGrottoOptics.transmission(nodes, -2, 60, 0, 0, 61, 0, clear));
        assertEquals(0, BlueGrottoOptics.transmission(nodes, -2, 60, 0, 0, 60, 1, clear));
        assertEquals(0, BlueGrottoOptics.transmission(nodes, -2, 60, 0, 0, 60, 0, (x, y, z) -> x != -1));
        assertEquals(t, BlueGrottos.daylight(t, 15, true, 0, 0, 0));
        assertTrue(BlueGrottos.daylight(t, 15, true, 0, 1, 1) < .1 * t);
        assertEquals(0, BlueGrottos.daylight(t, 15, false, 0, 0, 0));
        assertEquals(0, BlueGrottos.daylight(t, 0, true, 0, 0, 0));
    }
}

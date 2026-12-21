package org.realisticworldgen.client;

import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.world.level.material.FogType;
import org.cheesefries.weather.OrdinaryFog;
import org.cheesefries.weather.WeatherClient;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.realisticworldgen.client.clouds.HazeModel;
import org.realisticworldgen.client.clouds.gpu.CloudFrameValues;

import static org.junit.jupiter.api.Assertions.*;

class OrdinaryFogTests {
    private final WeatherClient weather = new WeatherClient();

    private static FogData scene(int range) {
        var f = new FogData();
        f.environmentalStart = 320;
        f.environmentalEnd = 1024;
        f.skyEnd = f.renderDistanceEnd = range;
        f.renderDistanceStart = range * .875f;
        f.cloudEnd = 2048;
        f.color.set(.23f, .35f, .51f, .7f);
        return f;
    }

    @Test void saturatedBanksAndSlopesStayClearAcrossSavedSettings() throws Exception {
        var pull = AirSky.class.getDeclaredMethod("pull", FogData.class, float.class, float.class, float.class);
        pull.setAccessible(true);
        for (int range : new int[]{32, 128, 256, 512, 1024}) for (int step = 0; step <= 40; step++) {
            for (int source = 0; source <= 4; source++) {
                var f = scene(range);
                var before = FogDensity.Snapshot.of(f);
                weather.mist(f, source == 0 || source == 4 ? 1 : 0, source == 1 || source == 4 ? 1 : 0,
                        source == 2 || source == 4 ? 1 : 0, source >= 3 ? 0 : range, range);
                OrdinaryFog.mist(f, before);
                pull.invoke(null, f, AirSky.GLOOM_START, AirSky.GLOOM_END, OrdinaryFog.SHARE);
                FogDensity.scale(f, before, step / 20.0, 1);
                assertTrue(f.environmentalStart >= .99 * before.start());
                assertTrue(f.environmentalEnd >= .99 * before.end());
                assertTrue(f.skyEnd >= .99 * before.skyEnd());
                assertTrue(f.cloudEnd >= .99 * before.cloudEnd());
                assertEquals(range, f.renderDistanceEnd);
                assertEquals(range * .875f, f.renderDistanceStart);
                assertEquals(.7f, f.color.w);
                if (step == 0) assertEquals(before, FogDensity.Snapshot.of(f));
            }
        }
    }

    @Test void rainAndHorizonCannotPutAWhiteVeilOverTheCamera() {
        for (int step = 0; step <= 40; step++) {
            double slider = step / 20.0;
            double rain = OrdinaryFog.rain(1, slider);
            double start = -160 * rain, end = 1024 - 256 * rain;
            assertTrue(-start / (end - start) < .001);
            for (float whiteout : new float[]{0, .35f, 1}) {
                var frame = new CloudFrameValues();
                frame.inverseVisibility = (float) (1 / HazeModel.lengthBlocks(1, 1));
                frame.whiteout = whiteout;
                OrdinaryFog.aerial(frame, slider);
                assertEquals(whiteout, frame.whiteout);
                assertTrue(1 - Math.exp(-1024 * frame.inverseVisibility) < .007);
                if (step == 0) assertEquals(0, frame.inverseVisibility);
            }
        }
    }

    @Test void fluidFogBypassesAirAndExplicitStormLimitsStillWin() {
        for (var type : new FogType[]{FogType.WATER, FogType.LAVA, FogType.POWDER_SNOW})
            assertFalse(AirSky.weatherFogAllowed(type));
        for (double sand : new double[]{0, 1}) {
            var f = scene(256);
            var before = FogDensity.Snapshot.of(f);
            weather.mist(f, 1, 1, 1, 0, 256);
            OrdinaryFog.mist(f, before);
            AirSky.applyEventFog(f, 1, sand, 1 - sand);
            FogDensity.scale(f, before, 1, 1);
            assertEquals(sand == 1 ? 8 : 10, f.environmentalEnd);
            assertEquals(f.environmentalEnd, f.cloudEnd);
        }
    }

    @Test void onlyTheTwoRainOffsetsAndOrdinaryAirAreTargeted() throws Exception {
        int offsets = 0, gloom = 0, banks = 0, events = 0;
        for (String owner : new String[]{"net/minecraft/client/renderer/fog/environment/AtmosphericFogEnvironment",
                "org/realisticworldgen/client/AirSky"}) {
            var node = new ClassNode();
            try (var stream = getClass().getResourceAsStream("/" + owner + ".class")) {
                new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG);
            }
            String target = owner.endsWith("AirSky") ? "applyUnscaled" : "setupFog";
            var method = node.methods.stream().filter(m -> m.name.equals(target)).findFirst().orElseThrow();
            for (var op : method.instructions) {
                if (op instanceof FieldInsnNode f && f.owner.equals(owner)) {
                    if (f.name.equals("rainFogMultiplier") && f.getOpcode() == Opcodes.GETFIELD) offsets++;
                    if (f.name.equals("gloom") && f.getOpcode() == Opcodes.GETSTATIC) gloom++;
                }
                if (op instanceof MethodInsnNode call) {
                    if (call.name.equals("applyFog") && call.owner.endsWith("/AtmosphereSky")) banks++;
                    if (call.name.equals("applyEventFog")) {
                        assertEquals(1, banks);
                        events++;
                    }
                }
            }
        }
        assertEquals(2, offsets);
        assertEquals(4, gloom);
        assertEquals(1, banks);
        assertEquals(1, events);
    }
}

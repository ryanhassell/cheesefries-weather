package org.cheesefries.weather.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import org.cheesefries.weather.OrdinaryFog;
import org.cheesefries.weather.StormTransition;
import org.cheesefries.weather.WeatherClient;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.realisticworldgen.client.AirSky;
import org.realisticworldgen.client.AtmosphereFacade;
import org.realisticworldgen.client.FogDensity;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PlanetAirFogTests {
    @Test void sameCameraSwitchesBetweenPlanetAndVanillaWithoutCarryingTheOverride() throws Exception {
        var force = AtmosphereFacade.class.getDeclaredMethod("forceForTest", Boolean.class);
        var mode = AtmosphereFacade.class.getDeclaredField("forced");
        var hook = RainVeilMixin.class.getDeclaredMethod("cheesefries$airEnd", float.class, ClientLevel.class);
        force.setAccessible(true);
        mode.setAccessible(true);
        hook.setAccessible(true);
        var saved = mode.get(null);
        var mixin = new RainVeilMixin() {};
        try {
            for (boolean planet : new boolean[]{false, true, false}) {
                force.invoke(null, planet);
                float end = (float) hook.invoke(mixin, 1024f, null);
                if (planet) assertTrue(end >= 256000 - 1);
                else assertEquals(1024, end);
                assertEquals(96f, Math.min(96f, end));
                assertEquals(128f, (float) hook.invoke(mixin, 128f, null));
            }
        } finally {
            force.invoke(null, saved);
        }
    }

    private static double linear(double x, double start, double end) {
        return Math.clamp((x - start) / (end - start), 0, 1);
    }

    @Test void terrainStaysClearAndVanillaBoundaryStillWinsAtEverySliderStep() {
        var client = new WeatherClient();
        for (int chunks : new int[]{6, 12, 32}) for (int step = 0; step <= 40; step++) {
            double slider = step / 20.0;
            for (float rain : new float[]{0, .4f, 1}) {
                var f = new FogData();
                float range = chunks * 16;
                float offset = OrdinaryFog.rain(rain, slider);
                f.environmentalStart = -160 * offset;
                f.environmentalEnd = OrdinaryFog.terrainEnd(1024 - 256 * offset, slider);
                f.renderDistanceStart = range - Math.clamp(range / 10, 4, 64);
                f.renderDistanceEnd = f.skyEnd = range;
                f.cloudEnd = 2048;
                var before = FogDensity.Snapshot.of(f);
                client.mist(f, 1, 1, 1, 0, range);
                OrdinaryFog.mist(f, before);
                FogDensity.scale(f, before, slider, 1);
                assertEquals(range, f.renderDistanceEnd);
                assertEquals(range - range / 10, f.renderDistanceStart);
                assertTrue(linear(64, f.environmentalStart, f.environmentalEnd) < .0003);
                assertTrue(linear(range, f.environmentalStart, f.environmentalEnd) < .0021);
                double halfway = (f.renderDistanceStart + range) / 2;
                assertEquals(.5, Math.max(linear(halfway, f.environmentalStart, f.environmentalEnd),
                        linear(halfway, f.renderDistanceStart, range)), 1e-5);
                assertEquals(1, linear(range, f.renderDistanceStart, f.renderDistanceEnd));
            }
        }
    }

    @Test void shortBiomeLimitsAndSevereWeatherRemainEffective() throws Exception {
        for (float end : new float[]{0, 8, 24, 96, 256, 512, Float.POSITIVE_INFINITY})
            assertEquals(end, OrdinaryFog.terrainEnd(end, 1));
        assertTrue(Float.isNaN(OrdinaryFog.terrainEnd(Float.NaN, 1)));
        double previous = 1;
        for (int distance = 512; distance <= 1024; distance++) {
            double opacity = 512 / OrdinaryFog.terrainEnd(distance, 1);
            assertTrue(opacity <= previous && previous - opacity < .005);
            previous = opacity;
        }
        var apply = AirSky.class.getDeclaredMethod("applyEventFog", FogData.class, double.class,
                double.class, double.class);
        apply.setAccessible(true);
        for (double sand : new double[]{0, 1}) {
            var f = new FogData();
            f.environmentalEnd = OrdinaryFog.terrainEnd(1024, 1);
            f.skyEnd = 192;
            f.cloudEnd = 2048;
            var before = FogDensity.Snapshot.of(f);
            apply.invoke(null, f, 1, sand, 1 - sand);
            StormTransition.limit(f, before.end(), before.skyEnd(), before.cloudEnd(), 1, 1);
            FogDensity.scale(f, before, 1, 1);
            assertEquals(sand == 1 ? 8 : 10, f.environmentalEnd);
            assertEquals(f.environmentalEnd, f.skyEnd);
            assertEquals(f.environmentalEnd, f.cloudEnd);
        }
    }

    private static MethodNode method(String owner, String name) throws Exception {
        var node = new ClassNode();
        try (var in = PlanetAirFogTests.class.getResourceAsStream("/net/minecraft/client/renderer/fog/" + owner + ".class")) {
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG);
        }
        return node.methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
    }

    @Test void rainEndIsTheOnlyFloatMaximumAndRunsBeforeBossAndBoundaryCaps() throws Exception {
        var atmosphere = method("environment/AtmosphericFogEnvironment", "setupFog");
        var order = new ArrayList<String>();
        for (var op : atmosphere.instructions) {
            if (op instanceof MethodInsnNode m) {
                if (m.owner.equals("java/lang/Math") && m.name.equals("max") && m.desc.equals("(FF)F")) {
                    order.add("max");
                    var write = assertInstanceOf(FieldInsnNode.class, m.getNext());
                    assertEquals(Opcodes.PUTFIELD, write.getOpcode());
                    assertEquals("environmentalEnd", write.name);
                }
                if (m.name.equals("shouldCreateWorldFog")) order.add("boss");
            }
            if (op instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTFIELD
                    && field.name.equals("environmentalEnd")) order.add("write");
        }
        assertEquals(List.of("write", "max", "write", "boss", "write"), order);
        var renderer = method("FogRenderer", "setupFog");
        order.clear();
        for (var op : renderer.instructions) {
            if (op instanceof MethodInsnNode m && m.name.equals("setupFog")) order.add("dispatch");
            if (op instanceof FieldInsnNode f && f.getOpcode() == Opcodes.PUTFIELD
                    && f.name.startsWith("renderDistance")) order.add(f.name);
        }
        assertEquals(List.of("dispatch", "renderDistanceStart", "renderDistanceEnd"), order);
        var providers = new ArrayList<String>();
        for (var op : method("FogRenderer", "<clinit>").instructions)
            if (op instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && t.desc.endsWith("FogEnvironment"))
                providers.add(t.desc.substring(t.desc.lastIndexOf('/') + 1));
        int air = providers.indexOf("AtmosphericFogEnvironment");
        for (String special : List.of("Water", "Lava", "PowderedSnow", "Blindness", "Darkness")) {
            int i = providers.indexOf(special + "FogEnvironment");
            assertTrue(i >= 0 && i < air);
        }
    }
}

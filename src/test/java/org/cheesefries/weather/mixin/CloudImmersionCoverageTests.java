package org.cheesefries.weather.mixin;

import org.cheesefries.weather.CloudAltitude;
import org.cheesefries.weather.CloudLook;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.realisticworldgen.client.AtmosphereSkyMapping;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.planet.atmosphere.WeatherSample;
import org.realisticworldgen.planet.atmosphere.WeatherSampler;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CloudImmersionCoverageTests {
    private final CloudImmersionMixin hook = new CloudImmersionMixin() {};

    private double[] apply(double low, double mid, double high, double rain, double snow) {
        double[] result = new double[3];
        double[][] args = {{low, mid, high}, {mid, low, high}, {high, low, mid}};
        String[] names = {"low", "mid", "high"};
        try {
            var ramp = WeatherSampler.class.getDeclaredMethod("coverIn", double.class);
            ramp.setAccessible(true);
            for (int i = 0; i < 3; i++) {
                var method = CloudImmersionMixin.class.getDeclaredMethod("cheesefries$" + names[i] + "Cover",
                        double.class, double.class, double.class, double.class, double.class);
                method.setAccessible(true);
                double[] a = args[i];
                result[i] = (double) ramp.invoke(null, method.invoke(hook, a[0], a[1], a[2], rain, snow));
            }
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
        return result;
    }

    @Test void cameraScopeClearsDryWhiteoutButLeavesPhysicalWeatherAndDownpours() {
        assertArrayEquals(new double[]{1, 1, 1}, apply(1, 1, 1, 0, 0));
        CloudAltitude.camera(() -> {
            double[] dry = apply(1, 1, 1, 0, 0);
            assertArrayEquals(new double[3], dry);
            assertArrayEquals(new double[]{1, 1, 1}, apply(1, 1, 1, .8, 0));
            assertArrayEquals(new double[]{1, 1, 1}, apply(1, 1, 1, 0, .8));
            var sky = new AtmosphereSkyMapping.Smoother();
            for (double immersion : new double[]{1, dry[0]}) {
                double visibility = 1 / (1 / WeatherSampler.CLEAR_VISIBILITY + immersion / 10);
                var input = new AtmosphereSkyMapping.Input(true, .8, .8, false, visibility,
                        immersion, 0, 0, CloudAltitude.display(136), 512);
                for (int t = 0; t < 60; t++) sky.step(input, Double.NaN, 1, 0);
                assertEquals(immersion, sky.cloudShare(), 1e-6);
                assertEquals(immersion == 0 ? 512 : 20, sky.fogEnd(), 1e-6);
            }
            return new WeatherSample();
        });
        assertArrayEquals(new double[]{1, 1, 1}, apply(1, 1, 1, 0, 0));
    }

    @Test void togglingCloudsReleasesOnlyTheInvisibleSlabAndRestoresItOnReturn() {
        var sky = new AtmosphereSkyMapping.Smoother();
        double rain = .8;
        double rainOnly = 1 / (1 / WeatherSampler.CLEAR_VISIBILITY + rain / 220);
        for (boolean visible : new boolean[]{true, false, true}) {
            CloudAltitude.camera(visible, () -> {
                double[] decks = apply(1, 1, 1, rain, 0);
                double inside = visible ? 1 : 0;
                assertArrayEquals(new double[]{inside, inside, inside}, decks);
                // Inside the displayed low deck, outside towers and ground fog.
                double visibility = 1 / (1 / rainOnly + decks[0] / 10);
                var sample = new AtmosphereSkyMapping.Input(true, .8, .8, false, visibility,
                        decks[0], 0, 0, CloudAltitude.display(136), 512);
                for (int i = 0; i < 60; i++) sky.step(sample, Double.NaN, 1, 0);
                assertEquals(inside, sky.cloudShare(), 1e-6);
                assertEquals(visible ? 20 : rainOnly, sky.fogEnd(), 1e-6);
                return new WeatherSample();
            });
            assertFalse(CloudAltitude.camera());
            assertArrayEquals(new double[]{1, 1, 1}, apply(1, 1, 1, rain, 0));
        }
    }

    @Test void partialAndMixedWeatherFollowEachRenderedLayer() throws Exception {
        var ramp = WeatherSampler.class.getDeclaredMethod("coverIn", double.class);
        ramp.setAccessible(true);
        CloudAltitude.camera(() -> {
            for (int i = 0; i <= 20; i++) {
                float rain = i / 20f;
                var view = new LayerStack();
                view.lowType = LayerStack.STRATUS;
                view.lowCover = .73f;
                view.midCover = .63f;
                view.highCover = .98f;
                CloudLook.distribute(view, CloudLook.wet(rain, .18f));
                var actual = apply(.73, .63, .98, rain, .18);
                float[] covers = {view.lowCover, view.midCover, view.highCover};
                try {
                    for (int j = 0; j < 3; j++)
                        assertEquals((double) ramp.invoke(null, (double) covers[j]), actual[j], 1e-6);
                } catch (ReflectiveOperationException error) {
                    throw new AssertionError(error);
                }
            }
            return new WeatherSample();
        });
    }

    @Test void pairedSamplerKeepsTowerAndFogOutsideTheThreeDeckCalls() throws Exception {
        var node = new ClassNode();
        try (var in = WeatherSampler.class.getResourceAsStream("WeatherSampler$Point.class")) {
            new ClassReader(in).accept(node, 0);
        }
        var run = node.methods.stream().filter(m -> m.name.equals("run") && m.desc.equals("(D)V"))
                .findFirst().orElseThrow();
        var locals = new ArrayList<String>();
        int calls = 0;
        for (var insn : run.instructions) {
            if (!(insn instanceof MethodInsnNode m) || !m.name.equals("coverIn")) continue;
            assertEquals("(D)D", m.desc);
            if (++calls < 2 || calls > 4) continue;
            var load = (VarInsnNode) m.getPrevious();
            var live = run.localVariables.stream().filter(v -> run.instructions.indexOf(v.start) <= run.instructions.indexOf(m)
                    && run.instructions.indexOf(m) < run.instructions.indexOf(v.end) && v.desc.equals("D")).toList();
            assertTrue(live.stream().map(v -> v.name).toList().containsAll(
                    List.of("lowRaw", "midRaw", "highRaw", "rainI", "snowI")));
            locals.add(live.stream().filter(v -> v.index == load.var).findFirst().orElseThrow().name);
        }
        assertEquals(6, calls);
        assertEquals(List.of("lowRaw", "midRaw", "highRaw"), locals);
    }
}

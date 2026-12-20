package org.realisticworldgen.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.cheesefries.weather.WeatherClient;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.*;

import java.lang.invoke.MethodHandles;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class WindSurveyTests {
    @Test void sourceReleaseAndWaterGuardsAgreeAcrossSignedChunkEdges() throws Exception {
        String mixins = "org.cheesefries.weather.mixin.";
        var faceType = ParticleScene.copy(Class.forName(mixins + "WindSurveyMixin"));
        var crownType = ParticleScene.copy(Class.forName(mixins + "CrownChunkMixin"));
        var face = faceType.getDeclaredMethod("cheesefries$loadedFace", ClientLevel.class, BlockPos.class);
        var crown = crownType.getDeclaredMethod("cheesefries$loadedCrown", ClientLevel.class, int.class, int.class);
        var water = crownType.getDeclaredMethod("cheesefries$loadedWater", ClientLevel.class, int.class, int.class);
        face.setAccessible(true);
        crown.setAccessible(true);
        water.setAccessible(true);
        var sampler = faceType.getDeclaredConstructor().newInstance();
        var tree = crownType.getDeclaredConstructor().newInstance();
        try (var scene = new ParticleScene()) {
            for (int boundary : new int[]{-16, 0, 16}) {
                int west = boundary / 16 - 1;
                scene.loaded = (cx, cz) -> cx == west && cz == -1;
                for (int x : new int[]{boundary - 1, boundary}) {
                    var pos = new BlockPos(x, 68, -1);
                    assertEquals(x < boundary, face.invoke(sampler, null, pos));
                    assertEquals(x < boundary, crown.invoke(tree, null, x >> 4, -1));
                    assertEquals(x < boundary, water.invoke(null, null, x >> 4, -1));
                }
            }
            assertEquals(18, scene.chunkChecks);
            assertTrue(scene.reads.isEmpty());
        }
    }

    @Test void wetDryGustReversalsLoseTheirMomentumWithoutLaunchingLeaves() {
        var client = new WeatherClient();
        double maxSpeed = 0, maxStep = 0, settled = 0;
        for (long seed : new long[]{243, 847, 12345, -431}) {
            var rng = new Random(seed);
            for (int phase = 0; phase < 32; phase++) {
                var flight = client.flight(rng.nextDouble() * Math.TAU);
                double bearing = rng.nextDouble() * Math.TAU;
                for (int tick = 0; tick < 200; tick++) {
                    double wind = tick < 60 ? .9 : tick < 120 ? -1.2 : 0;
                    client.wind(wind * Math.cos(bearing), wind * Math.sin(bearing), tick >= 60 && tick < 120 ? 1 : 0);
                    double x = flight.vx(), z = flight.vz();
                    float roll = flight.roll();
                    flight.step();
                    maxSpeed = Math.max(maxSpeed, Math.hypot(flight.vx(), flight.vz()));
                    maxStep = Math.max(maxStep, Math.hypot(flight.vx() - x, flight.vz() - z));
                    assertTrue(flight.vy() < 0 && flight.vy() > -.093);
                    assertTrue(Math.abs(flight.roll() - roll) < .2);
                    double parallel = flight.vx() * Math.cos(bearing) + flight.vz() * Math.sin(bearing);
                    if (tick == 60) assertTrue(parallel > 0);
                    if (tick == 119) assertTrue(parallel < 0);
                    if (tick == 199) settled = Math.max(settled, Math.hypot(flight.vx(), flight.vz()));
                }
            }
        }
        System.out.printf("128 leaf reversals, speed %.5f, step %.5f, calm residual %.5f%n", maxSpeed, maxStep, settled);
        assertTrue(maxSpeed < .16 && maxStep < .05 && settled < .04);
    }

    @Test @Tag("wg-followup") void debrisWindCapsLaunchSpeedInEveryDirectionAndDropsInactiveInputs() throws Exception {
        // DebrisWind was added on the development branch after the original preview.
        var type = Class.forName(WindGroundDebris.class.getName() + "$DebrisWind");
        var of = type.getDeclaredMethod("of", boolean.class, double.class, double.class);
        var x = type.getDeclaredMethod("x");
        var z = type.getDeclaredMethod("z");
        var strength = type.getDeclaredMethod("strength");
        var carry = WindGroundDebris.Material.class.getDeclaredField("carry");
        carry.setAccessible(true);
        double peak = 0;
        for (int direction = 0; direction < 16; direction++) {
            double angle = direction * Math.TAU / 16;
            for (double speed : new double[]{0, .075, .3, .9, 1.2, 2.5, Double.NaN}) {
                for (boolean active : new boolean[]{false, true}) {
                    var wind = of.invoke(null, active, Math.cos(angle) * speed, Math.sin(angle) * speed);
                    double dx = (double) x.invoke(wind), dz = (double) z.invoke(wind);
                    double amount = (double) strength.invoke(wind);
                    if (!active || !Double.isFinite(speed) || speed <= .075) {
                        assertEquals(0, Math.hypot(dx, dz));
                        assertEquals(0, amount);
                    } else {
                        assertTrue(amount > 0 && amount <= 1);
                        assertEquals(Math.min(.075, speed * .075 * 20 / 24), Math.hypot(dx, dz), 1e-9);
                        assertEquals(0, dx * Math.sin(angle) - dz * Math.cos(angle), 1e-9);
                    }
                    for (var material : WindGroundDebris.Material.values()) {
                        double launch = Math.hypot(dx, dz) * carry.getDouble(material);
                        peak = Math.max(peak, launch);
                    }
                }
            }
        }
        assertEquals(.39, peak, 1e-9); // wind component only, before the small random scatter
    }

    // Actual paired want(), with an empty destination survey and the addon's head hook.
    // Preserve survey's original patch clearing and stop before it queries the player.
    private static Class<?> emitter() throws Exception {
        var node = new ClassNode();
        try (var bytes = WindGroundDebris.class.getResourceAsStream("WindGroundDebris.class")) {
            new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG);
        }
        var survey = node.methods.stream().filter(m -> m.name.equals("survey")).findFirst().orElseThrow();
        var clear = survey.instructions.getFirst();
        while (!(clear instanceof MethodInsnNode call && call.name.equals("clear"))) clear = clear.getNext();
        while (clear.getNext() != null) survey.instructions.remove(clear.getNext());
        survey.instructions.add(new InsnNode(Opcodes.RETURN));

        var mixin = new ClassNode();
        String owner = "org/cheesefries/weather/mixin/WindSurveyMixin";
        try (var bytes = WindSurveyTests.class.getResourceAsStream("/" + owner + ".class")) {
            new ClassReader(bytes).accept(new ClassRemapper(mixin,
                    new SimpleRemapper(Opcodes.ASM9, owner, node.name)), ClassReader.SKIP_DEBUG);
        }
        for (var field : mixin.fields) if (field.name.startsWith("cheesefries$")) node.fields.add(field);
        var hook = mixin.methods.stream().filter(m -> m.name.equals("cheesefries$surveyRange")).findFirst().orElseThrow();
        node.methods.add(hook);
        var head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ALOAD, 0));
        head.add(new VarInsnNode(Opcodes.ALOAD, 1));
        head.add(new InsnNode(Opcodes.ACONST_NULL));
        head.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, hook.name, hook.desc, false));
        node.methods.stream().filter(m -> m.name.equals("want")).findFirst().orElseThrow().instructions.insert(head);

        var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return MethodHandles.privateLookupIn(WindGroundDebris.class, MethodHandles.lookup())
                .defineHiddenClass(writer.toByteArray(), true, MethodHandles.Lookup.ClassOption.NESTMATE).lookupClass();
    }

    @SuppressWarnings("unchecked")
    @Test void oldSandPatchesExpireAcrossShelteredTravelButSurviveNearbyPauses() throws Exception {
        var type = emitter();
        var want = type.getDeclaredMethod("want", Air.State.class);
        var patch = Class.forName(WindGroundDebris.class.getName() + "$Patch").getDeclaredConstructors()[0];
        patch.setAccessible(true);
        for (boolean underwater : new boolean[]{false, true}) {
            for (int distance : new int[]{0, 8, 64, 65, 128}) {
                var effect = type.getDeclaredConstructor().newInstance();
                var state = new Air.State();
                state.skyOpen = state.localWeather = true;
                state.windX = 1;
                state.y = 65;
                assertEquals(0., want.invoke(effect, state));
                var patches = (List<Object>) SceneResetTests.field(effect, "patches").get(effect);
                patches.add(patch.newInstance(1, 64, 0, null, WindGroundDebris.Material.SAND, 1.));
                double demand = (double) want.invoke(effect, state);
                assertTrue(demand > 0);
                state.underwater = underwater;
                state.underground = !underwater;
                for (int i = 0; i <= 128; i++) {
                    state.x = Math.min(distance, i);
                    assertEquals(0., want.invoke(effect, state));
                    assertEquals(1, patches.size(), "no terrain survey while sheltered");
                }
                state.underwater = state.underground = false;
                assertEquals(distance > 64 ? 0. : demand, want.invoke(effect, state));
                assertEquals(distance > 64, patches.isEmpty());
            }
        }
    }
}

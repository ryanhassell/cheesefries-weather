package org.realisticworldgen.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome.Precipitation;
import net.minecraft.world.level.levelgen.Heightmap;
import org.cheesefries.weather.LeafSurface;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.realisticworldgen.planet.CanopyInterception;
import org.realisticworldgen.planet.PlanetConfig.Topology;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;

import java.lang.invoke.MethodHandles;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.planet.atmosphere.SkyTravelTests.sample;
import static org.realisticworldgen.planet.atmosphere.SkyTravelTests.window;

class AfterRainEdgeTests {
    // Run the handlers with WG's actual display gate and the same client cache as WindSurveyTests.
    private static Object handlers() throws Exception {
        var node = new ClassNode();
        try (var in = AfterRainEdgeTests.class.getResourceAsStream(
                "/org/cheesefries/weather/mixin/AfterRainTravelMixin.class")) {
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG);
        }
        node.access &= ~Opcodes.ACC_ABSTRACT;
        for (var method : node.methods) for (var insn : method.instructions) {
            if (insn instanceof MethodInsnNode call && call.name.equals("landingRain"))
                call.owner = Type.getInternalName(AfterRain.class);
            if (insn instanceof FieldInsnNode field && field.name.equals("SPLASH"))
                method.instructions.set(field, new LdcInsnNode(field.name));
            if (insn instanceof MethodInsnNode call && (call.name.equals("getPrecipitationAt")
                    || call.owner.equals(Type.getInternalName(Air.State.class))
                    && (call.name.equals("waterSurface") || call.name.equals("top")))) {
                call.setOpcode(Opcodes.INVOKESTATIC);
                call.desc = "(L" + call.owner + ";" + call.desc.substring(1);
                call.owner = Type.getInternalName(AfterRainEdgeTests.class);
            }
        }
        var writer = new ClassWriter(0);
        node.accept(new ClassRemapper(writer, new SimpleRemapper(Opcodes.ASM9, Map.of(
                node.name, Type.getInternalName(AfterRainEdgeTests.class) + "Hooks",
                "net/minecraft/core/particles/ParticleOptions", "java/lang/String",
                Type.getInternalName(LeafSurface.class), Type.getInternalName(ParticleScene.copy(LeafSurface.class))))));
        var type = MethodHandles.lookup().defineHiddenClass(writer.toByteArray(), true).lookupClass();
        return type.getDeclaredConstructor().newInstance();
    }

    // Across the chunk edge, a full column, shallows, a drained bed and dry stone.
    static double waterSurface(Air.State state, int x, int z) {
        assertEquals(-1, z);
        return switch (x) {
            case -17 -> -10 + 8 / 9f;
            case -16 -> -10 + 2 / 9f;
            default -> Air.DRY;
        };
    }

    static int top(Air.State state, int x, int z) {
        return x == -15 ? -11 : -10;
    }

    static Precipitation getPrecipitationAt(ClientLevel level, BlockPos pos) {
        assertEquals(-9, pos.getY(), "sample the exposed side of the block");
        return switch (pos.getX()) {
            case -17 -> Precipitation.NONE;
            case -16 -> Precipitation.SNOW;
            default -> Precipitation.RAIN;
        };
    }

    @Test void overheadSearchStopsOnlyWhenAllElevenCandidatesAreBuried() throws Exception {
        var h = handlers();
        var survey = h.getClass().getDeclaredMethod("cheesefries$surveyTop", int.class, int.class, int.class);
        var limit = h.getClass().getDeclaredMethod("cheesefries$canopyLimit", LevelReader.class,
                Heightmap.Types.class, int.class, int.class);
        survey.setAccessible(true);
        limit.setAccessible(true);
        for (int py : new int[]{-32, 64, 310}) {
            for (int top : new int[]{py + 12, py + 11, py - 1, py + 20}) {
                // Leaves above the ground must still count towards the inclusive ceiling.
                int blocking = Math.max(top, py + 7);
                assertEquals(blocking, survey.invoke(h, blocking, py, top));
                for (int up = 1; up <= 11; up++) {
                    int free = (int) limit.invoke(h, null, null, -17, 16);
                    assertEquals(top <= py + 11 && py + up <= blocking + 1, py + up <= free);
                }
            }
        }
    }

    @Test void globalRainCannotWetDesertOrSnowButPlanetShowersCan() throws Exception {
        var h = handlers();
        var pool = h.getClass().getDeclaredMethod("cheesefries$runoff", boolean.class, Air.State.class,
                BlockPos.MutableBlockPos.class);
        var drip = h.getClass().getDeclaredMethod("cheesefries$exposedDrip", boolean.class, Air.State.class,
                BlockPos.MutableBlockPos.class, int.class);
        pool.setAccessible(true);
        drip.setAccessible(true);
        var state = new Air.State();
        var pos = new BlockPos.MutableBlockPos();
        for (boolean local : new boolean[]{false, true}) {
            state.localWeather = local;
            for (float rain : new float[]{.9f, 0f}) {
                state.rain = rain; // Active rain and subsequent drainage use the same sites.
                for (int x = -17; x <= -14; x++) {
                    boolean wet = local || x >= -15;
                    int ground = top(state, x, -1);
                    assertEquals(wet, pool.invoke(h, true, state, pos.set(x, -9, -1)));
                    assertEquals(false, pool.invoke(h, false, state, pos));
                    // The block above the cursor is a roof at -10 or a canopy above ground at -11.
                    assertEquals(wet, drip.invoke(h, true, state, pos.set(x, -11, -1), ground));
                    assertEquals(false, drip.invoke(h, false, state, pos, ground));
                    assertEquals(false, drip.invoke(h, true, state, pos.set(x, -13, -1), ground), "buried ceiling");
                }
            }
        }
    }

    @Test void cachedImpactsNeedTheSameSurfaceAtEmission() throws Exception {
        var h = handlers();
        var draw = h.getClass().getDeclaredMethod("cheesefries$currentSurface", Air.State.class, String.class,
                double.class, double.class, double.class, double.class, double.class, double.class);
        draw.setAccessible(true);
        var state = new Air.State();
        double full = -10 + 8 / 9f, shallow = -10 + 2 / 9f, stone = -10 + 1.02;
        for (int x = -17; x <= -14; x++) {
            for (double y : new double[]{full, shallow, stone}) {
                assertEquals(x == -17 && y == full || x == -16 && y == shallow,
                        draw.invoke(h, state, "RIPPLE", x + .9, y, -.1, 0., .5, 0.));
                assertEquals(x == -14 && y == stone,
                        draw.invoke(h, state, "SPLASH", x + .9, y, -.1, 0., .1, 0.));
            }
        }
    }

    @Test void aClampedStormCannotStartOrProlongDripsAcrossThePacketEdge() throws Exception {
        var h = handlers();
        var wet = h.getClass().getDeclaredMethod("cheesefries$wetRain", Air.State.class);
        wet.setAccessible(true);
        var state = new Air.State();
        var west = window(Topology.BOUNDED, 0, 4);
        var v = AtmosphereNow.Player.CALM.toVector();
        v[0] = .8f;
        var p = AtmosphereNow.Player.of(v);
        var gate = AtmosphereView.class.getDeclaredField("CAMERA_RAIN");
        gate.setAccessible(true);
        var latch = (CameraRain) gate.get(null);
        try {
            for (int tick = 1; tick <= 3; tick++) {
                state.x = tick == 2 ? .125 : -.125;
                var now = new AtmosphereNow(true, 42, 1, tick, tick, 1, 1, 1, false,
                        west, west, .5, 0, p, p, List.of(), List.of());
                AtmosphereView.publishForTest(now);
                latch.update(now, state.level, state.player, state.x, 65, 0, CameraRain.covered(now, state.x, 0));
                AtmosphereFacade.apply(state, now);
                assertTrue(state.rain > .4f);
                assertEquals(tick != 2, (float) wet.invoke(h, state) > .4f);
                state.localWeather = false;
                assertEquals(state.rain, (float) wet.invoke(h, state));
            }
        } finally {
            AtmosphereView.publishForTest(AtmosphereNow.EMPTY);
        }
    }

    @Test void unloadedDripsNeitherBidNorSpeakAndRecoverWithTheirChunk() throws Exception {
        var h = handlers();
        var type = h.getClass();
        var loaded = type.getDeclaredMethod("cheesefries$loadedSite", ClientLevel.class, BlockPos.class);
        var distance = type.getDeclaredMethod("cheesefries$spotDistance", Air.State.class,
                double.class, double.class, double.class);
        var drip = type.getDeclaredMethod("cheesefries$drip", Air.State.class, String.class,
                double.class, double.class, double.class, float.class, float.class, Operation.class);
        loaded.setAccessible(true);
        distance.setAccessible(true);
        drip.setAccessible(true);
        var state = new Air.State();
        try (var scene = new ParticleScene()) {
            for (int x : new int[]{-17, -16, -1, 0, 15, 16}) {
                state.x = x + .5;
                state.z = -.5;
                for (boolean present : new boolean[]{true, false, true}) {
                    scene.loaded = (cx, cz) -> present && cx == (x >> 4) && cz == -1;
                    assertEquals(present, loaded.invoke(h, null, new BlockPos(x, 2, -1)));
                    double d = (double) distance.invoke(h, state, state.x, 2., state.z);
                    assertEquals(present ? 1 : 0, AirBudget.fade(d, 10, 32));
                    Operation<Boolean> play = args -> { assertTrue(present); return true; };
                    assertEquals(present, drip.invoke(h, state, "weather.drip.canopy",
                            state.x, 2., state.z, .3f, 1f, play));
                }
            }
            assertTrue(scene.reads.isEmpty());
        }
    }

    @Test void dryDiveDrainsStoredLeavesWithoutFillingOrDoubleSteppingThem() throws Exception {
        var h = handlers();
        var rain = h.getClass().getDeclaredMethod("cheesefries$wetRain", Air.State.class);
        var storage = h.getClass().getDeclaredField("canopyWater");
        rain.setAccessible(true);
        storage.setAccessible(true);
        var state = new Air.State();
        double held = 0;
        for (int i = 0; i < 240; i++) held = CanopyInterception.step(held, .16, .75).storage();
        assertTrue(held > 0);
        storage.setDouble(h, held);
        // In air, WG owns the step later in want. Underwater, it skips the survey.
        rain.invoke(h, state);
        assertEquals(held, storage.getDouble(h));
        state.underwater = true;
        state.rain = .8f;
        assertEquals(.8f, rain.invoke(h, state));
        assertEquals(held, storage.getDouble(h));
        state.rain = 0;
        for (int i = 1; i <= 260; i++) {
            state.time++;
            rain.invoke(h, state);
            held = CanopyInterception.step(held, 0, .75).storage();
            assertEquals(held, storage.getDouble(h));
            if (i == 10) {
                assertTrue(held > 0);
                for (int repeat = 0; repeat < 260; repeat++) rain.invoke(h, state);
                assertEquals(held, storage.getDouble(h));
            }
        }
        assertEquals(0, held);
    }

    @Test void submergedDriftCannotCarryAStormIntoAnotherWood() throws Exception {
        var h = handlers();
        var changed = h.getClass().getDeclaredMethod("cheesefries$canopyChanged", boolean.class, Air.State.class);
        changed.setAccessible(true);
        var s = new Air.State();
        s.localWeather = true;
        try {
            for (var topology : new Topology[]{Topology.BOUNDED, Topology.WRAPPED}) {
                var frame = window(topology, topology == Topology.WRAPPED ? 6 : 0, 8);
                AtmosphereView.publishForTest(sample(frame, frame, .5));
                s.x = topology == Topology.WRAPPED ? 511 : 0;
                s.underwater = false;
                assertEquals(true, changed.invoke(h, true, s));
                s.underwater = true;
                for (int step = 1; step <= 70; step++) {
                    s.time++;
                    s.x = topology == Topology.WRAPPED ? -513 + step : step;
                    assertEquals(step == 65, changed.invoke(h, false, s));
                    assertEquals(false, changed.invoke(h, false, s));
                }
            }
        } finally {
            AtmosphereView.publishForTest(AtmosphereNow.EMPTY);
        }
    }

    @Test void departureRainCannotRestartTheWetTimerBeforeTheNewCameraTick() throws Exception {
        crossDryBorder(8);
    }

    @Test void runoffCannotFollowAPositionOutsideTheOldWeatherWindow() throws Exception {
        crossDryBorder(4);
    }

    private static void crossDryBorder(int width) throws Exception {
        var h = handlers();
        var changed = h.getClass().getDeclaredMethod("cheesefries$canopyChanged", boolean.class, Air.State.class);
        var rain = h.getClass().getDeclaredMethod("cheesefries$wetRain", Air.State.class);
        changed.setAccessible(true);
        rain.setAccessible(true);

        var frame = window(Topology.BOUNDED, 0, width);
        var values = AtmosphereNow.Player.CALM.toVector();
        values[0] = .8f;
        var wet = AtmosphereNow.Player.of(values);
        var old = new AtmosphereNow(true, 42, 1, 99, 99, 0, 1, 1, false,
                frame, frame, 0, 0, wet, wet, List.of(), List.of());
        var state = new Air.State();
        state.x = -128;
        state.time = 99;
        try {
            AtmosphereView.publishForTest(old);
            AtmosphereFacade.apply(state, old);
            assertEquals(true, changed.invoke(h, true, state));
            assertTrue((float) rain.invoke(h, state) > .4f);

            // Air.voice and Air.want both precede the new camera update.
            state.x = 128;
            state.time++;
            assertEquals(width == 8, CameraRain.covered(old, state.x, 0));
            assertEquals(true, changed.invoke(h, false, state));
            assertEquals(false, changed.invoke(h, false, state));
            assertEquals(0f, rain.invoke(h, state));

            // The timer can start again as soon as the destination reports rain.
            var destination = window(Topology.BOUNDED, 4, 4);
            var fresh = new AtmosphereNow(true, 42, 1, 100, 100, 0, 1, 1, false,
                    destination, destination, 0, 0, wet, wet, List.of(), List.of());
            AtmosphereView.publishForTest(fresh);
            AtmosphereFacade.apply(state, fresh);
            state.time++;
            assertEquals(false, changed.invoke(h, false, state));
            assertTrue((float) rain.invoke(h, state) > .4f);
        } finally {
            AtmosphereView.publishForTest(AtmosphereNow.EMPTY);
        }
    }
}

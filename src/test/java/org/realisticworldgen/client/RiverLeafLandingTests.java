package org.realisticworldgen.client;

import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.cheesefries.weather.WeatherClient;
import org.cheesefries.weather.mixin.LeafDriftAccess;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Random;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;

class RiverLeafLandingTests {
    private final WeatherVisuals previous = WeatherVisuals.current();
    private final WeatherClient weather = new WeatherClient();
    private Constructor<?> constructor;
    private Field drift, live;
    private Method tail;

    @BeforeEach void setUp() throws Exception {
        var type = ParticleScene.copy(RiverLeafParticle.class);
        constructor = type.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        drift = type.getDeclaredField("drift");
        drift.setAccessible(true);
        live = type.getDeclaredField("live");
        live.setAccessible(true);
        tail = type.getDeclaredMethod("cheesefries$snowBank", CallbackInfo.class);
        tail.setAccessible(true);
        weather.wind(.9, .1, .6);
        WeatherVisuals.install(weather);
    }

    @AfterEach void restore() { WeatherVisuals.install(previous); }

    private SingleQuadParticle spawn(double phase) throws Exception {
        var leaf = (SingleQuadParticle) constructor.newInstance(null, .5, 1.5, .5, null, null,
                1f, 1f, 1f, .9, .1, 1., false);
        ParticleScene.disableCollisions(leaf);
        ((LeafDrift.State) drift.get(leaf)).phi = phase;
        return leaf;
    }

    @Test void aResetCameraDoesNotCullFreshLeavesAtTheOldLevelsCoordinates() throws Exception {
        try (var scene = new ParticleScene()) {
            scene.initialized = false;
            scene.camera = new Vec3(1024, 63, 512);
            var leaf = spawn(.3);
            try {
                leaf.tick();
                tail.invoke(leaf, (Object) null);
                assertTrue(leaf.isAlive());
                assertEquals(1, ParticleScene.value(leaf, "alpha"));
                scene.initialized = true;
                scene.camera = Vec3.ZERO;
                leaf.tick();
                assertTrue(leaf.isAlive());
                int reads = scene.reads.size();
                scene.camera = new Vec3(1024, 63, 512);
                leaf.tick();
                assertFalse(leaf.isAlive());
                assertEquals(reads, scene.reads.size());
                assertEquals(0, live.getInt(null));
            } finally {
                leaf.remove();
            }
        }
    }

    @Test void aVanishedRiverReleasesItsSlotWhileAGenuineDryBankStillRestartsFlight() throws Exception {
        var gate = constructor.getDeclaringClass().getDeclaredMethod("cheesefries$checkChunk", CallbackInfo.class);
        gate.setAccessible(true);
        for (boolean loaded : new boolean[]{false, true}) try (var scene = new ParticleScene()) {
            var leaf = spawn(.4);
            var state = (LeafDrift.State) drift.get(leaf);
            try {
                scene.sample = p -> p.getY() == 0 ? ParticleScene.WATER : ParticleScene.AIR;
                for (int i = 0; i < 40; i++) leaf.tick();
                assertEquals(LeafDrift.Mode.FLOAT, state.mode);
                scene.loaded = (x, z) -> loaded;
                scene.sample = p -> ParticleScene.AIR;
                scene.reads.clear();
                var info = new CallbackInfo("tick", true);
                gate.invoke(leaf, info);
                if (!info.isCancelled()) {
                    leaf.tick();
                    tail.invoke(leaf, (Object) null);
                }
                assertEquals(!loaded, info.isCancelled());
                assertEquals(loaded, leaf.isAlive());
                assertEquals(loaded ? 1 : 0, live.getInt(null));
                assertEquals(loaded, !scene.reads.isEmpty());
                assertEquals(loaded ? LeafDrift.Mode.FALL : LeafDrift.Mode.FLOAT, state.mode);
            } finally {
                leaf.remove();
                assertEquals(0, live.getInt(null));
            }
        }
    }

    @Test void firstFlightStartsAtTheRenderedRollWithoutAddingLaunchSpeed() throws Exception {
        var start = constructor.getDeclaringClass().getDeclaredMethod("cheesefries$leaveCurrent",
                WeatherVisuals.Flight.class);
        start.setAccessible(true);
        var age = net.minecraft.client.particle.Particle.class.getDeclaredField("age");
        age.setAccessible(true);
        var roll = SingleQuadParticle.class.getDeclaredField("roll");
        roll.setAccessible(true);
        var random = new Random(243);
        for (double wind : new double[]{0, .2, .9, 2.25}) {
            weather.wind(wind, 0, 0);
            for (int i = 0; i < 32; i++) {
                double phase = random.nextDouble() * Math.TAU;
                float angle = random.nextFloat() * (float) Math.TAU;
                var leaf = spawn(phase);
                try {
                    roll.setFloat(leaf, angle);
                    age.setInt(leaf, 1); // WG increments age before requesting a flight.
                    var flight = (WeatherVisuals.Flight) start.invoke(leaf, weather.flight(phase));
                    var control = weather.flight(phase);
                    var motion = (LeafDrift.State) drift.get(leaf);
                    assertEquals(angle, RiverLeafParticle.advanceFlight(flight, motion));
                    assertTrue(Math.abs(flight.roll() - angle) < .2);
                    control.step();
                    assertEquals(control.vx(), motion.vx);
                    assertEquals(control.vy(), motion.vy);
                    assertEquals(control.vz(), motion.vz);
                } finally {
                    leaf.remove();
                }
            }
        }
    }

    @Test void leavingTheCurrentPreservesDeliveredMotionAndSpinThenReturnsToWind() {
        var random = new Random(243);
        for (double wind : new double[]{0, .05, -.05}) {
            weather.wind(wind, 0, 0);
            for (int phase = 0; phase < 32; phase++) {
                double angle = phase * Math.PI / 16;
                var drift = LeafDrift.State.floating(0, 0, random);
                var water = new LeafDrift.Sample(.875, .15, -.1);
                for (int i = 0; i < 40; i++) LeafDrift.step(drift, .855, water, random);
                LeafDrift.step(drift, .855, LeafDrift.Sample.DRY, random);
                assertEquals(LeafDrift.Mode.FALL, drift.mode);
                float spin = 7.25f;
                var flight = WeatherClient.leaveCurrent(weather.flight(angle), drift.vx, drift.vz, spin);
                var blocked = WeatherClient.leaveCurrent(weather.flight(angle), 0, drift.vz, spin);
                var fresh = weather.flight(angle);
                double dx = drift.vx, dz = drift.vz;
                assertEquals(spin, RiverLeafParticle.advanceFlight(flight, drift));
                assertTrue(Math.abs(flight.roll() - spin) < .2);
                assertTrue(Math.hypot(dx - drift.vx, dz - drift.vz) < .04);
                blocked.step();
                fresh.step();
                assertEquals(fresh.vx(), blocked.vx(), 1e-9, "blocked axis");
                assertEquals(drift.vz, blocked.vz(), 1e-9, "parallel drift");
                assertEquals(fresh.vy(), drift.vy, 1e-9);
                for (int i = 0; i < 150; i++) {
                    flight.step();
                    fresh.step();
                }
                assertEquals(fresh.vx(), flight.vx(), 1e-6);
                assertEquals(fresh.vz(), flight.vz(), 1e-6);
            }
        }
    }

    @Test void aWallCannotHandBlockedWindToAnOutgoingCurrent() throws Exception {
        var delivered = constructor.getDeclaringClass().getDeclaredMethod("cheesefries$delivered",
                Object.class, double.class, RandomGenerator.class);
        delivered.setAccessible(true);
        weather.wind(.9, 0, 0);
        try (var scene = new ParticleScene()) {
            scene.sample = p -> p.getY() == 0 ? ParticleScene.WATER : ParticleScene.AIR;
            var wall = Shapes.box(1, -16, -16, 2, 16, 16);
            for (boolean blocked : new boolean[]{true, false}) {
                scene.walls = blocked ? List.of(wall) : List.of();
                for (double current : new double[]{-.15, .15}) {
                    scene.river = new Vec3(current, 0, 0);
                    int snags = 0;
                    for (int phase = 0; phase < 32; phase++) {
                        var leaf = spawn(phase * Math.PI / 16);
                        leaf.setPos(.5, 2.5, .5);
                        var state = (LeafDrift.State) drift.get(leaf);
                        var access = access(state);
                        var random = new Random(phase);
                        try {
                            for (int i = 0; i < 70 && state.mode == LeafDrift.Mode.FALL; i++) {
                                var before = leaf.getBoundingBox();
                                double incomingX = state.vx, incomingZ = state.vz;
                                leaf.tick();
                                var after = leaf.getBoundingBox();
                                double dx = after.minX - before.minX, dz = after.minZ - before.minZ;
                                double vx = state.vx, vz = state.vz;
                                if (state.mode == LeafDrift.Mode.FLOAT) {
                                    // Use WG's own independent float step and contact rule as
                                    // the control for glancing hits as well as full stops.
                                    var control = LeafDrift.State.floating(state.windX, state.windZ, random);
                                    control.vx = incomingX;
                                    control.vz = incomingZ;
                                    LeafDrift.step(control, before.minY,
                                            new LeafDrift.Sample(.875, current, 0), random);
                                    LeafDrift.afterMove(control, Math.hypot(dx, dz), random);
                                    assertEquals(control.snagged, state.snagged);
                                    assertEquals(control.vx, vx);
                                    assertEquals(control.vz, vz);
                                }
                                // WG's afterMove is a no-op in flight. Replay the handler before
                                // the next step, which consumes this velocity on entering water.
                                assertEquals(true, delivered.invoke(leaf, access, Math.hypot(dx, dz), random));
                                tail.invoke(leaf, (Object) null);
                                if (blocked) assertFalse(wall.bounds().intersects(after));
                                if (state.mode == LeafDrift.Mode.FALL) assertEquals(dx, state.vx, 1e-7);
                                if (!blocked || state.mode != LeafDrift.Mode.FALL) assertEquals(vx, state.vx);
                                assertEquals(vz, state.vz);
                            }
                            assertEquals(LeafDrift.Mode.FLOAT, state.mode);
                            if (state.snagged) snags++;
                            if (blocked && current < 0) assertTrue(state.vx < 0);
                            // Direct hits still snag. A glancing hit can deliver enough
                            // parallel motion to pass WG's normal displacement test.
                            if (blocked && current > 0 && phase % 16 == 0) assertTrue(state.snagged);
                        } finally {
                            leaf.remove();
                        }
                    }
                    System.out.printf("River wall %s, current %.2f, %d of 32 snagged%n", blocked, current, snags);
                    if (!blocked || current < 0) assertEquals(0, snags);
                    assertEquals(0, live.getInt(null));
                }
            }
        }
    }

    @Test void cameraEdgeSoftensWithoutChangingCurrentOrLifetime() throws Exception {
        try (var scene = new ParticleScene()) {
            scene.sample = p -> p.getY() == 0 ? ParticleScene.WATER : ParticleScene.AIR;
            scene.river = Vec3.ZERO;
            var leaf = spawn(.4);
            var state = (LeafDrift.State) drift.get(leaf);
            try {
                for (int tick = 0; tick < 40; tick++) leaf.tick();
                assertEquals(LeafDrift.Mode.FLOAT, state.mode);
                float prior = 1, worst = 0;
                for (int frame = 0; frame <= 36; frame++) {
                    var box = leaf.getBoundingBox();
                    double d = 40 + frame * .25;
                    scene.camera = new Vec3(box.getCenter().x + d, box.minY, box.getCenter().z);
                    leaf.tick();
                    if (leaf.isAlive()) tail.invoke(leaf, (Object) null);
                    float next = leaf.isAlive() ? ParticleScene.value(leaf, "alpha") : 0;
                    worst = Math.max(worst, Math.abs(next - prior));
                    prior = next;
                    assertEquals(1, state.alpha);
                    if (d < 48) assertTrue(leaf.isAlive());
                    if (!leaf.isAlive()) break;
                }
                System.out.printf("River leaf maximum alpha step at camera edge %.4f%n", worst);
                assertFalse(leaf.isAlive());
                assertEquals(0, live.getInt(null));
                assertTrue(worst < .06);
            } finally {
                leaf.remove();
            }
        }
    }

    @Test void aStationaryCameraDoesNotCompoundTheRiverFadeOrInterfereWithSinking() throws Exception {
        try (var scene = new ParticleScene()) {
            scene.sample = p -> p.getY() == 0 ? ParticleScene.WATER : ParticleScene.AIR;
            var leaf = spawn(.4);
            var state = (LeafDrift.State) drift.get(leaf);
            try {
                for (int i = 0; i < 40; i++) leaf.tick();
                state.snagged = true;
                state.snagHold = 40;
                var box = leaf.getBoundingBox();
                var edge = new Vec3(box.getCenter().x + 44, box.minY, box.getCenter().z);
                scene.camera = edge;
                for (int tick = 0; tick < 24; tick++) {
                    if (tick == 20) state.startSink();
                    if (tick == 23) scene.camera = Vec3.ZERO;
                    leaf.tick();
                    int reads = scene.reads.size();
                    tail.invoke(leaf, (Object) null);
                    assertEquals(reads, scene.reads.size());
                    assertEquals((tick < 23 ? .5 : 1) * state.alpha, ParticleScene.value(leaf, "alpha"), .001);
                }
            } finally {
                leaf.remove();
            }
        }
    }

    @Test void divertedLeavesStopAtTheSnowBankAndReleaseTheParticleSlot() throws Exception {
        try (var scene = new ParticleScene()) {
            for (int layers : new int[]{1, 2, 3, 4, 5, 6, 7, 8, -1}) {
                var snow = new ParticleScene.Cell(false, false, MapColor.SNOW, 0, layers);
                scene.sample = p -> p.getY() == 0 ? snow : ParticleScene.AIR;
                double surface = layers < 0 ? 1 : layers / 8.;
                for (int phase = 0; phase < 8; phase++) {
                    var leaf = spawn(phase * Math.PI / 4);
                    assertEquals(1, live.getInt(null));
                    for (int tick = 0; tick < 60 && leaf.isAlive(); tick++) {
                        leaf.tick();
                        tail.invoke(leaf, (Object) null);
                        assertEquals(leaf.getBoundingBox().minY > surface, leaf.isAlive());
                    }
                    assertFalse(leaf.isAlive());
                    leaf.remove();
                    assertEquals(0, live.getInt(null));
                }
            }
        }
    }

    private static LeafDriftAccess access(LeafDrift.State state) {
        return new LeafDriftAccess() {
            public boolean cheesefries$lodged() { return state.lodged; }
            public void cheesefries$windX(double wind) { state.windX = wind; }
            public void cheesefries$windZ(double wind) { state.windZ = wind; }
            public void cheesefries$setX(double velocity) { state.vx = velocity; }
            public void cheesefries$setZ(double velocity) { state.vz = velocity; }
        };
    }

    @Test void floatingLeavesFollowTheLiveWindWhileRiverVelocityRemainsAdditive() throws Exception {
        // The plain JVM does not weave the before-step hook. Invoke it on the
        // scene copy and let WG perform the complete current and collision step.
        var hook = constructor.getDeclaringClass().getDeclaredMethod("cheesefries$riverWind",
                Object.class, double.class, Object.class, RandomGenerator.class);
        hook.setAccessible(true);
        for (double current : new double[]{0, .04, .15}) try (var scene = new ParticleScene()) {
            scene.river = new Vec3(current, 0, 0);
            scene.sample = p -> ParticleScene.WATER;
            var leaf = spawn(.4);
            var state = (LeafDrift.State) drift.get(leaf);
            var access = access(state);
            var random = new Random(243);
            try {
                for (double sign : new double[]{1, -1, 0, 1}) {
                    weather.wind(.54 * sign, -.72 * sign, 0);
                    for (int tick = 0; tick < 80; tick++) {
                        scene.camera = leaf.getBoundingBox().getCenter();
                        assertEquals(true, hook.invoke(leaf, access, leaf.getBoundingBox().minY, null, random));
                        leaf.tick();
                        assertTrue(leaf.isAlive());
                    }
                    assertEquals(LeafDrift.Mode.FLOAT, state.mode);
                    if (sign == 0) assertEquals(current == 0, state.lodged);
                    if (state.lodged) {
                        assertTrue(state.speed() <= LeafDrift.V_STILL + 1e-6);
                    } else {
                        assertEquals(current + LeafDrift.W * .54 * sign, state.vx, .0001);
                        assertEquals(-LeafDrift.W * .72 * sign, state.vz, .0001);
                    }
                }
            } finally {
                leaf.remove();
            }
        }
    }

    @Test void invalidWindAndCalmClearBothDriftInputsWithoutChangingVelocity() {
        var state = LeafDrift.State.seeded(.9, -.3, new Random(243));
        state.vx = .15;
        state.vz = -.08;
        for (boolean reset : new boolean[]{false, true}) {
            weather.wind(.9, -.3, 0);
            weather.riverWind(access(state));
            assertEquals(.9, state.windX);
            assertEquals(-.3, state.windZ);
            if (reset) weather.wind(0, 0, 0);
            else weather.wind(.9, Double.NaN, 0);
            weather.riverWind(access(state));
            assertEquals(0, state.windX);
            assertEquals(0, state.windZ);
            assertEquals(.15, state.vx);
            assertEquals(-.08, state.vz);
        }
    }

    @Test void currentSnagAndSinkStayEntirelyWithWorldGenerator() throws Exception {
        try (var scene = new ParticleScene()) {
            scene.river = new Vec3(-.15, 0, .01);
            scene.sample = p -> p.getY() == 0 ? ParticleScene.WATER : ParticleScene.AIR;
            var leaf = spawn(.4);
            var state = (LeafDrift.State) drift.get(leaf);
            for (int tick = 0; tick < 48; tick++) {
                leaf.tick();
                int reads = scene.reads.size();
                tail.invoke(leaf, (Object) null);
                if (state.mode == LeafDrift.Mode.FLOAT) {
                    assertEquals(reads, scene.reads.size());
                    assertEquals(.855, leaf.getBoundingBox().minY, 1e-6);
                }
                assertTrue(leaf.isAlive());
            }
            assertEquals(LeafDrift.Mode.FLOAT, state.mode);
            assertTrue(state.vx < 0, "current overcame the opposing gust");
            state.snagged = true;
            state.snagHold = 20;
            for (int i = 0; i < 2; i++) {
                if (i == 1) state.startSink();
                leaf.tick();
                int reads = scene.reads.size();
                tail.invoke(leaf, (Object) null);
                assertEquals(reads, scene.reads.size());
                assertTrue(leaf.isAlive());
            }
            leaf.remove();
            assertEquals(0, live.getInt(null));
        }
    }
}

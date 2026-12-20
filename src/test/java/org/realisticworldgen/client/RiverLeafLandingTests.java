package org.realisticworldgen.client;

import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import org.cheesefries.weather.WeatherClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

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

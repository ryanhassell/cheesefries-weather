package org.realisticworldgen.client;

import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.world.level.material.MapColor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.FieldInsnNode;
import org.realisticworldgen.client.clouds.FunnelGeometryE;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.ParticleLookupTests.expire;
import static org.realisticworldgen.client.ParticleScene.*;

class ParticleMotionTests {
    private final ParticleScene scene = new ParticleScene();
    @AfterEach void close() { scene.close(); }

    @Test void steamRisesAndFadesInFreeAir() throws Exception {
        for (var type : List.of(SpringSteamParticle.class, SulfurSteamParticle.class)) {
            var p = scene.spawn(type, "provider", 64, 0, .02, 0);
            for (int i = 0; i < 15; i++) p.tick();
            assertTrue(p.getBoundingBox().minY > 64.1);
            assertTrue(value(p, "alpha") > .25);
            expire(p);
        }
    }

    @Test void geyserReachesItsApexThenDescendsAndExpires() throws Exception {
        var p = scene.spawn(GeyserSprayParticle.class, "provider", 64, 0, .85, 0);
        double apex = 64;
        for (int i = 0; i < 40; i++) {
            p.tick();
            apex = Math.max(apex, p.getBoundingBox().minY);
        }
        assertTrue(apex > 71 && apex < 74);
        assertTrue(p.isAlive() && p.getBoundingBox().minY < apex - 5);
        expire(p);
    }

    @Test void underwaterParticlesRequireActualSubmergence() throws Exception {
        for (var type : List.of(VentShimmerParticle.class, VentSmokeParticle.class, BioluminescenceParticle.class)) {
            scene.sample = pos -> new Cell(false, false, MapColor.WATER, .5f);
            var below = scene.spawn(type, "provider", 64.1, 0, .02, 0);
            var above = scene.spawn(type, "provider", 64.7, 0, .02, 0);
            above.tick();
            below.tick();
            assertTrue(below.isAlive(), type.getName());
            assertFalse(above.isAlive(), type.getName());
            scene.sample = pos -> AIR;
            below.tick();
            assertFalse(below.isAlive(), type.getName());
        }
    }

    @Test void dryMagmaAndWaterVentNeedDifferentShimmerProviders() throws Exception {
        var water = scene.spawn(VentShimmerParticle.class, "provider", 65.1, 0, .02, 0);
        var air = scene.spawn(HazeParticle.class, "shimmer", 65.1, 0, .02, 0);
        water.tick();
        air.tick();
        assertFalse(water.isAlive());
        assertTrue(air.isAlive());
        expire(air);
        var sink = ParticleAssetsTests.method("VolcanicDepthsAmbience$LiveSink", "shimmer");
        var types = new java.util.HashSet<String>();
        for (var insn : sink.instructions) {
            if (insn instanceof FieldInsnNode field && field.desc.endsWith("ParticleType;")) types.add(field.name);
        }
        assertFalse(types.isEmpty(), "dry magma still needs a shimmer type");
        EffectProbe.check(!types.equals(java.util.Set.of("VENT_SHIMMER")), "dry shimmer uses only " + types);
    }

    @Test void alkaliFlySurvivesAirAndStopsBelowWater() throws Exception {
        var fly = scene.spawn(AlkaliFlyParticle.class, "provider", 64.3, 0, 0, 0);
        fly.tick();
        assertTrue(fly.isAlive());
        scene.sample = pos -> WATER;
        fly.tick();
        assertFalse(fly.isAlive());
    }

    @Test void glintsHoldAngularScaleAndFlashWithoutStayingOpaque() throws Exception {
        for (int y : new int[]{10, 90}) {
            var p = scene.spawn(GlintParticle.class, "provider", y, 0, 1, 0);
            double angular = p.getQuadSize(0) / Math.sqrt(.04 + y * y + 6.25);
            assertTrue(angular >= .00349 && angular < .00571);
            int bright = 0;
            for (int i = 0; i < p.getLifetime(); i++) {
                p.tick();
                if (value(p, "alpha") > .1) bright++;
            }
            assertTrue(bright > 0 && bright < p.getLifetime() / 2);
            expire(p);
        }
    }

    @Test void rainKeepsTrajectoryAndChangesScreenLeanWithCamera() throws Exception {
        scene.initialized = false;
        var p = scene.spawn(RainStreakParticle.class, "provider", 42, .3, -.6, 0);
        assertEquals(0, value(p, "roll"));
        scene.initialized = true;
        double x = p.getBoundingBox().minX;
        p.tick();
        float roll = value(p, "roll");
        assertTrue(Math.abs(roll) > .1);
        scene.forward.set(0, 0, -1);
        p.tick();
        assertEquals(-roll, value(p, "roll"), 1e-6);
        assertEquals(x + .6, p.getBoundingBox().minX, 1e-6);
        assertEquals(40.8, p.getBoundingBox().minY, 1e-6);
        expire(p);
    }

    @Test void sevenTypesOfFunnelDebrisReleaseExactlyOneSlot() throws Exception {
        var item = new VortexFeed.Item();
        item.groundY = 0;
        item.rc = 20;
        item.vmax = 50;
        item.baseY = 400;
        var c = new TornadoParticles.Ctx();
        c.counter = new int[1];
        c.item = item;
        c.size = 5;
        c.r0 = 3;
        c.r1 = 10;
        c.ymax = 25;
        c.vy = 3;
        c.life = 80;
        var constructor = ParticleScene.copy(TornadoDebrisParticle.class).getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        for (int kind = 0; kind < 7; kind++) {
            item.alpha = 1;
            c.kind = kind;
            c.fling = kind == 3;
            var p = (SingleQuadParticle) constructor.newInstance(null, 0, 0, 0, ParticleLifecycleTests.SPRITES, c);
            assertEquals(1, c.counter[0]);
            assertEquals(FunnelGeometryE.particleHalfCap(0), p.getQuadSize(0), 1e-6);
            p.tick();
            assertTrue(p.getBoundingBox().minY > 0);
            if (kind == 6) {
                item.alpha = 0;
                p.tick();
                assertFalse(p.isAlive());
            } else expire(p);
            p.remove();
            assertEquals(0, c.counter[0]);
        }
    }
}

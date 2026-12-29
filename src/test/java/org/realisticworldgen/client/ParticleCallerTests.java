package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.particle.v1.FabricSpriteSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.QuicksilverDropFall;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.GlowWormDripParticle.Stage;
import static org.realisticworldgen.client.ParticleScene.*;

class ParticleCallerTests {
    private final ParticleScene scene = new ParticleScene();
    @AfterEach void releaseScene() { scene.close(); }

    private SingleQuadParticle glow(Stage stage) throws Exception {
        var factory = copy(GlowWormDripParticle.class).getDeclaredMethod("provider", Stage.class, FabricSpriteSet.class);
        var provider = (ParticleProvider<?>) factory.invoke(null, stage, ParticleLifecycleTests.SPRITES);
        var p = (SingleQuadParticle) provider.createParticle(null, null, 0, 64.5, 0, 0, 0, 0, RandomSource.create(243));
        disableCollisions(p);
        return p;
    }

    @Test void hangingDropFallsOnceAndGroundContactCreatesOneLanding() throws Exception {
        var hang = glow(Stage.HANG);
        ParticleLookupTests.expire(hang);
        assertEquals(List.of("GLOW_WORM_DRIP_FALL"), scene.drops);
        var fall = glow(Stage.FALL);
        // Particle.move clears onGround in free flight. Supply the completed collision state.
        for (var flag : List.of("onGround", "stoppedByCollision")) {
            var field = Particle.class.getDeclaredField(flag);
            field.setAccessible(true);
            field.setBoolean(fall, true);
        }
        fall.tick();
        assertFalse(fall.isAlive());
        ParticleLookupTests.expire(glow(Stage.LAND));
        assertEquals(List.of("GLOW_WORM_DRIP_FALL", "GLOW_WORM_DRIP_LAND"), scene.drops);
    }

    @Test void glowDropInSourceWaterDoesNotProduceAGroundSplash() throws Exception {
        scene.sample = pos -> WATER;
        var drop = glow(Stage.FALL);
        drop.tick();
        assertFalse(drop.isAlive());
        assertTrue(scene.drops.isEmpty());
    }

    @Test void glowDropPassesThroughFlowingWaterOfTheSameType() throws Exception {
        // At 64.5 the drop is below the fluid surface, but this cell is not a source.
        scene.sample = pos -> new Cell(false, false, WATER.color(), .75f);
        var drop = glow(Stage.FALL);
        drop.tick();
        assertTrue(drop.isAlive());
        assertTrue(scene.drops.isEmpty());
    }

    @Test void quicksilverExpiresInOpenAirAndPicksStoneOnATie() {
        record Surface(double y) implements QuicksilverDropFall.World {
            public double solidTop(double from, double to) { return y; }
            public double quicksilverSurface(double from, double to) { return y; }
        }
        var fall = new QuicksilverDropFall(64);
        var air = new Surface(Double.NaN);
        for (int i = 1; i < QuicksilverDropFall.MAX_AGE; i++) {
            double y = fall.y();
            assertEquals(QuicksilverDropFall.Kind.FALLING, fall.tick(air).kind());
            assertTrue(fall.y() < y);
        }
        assertEquals(QuicksilverDropFall.Kind.EXPIRED, fall.tick(air).kind());
        assertEquals(QuicksilverDropFall.Kind.SOLID, new QuicksilverDropFall(64).tick(new Surface(63.96)).kind());
    }

    @Test void tornadoSpawnerCountsNearEyeDrawsAndHonorsMinimal() throws Exception {
        // No particle can expire in this 20 tick fixture. The sink accepts every request just
        // as the synchronous provider does, before any engine culling or GPU work.
        var emitter = copy(TornadoParticles.class);
        var tick = emitter.getDeclaredMethod("tick", ClientLevel.class);
        var ctx = (TornadoParticles.Ctx) emitter.getDeclaredField("CTX").get(null);
        var live = emitter.getDeclaredMethod("live");
        var item = new VortexFeed.Item();
        item.groundY = 0;
        item.rc = 20;
        item.vmax = 30; // EF0
        item.baseY = 400;
        item.reach = item.alpha = 1;
        scene.vortices.add(item);
        var providers = new ArrayList<int[]>();
        scene.acceptDebris = () -> {
            assertTrue(ctx.life > 20);
            providers.add(ctx.counter);
            ctx.counter[0]++;
        };
        scene.detail = ParticleStatus.ALL;
        scene.tick = -2;
        tick.invoke(null, (Object) null);
        assertEquals(0, live.invoke(null), "aloft");
        item.touchdown = true;
        scene.funnel = false;
        scene.tick++;
        tick.invoke(null, (Object) null);
        assertEquals(0, live.invoke(null), "funnel disabled");
        scene.funnel = true;
        int id = 100;
        boolean withinBudget = true;
        for (var detail : List.of(ParticleStatus.MINIMAL, ParticleStatus.DECREASED, ParticleStatus.ALL)) {
            item.id = ++id;
            scene.detail = detail;
            // A clock rewind between vortices does not retire particles already in the air.
            int previous = providers.size();
            for (scene.tick = 0; scene.tick < 20; scene.tick++) tick.invoke(null, (Object) null);
            int count = providers.size() - previous;
            assertEquals(providers.size(), live.invoke(null), "all accepted particles remain charged");
            if (count > 0) {
                int[] owner = providers.get(previous);
                assertEquals(count, owner[0], "per-vortex count");
                if (previous > 0) assertNotSame(providers.get(0), owner);
                for (int i = previous; i < providers.size(); i++) assertSame(owner, providers.get(i));
            }
            if (detail == ParticleStatus.MINIMAL) assertEquals(0, count);
            else {
                int target = detail == ParticleStatus.ALL ? 200 : 80;
                assertTrue(count > 0);
                withinBudget &= count <= target;
                System.out.printf("EF0 near eye %s after 20 ticks: %d accepted, target %d%n", detail, count, target);
            }
        }
        int airborne = (int) live.invoke(null);
        // Rewind with the same funnel still active. Its original cap must still apply.
        scene.tick = 4;
        tick.invoke(null, (Object) null);
        scene.tick++;
        tick.invoke(null, (Object) null);
        assertEquals(airborne, providers.size(), "no second burst after a clock correction");
        scene.tick++;
        scene.vortices.clear();
        tick.invoke(null, (Object) null);
        System.out.printf("Tornado counters immediately after feed empties: %d%n", live.invoke(null));
        EffectProbe.check(withinBudget, "near-eye debris exceeds the requested EF0 target");
        assertEquals(airborne, live.invoke(null), "airborne debris still counts after feed loss");
        for (int[] provider : providers) assertTrue(--provider[0] >= 0, "release each piece once");
        scene.tick++;
        tick.invoke(null, (Object) null);
        assertEquals(0, live.invoke(null), "all debris retired");
    }
}

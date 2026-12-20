package org.realisticworldgen.client;

import net.minecraft.client.particle.SingleQuadParticle;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SteamAndAshTests {
    private static final List<Class<?>> STEAM = List.of(SpringSteamParticle.class, SulfurSteamParticle.class);

    private static boolean call(SingleQuadParticle p, String handler) throws Exception {
        var method = p.getClass().getDeclaredMethod("cheesefries$" + handler, CallbackInfo.class);
        method.setAccessible(true);
        var callback = new CallbackInfo(handler, true);
        method.invoke(p, callback);
        return callback.isCancelled();
    }

    @Test void newlyQueuedSteamStartsClearThenUsesItsOwnFadeAndLifetime() throws Exception {
        try (var scene = new ParticleScene()) {
            for (var type : STEAM) {
                var p = scene.spawn(type, "provider", 72, 0, .03, 0);
                call(p, "startClear");
                assertEquals(0, ParticleScene.value(p, "alpha"));
                for (int tick = 1; tick <= p.getLifetime(); tick++) {
                    assertFalse(call(p, "checkSource"));
                    p.tick();
                    call(p, "checkDrift");
                    assertTrue(p.isAlive());
                    float alpha = ParticleScene.value(p, "alpha");
                    if (tick == 1) assertTrue(alpha > 0 && alpha < .22f);
                    if (tick == p.getLifetime()) assertEquals(0, alpha);
                }
                p.tick();
                assertFalse(p.isAlive());
            }
        }
    }

    @Test void steamRetiresBeforePhysicsOnUnloadAndAfterCrossingIntoMissingChunk() throws Exception {
        try (var scene = new ParticleScene()) {
            for (var type : STEAM) {
                var gone = scene.spawn(type, "provider", 72, 0, .03, 0);
                scene.loaded = (x, z) -> false;
                assertTrue(call(gone, "checkSource"));
                assertFalse(gone.isAlive());

                // The fixture starts at x=-.2. A positive drift crosses into chunk zero.
                scene.loaded = (x, z) -> x < 0;
                var crossing = scene.spawn(type, "provider", 72, .25, .03, 0);
                assertFalse(call(crossing, "checkSource"));
                crossing.tick();
                call(crossing, "checkDrift");
                assertFalse(crossing.isAlive());
            }
        }
    }

    @Test void aBedNeedsItsChunkButAirborneAshDoesNot() throws Exception {
        try (var scene = new ParticleScene()) {
            var bed = scene.spawn(AshParticle.class, "bed", 72, 0, .7, 0);
            assertFalse(call(bed, "checkBed"));
            bed.tick();
            scene.loaded = (x, z) -> false;
            assertTrue(call(bed, "checkBed"));
            assertFalse(bed.isAlive());
            int checks = scene.chunkChecks;
            var falling = scene.spawn(AshParticle.class, "falling", 80, .03, -.03, 0);
            assertFalse(call(falling, "checkBed"));
            falling.tick();
            assertTrue(falling.isAlive());
            assertEquals(checks, scene.chunkChecks);
        }
    }
}

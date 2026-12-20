package org.realisticworldgen.client;

import net.minecraft.client.multiplayer.ClientLevel;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.InvocationTargetException;

import static org.junit.jupiter.api.Assertions.*;

class RiverSeedTests {
    private static Class<?> hooks() throws Exception {
        return ParticleScene.copy(Class.forName("org.cheesefries.weather.mixin.RiverSeedMixin"));
    }

    @Test void onlyDistantHorizontalTravelExpiresTheRiverSurveyWhenThePlayerSurfaces() throws Exception {
        var type = hooks();
        var origin = type.getDeclaredMethod("cheesefries$riverOrigin", Air.State.class, CallbackInfo.class);
        var travel = type.getDeclaredMethod("cheesefries$riverTravel", Air.State.class, CallbackInfoReturnable.class);
        var gate = type.getDeclaredField("gate");
        origin.setAccessible(true);
        travel.setAccessible(true);
        gate.setAccessible(true);
        var emitter = type.getDeclaredConstructor().newInstance();
        var state = new Air.State();
        for (int[] move : new int[][]{{0, 0}, {64, 0}, {0, -65}, {46, 46}, {-256, 0}}) {
            state.x = -177.5;
            state.z = 213;
            state.y = 65;
            origin.invoke(emitter, state, null);
            gate.setInt(emitter, LeafDrift.SEED_GATE);
            state.underwater = true;
            state.x += move[0];
            state.z += move[1];
            state.y -= 5;
            travel.invoke(emitter, state, null);
            assertEquals(LeafDrift.SEED_GATE, gate.getInt(emitter));
            state.underwater = false;
            state.y += 90;
            travel.invoke(emitter, state, null);
            assertEquals(Math.hypot(move[0], move[1]) > 64 ? 0 : LeafDrift.SEED_GATE, gate.getInt(emitter));
            origin.invoke(emitter, state, null);
            gate.setInt(emitter, LeafDrift.SEED_GATE);
            travel.invoke(emitter, state, null);
            assertEquals(LeafDrift.SEED_GATE, gate.getInt(emitter), "do not repeat a fresh survey");
        }
    }

    @Test void upstreamWalkStopsAtTheLastLoadedColumnAndResumesAfterStreaming() throws Exception {
        var loaded = hooks().getDeclaredMethod("cheesefries$loadedColumn", ClientLevel.class, int.class, int.class);
        loaded.setAccessible(true);
        try (var scene = new ParticleScene()) {
            LeafDrift.ColumnProbe water = (x, z) -> {
                try {
                    return (boolean) loaded.invoke(null, null, x >> 4, z >> 4)
                            ? new LeafDrift.Column(64, -.04, 0) : null;
                } catch (IllegalAccessException | InvocationTargetException e) {
                    throw new AssertionError(e);
                }
            };
            for (int edge : new int[]{-16, 0, 16}) {
                scene.loaded = (cx, cz) -> cx == (edge >> 4) - 1 && cz == -1;
                assertNull(LeafDrift.seedPoint(edge, -1, water));
                assertEquals(edge - .5, LeafDrift.seedPoint(edge - 2, -1, water)[0]);
                scene.loaded = (cx, cz) -> true;
                assertEquals(edge + 6.5, LeafDrift.seedPoint(edge - 2, -1, water)[0]);
            }
            assertTrue(scene.chunkChecks > 0);
        }
    }
}

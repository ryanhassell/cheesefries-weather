package org.realisticworldgen.client;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4fc;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.WeatherSurfaceCoatingFarMesh.Quad;
import org.realisticworldgen.client.WeatherSurfaceCoatingMesh.Face;
import org.realisticworldgen.client.clouds.FarPlane;
import org.realisticworldgen.client.clouds.FunnelDeck;
import org.realisticworldgen.client.clouds.FunnelGeometry;
import org.realisticworldgen.client.clouds.FunnelGeometryE;
import org.realisticworldgen.fabric.VolcanoQuakePayload.Quake;
import org.realisticworldgen.planet.atmosphere.FlashEvent;

import javax.imageio.ImageIO;
import java.lang.reflect.Proxy;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SurfaceEffectsTests {
    @Test @Tag("wg-followup") void funnelFlashUsesWeatherTimeAndExpiresOnRollback() throws Exception {
        // FlashWindow was added after the original preview. Keep the renderer's GPU pipelines unloaded.
        var type = Class.forName(StormFunnelRenderer.class.getName() + "$FlashWindow");
        var source = Class.forName(type.getName() + "$Source");
        var window = type.getDeclaredConstructor().newInstance();
        var sample = type.getDeclaredMethod("sample", double.class, source);
        var lift = type.getDeclaredMethod("lift", double.class, double.class);
        var flash = new FlashEvent(12_001, 20, 200, 30, false, false, 3);
        var sky = Proxy.newProxyInstance(source.getClassLoader(), new Class<?>[]{source}, (proxy, method, args) -> {
            @SuppressWarnings("unchecked") var events = (List<FlashEvent>) args[2];
            assertTrue(events.isEmpty());
            if ((long) args[0] <= flash.tick() && flash.tick() < (long) args[1]) events.add(flash);
            return null;
        });
        sample.invoke(window, 12_002.5, sky);
        assertEquals(.9 * Math.exp(-1), (double) lift.invoke(window, 20., 30.), 1e-10);
        assertEquals(0., lift.invoke(window, 8020., 30.));
        for (double tick : new double[]{12_005.9, 12_006, 300, Double.NaN}) {
            sample.invoke(window, tick, sky);
            assertEquals(tick < 12_006 && tick >= 12_001, (double) lift.invoke(window, 20., 30.) > 0);
        }
    }

    @Test void lightningNeedsOpenSkyAndQueuedBoltsYieldToVanilla() {
        var cloud = new FlashEvent(12, 0, 200, 0, false, false, 3);
        assertEquals(AtmosphereFlashes.Action.SKY_FLASH, AtmosphereFlashes.classify(cloud, 0, 0, true));
        assertEquals(AtmosphereFlashes.Action.NONE, AtmosphereFlashes.classify(cloud, 0, 0, false));
        var queue = new AtmosphereFlashes.Queue();
        queue.offer(new FlashEvent(12, 0, 200, 0, true, false, 4), 60);
        queue.drain(62, (x, z, r) -> false, f -> fail("early bolt"));
        queue.drain(63, (x, z, r) -> true, f -> fail("duplicate bolt"));
        assertEquals(1, queue.dropped());
        assertEquals(0, queue.size());
    }

    @Test void funnelShellOccludesCloudsButMistAndRainStayTranslucent() {
        for (int layer : new int[]{FunnelGeometry.BAND, FunnelGeometry.ROPE, FunnelGeometry.WALL,
                FunnelGeometryE.CORE, FunnelGeometryE.SHEATH}) assertTrue(FunnelDeck.writesDepth(layer));
        for (int layer : new int[]{FunnelGeometry.DEBRIS, FunnelGeometry.SKIRT, FunnelGeometry.RAIN,
                FunnelGeometryE.WISP, FunnelGeometryE.PUFF}) assertFalse(FunnelDeck.writesDepth(layer));
        assertEquals(198, FunnelDeck.top(300, 63, 200));
        double far = FarPlane.depthFar(8, 32);
        assertEquals(100, FarPlane.compress(100, far));
        assertTrue(FarPlane.compress(14_000, far) < FarPlane.limit(far));
    }

    @Test void loggedCoverHidesTheInternalJoinAndLiftsVisibleFaces() {
        var faces = WeatherLoggedCoverMesh.skin(List.of(new AABB(0, 0, 0, .5, .25, 1),
                new AABB(.5, 0, 0, 1, .25, 1)));
        assertEquals(5, faces.size());
        for (var f : faces) {
            assertNotEquals(Direction.DOWN, f.direction());
            var lifted = WeatherLoggedCoverMesh.lift(f);
            assertEquals(f.direction().getStepX() / 512., lifted.x0() - f.x0());
            assertEquals(f.direction().getStepY() / 512., lifted.y0() - f.y0());
            assertEquals(f.direction().getStepZ() / 512., lifted.z0() - f.z0());
        }
    }

    @Test void coatingCullsOnlyThePartHiddenByANeighbor() {
        var cube = List.of(new AABB(0, 0, 0, 1, 1, 1));
        var faces = WeatherSurfaceCoatingMesh.skin(cube, 3 << (4 * Direction.EAST.get3DDataValue()));
        assertEquals(1, faces.size());
        assertTrue(WeatherSurfaceCoatingMesh.cullBoundary(faces, Direction.EAST, cube).isEmpty());
        var slab = List.of(new AABB(0, 0, 0, 1, .5, 1));
        double x = 1 + 3 / 128.;
        assertEquals(List.of(new Face(Direction.EAST, 3, x, .5, 0, x, 1, 1)),
                WeatherSurfaceCoatingMesh.cullBoundary(faces, Direction.EAST, slab));
    }

    @Test void farMeshCombinesAdjacentFrostButKeepsGlazeSeparate() {
        var left = new Face(Direction.UP, 1, -1, 64, 0, 0, 64, 1);
        var right = new Face(Direction.UP, 1, 0, 64, 0, 1, 64, 1);
        var frost = new Quad<>("frost", left);
        var joined = WeatherSurfaceCoatingFarMesh.merge(List.of(frost, new Quad<>("frost", right)));
        assertEquals(List.of(new Quad<>("frost", new Face(Direction.UP, 1, -1, 64, 0, 1, 64, 1))), joined);
        assertEquals(2, WeatherSurfaceCoatingFarMesh.merge(List.of(frost, new Quad<>("glaze", right))).size());
    }

    @Test void salarReflectsTheHorizonMoreThanTheZenithAndDimsInRain() throws Exception {
        var corner = SalarMirror.class.getDeclaredMethod("corner", Vec3.class, Vector3fc.class, Vector4fc.class,
                double.class, double.class, double.class, double.class);
        corner.setAccessible(true);
        var eye = new Vec3(0, 65, 0);
        var sky = new Vector3f(.5f, .7f, 1);
        int down = (int) corner.invoke(null, eye, sky, null, 1., 0., 64., 0.);
        int far = (int) corner.invoke(null, eye, sky, null, 1., 100., 64., 0.);
        int rain = (int) corner.invoke(null, eye, sky, null, .2, 100., 64., 0.);
        assertEquals(5, down >>> 24);
        assertTrue((far >>> 24) > 235);
        assertEquals((far >>> 24) * .2, rain >>> 24, 1);
        var foam = ImageIO.read(getClass().getResource("/assets/realistic_worldgen/textures/environment/surf_foam.png"));
        assertTrue((foam.getRGB(0, 0) >>> 24) > 0, "mirror samples UV (0,0)");
    }

    @Test void quakeReturnsToRestAndRespectsTheAccessibilitySlider() {
        try {
            for (double scale : new double[]{0, .5, 1}) {
                QuakeShake.start(new Quake(60, 1));
                double yaw = 0, pitch = 0, clipped = 90;
                for (int tick = 1; tick <= 60; tick++) {
                    var delta = QuakeShake.step(scale);
                    yaw += delta[0];
                    pitch += delta[1];
                    clipped = Math.clamp(clipped + delta[1], -90, 90);
                    assertEquals(QuakeShake.yaw(scale, tick, 60), yaw, 1e-10);
                    assertEquals(QuakeShake.pitch(scale, tick, 60), pitch, 1e-10);
                }
                assertFalse(QuakeShake.running());
                System.out.printf("Quake at scale %.1f from +90 pitch ends at %.5f after clamping%n", scale, clipped);
            }
        } finally {
            QuakeShake.forget();
        }
    }

    @Test void plumesRespectWindCapAndOnlyVolcanicSlowFlowsCoolAwayFromVents() {
        var wind = PlumeWind.velocity(-3, 4, 1.35);
        assertEquals(.06 * 1.35, Math.hypot(wind.x(), wind.z()), 1e-9);
        assertEquals(0, PlumeWind.velocity(.001, 0, 1).x());
        assertTrue(LavaLook.cooling(true, 25, false, .29));
        assertFalse(LavaLook.cooling(true, 24, true, 0));
        assertFalse(LavaLook.cooling(true, 25, false, .3));
        assertFalse(LavaLook.cooling(false, 25, true, 0));
    }
}

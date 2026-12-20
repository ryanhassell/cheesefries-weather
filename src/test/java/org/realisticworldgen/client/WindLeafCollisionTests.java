package org.realisticworldgen.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.FallingLeavesParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.cheesefries.weather.WeatherClient;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Run the actual cancellable handler against a wall, floor and fluid surface without a level. */
class WindLeafCollisionTests {
    private final Class<?> type;
    private final Method drift;
    private final WeatherClient client = new WeatherClient();

    WindLeafCollisionTests() throws Exception {
        type = ParticleScene.copy(Class.forName("org.cheesefries.weather.mixin.WindLeafMixin"));
        drift = type.getDeclaredMethod("cheesefries$drift", CallbackInfo.class);
        drift.setAccessible(true);
    }

    static class Leaf extends FallingLeavesParticle {
        List<VoxelShape> solids = List.of();
        boolean blocked;

        Leaf(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
            super(level, x, y, z, sprite, 1, 1, false, false, 1, 1);
            hasPhysics = false; // Supply shapes here instead of querying a ClientLevel.
        }

        // A wall or floor spans the entire cross-section, so only one axis can clip.
        // Match 26.3 Particle.move: the resolved displacement moves the box and a
        // clipped horizontal component is set to zero, including at partial contact.
        @Override public void move(double dx, double dy, double dz) {
            var box = getBoundingBox();
            double mx = Shapes.collide(Axis.X, box, solids, dx);
            double my = Shapes.collide(Axis.Y, box, solids, dy);
            double mz = Shapes.collide(Axis.Z, box, solids, dz);
            super.move(mx, my, mz);
            onGround = dy < 0 && my != dy;
            if (mx != dx) xd = 0;
            if (mz != dz) zd = 0;
            blocked = mx != dx || mz != dz;
        }

        void size(float size) {
            quadSize = size;
            setSize(size, size);
        }
    }

    private Leaf spawn(double y) throws Exception {
        return (Leaf) type.getDeclaredConstructors()[0].newInstance(null, .5, y, .5, null);
    }

    private void tick(Leaf leaf) throws Exception {
        var info = new CallbackInfo("tick", true);
        drift.invoke(leaf, info);
        assertTrue(info.isCancelled());
    }

    @Test void gustsStopAtTheFirstBlockedSideWithoutRemovingFreeSiblings() throws Exception {
        try (var scene = new ParticleScene()) {
            int contacts = 0, continued = 0, repeats = 0;
            for (long seed : new long[]{243, 847, 12345, -431}) {
                var random = new Random(seed);
                for (int side = 0; side < 4; side++) {
                    boolean x = side < 2, positive = side % 2 == 0;
                    int start = positive ? 1 : -1;
                    var wall = x ? Shapes.box(start, -16, -16, start + 1, 16, 16)
                            : Shapes.box(-16, -16, start, 16, 16, start + 1);
                    for (int n = 0; n < 32; n++) {
                        double wind = (positive ? 1 : -1) * (.25 + .75 * random.nextDouble());
                        client.wind(x ? wind : 0, x ? 0 : wind, n % 2);
                        double phase = random.nextDouble() * 2 * Math.PI;
                        var leaf = spawn(8);
                        var free = spawn(8);
                        float size = n % 4 < 2 ? .05f : .075f;
                        leaf.size(size);
                        free.size(size);
                        leaf.solids = List.of(wall);
                        client.carry(leaf, phase);
                        client.carry(free, phase);
                        for (int tick = 0; tick < 48 && !leaf.blocked; tick++) {
                            tick(leaf);
                            tick(free);
                            assertTrue(free.isAlive(), "unobstructed sibling");
                            if (!leaf.blocked) assertEquals(free.getBoundingBox(), leaf.getBoundingBox());
                        }
                        if (leaf.blocked) {
                            contacts++;
                            assertFalse(wall.bounds().intersects(leaf.getBoundingBox()));
                            if (leaf.isAlive()) continued++;
                            for (int tick = 0; tick < 16 && leaf.isAlive(); tick++) {
                                tick(leaf);
                                assertFalse(wall.bounds().intersects(leaf.getBoundingBox()));
                                if (leaf.blocked) repeats++;
                            }
                        }
                    }
                }
            }
            System.out.printf("Carried leaves: 512 pairs, %d contacts, %d still flying, %d repeat contacts in 16 ticks%n",
                    contacts, continued, repeats);
            assertEquals(512, contacts);
            assertEquals(0, continued);
            assertEquals(0, repeats);
        }
    }

    @Test void movingParallelToASideDoesNotCountAsImpact() throws Exception {
        try (var scene = new ParticleScene()) {
            for (double phase : new double[]{0, Math.PI}) {
                client.wind(.9, 0, 0);
                var leaf = spawn(8);
                leaf.solids = List.of(Shapes.box(-16, -16, 1, 16, 16, 2));
                client.carry(leaf, phase);
                for (int tick = 0; tick < 80; tick++) tick(leaf);
                assertTrue(leaf.isAlive());
                assertTrue(leaf.getBoundingBox().minX > 4);
            }
        }
    }

    @Test void vanillaDropsBypassTheHandlerAndCarriedDropsStopAtFloorAndWater() throws Exception {
        try (var scene = new ParticleScene()) {
            var ordinary = spawn(1);
            var info = new CallbackInfo("tick", true);
            drift.invoke(ordinary, info);
            assertFalse(info.isCancelled());
            var floor = spawn(.5);
            floor.solids = List.of(Shapes.box(-16, -1, -16, 16, 0, 16));
            client.carry(floor, 0);
            for (int i = 0; i < 32 && floor.isAlive(); i++) tick(floor);
            assertFalse(floor.isAlive());
            assertEquals(0, floor.getBoundingBox().minY, 1e-9);
            scene.sample = p -> p.getY() == 0 ? ParticleScene.WATER : ParticleScene.AIR;
            var drop = spawn(1);
            client.carry(drop, 0);
            for (int i = 0; i < 16 && drop.isAlive(); i++) {
                tick(drop);
                assertEquals(drop.getBoundingBox().minY > .875, drop.isAlive());
            }
            assertFalse(drop.isAlive());
        }
    }
}

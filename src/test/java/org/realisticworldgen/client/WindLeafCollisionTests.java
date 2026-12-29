package org.realisticworldgen.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.FallingLeavesParticle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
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

    @Test void chunkLossEndsFlightBeforeMotionOrSamplingAndChecksOnlyTheOccupiedChunk() throws Exception {
        try (var scene = new ParticleScene()) {
            var leaf = spawn(8);
            client.wind(.9, 0, 0);
            client.carry(leaf, 0);
            tick(leaf);
            var before = leaf.getBoundingBox();
            assertEquals(1, scene.chunkChecks);
            scene.loaded = (x, z) -> false;
            tick(leaf);
            assertFalse(leaf.isAlive());
            assertEquals(before, leaf.getBoundingBox());
            assertEquals(2, scene.chunkChecks);
            assertEquals(1, scene.reads.size());
        }
    }

    @Test void crossingIntoMissingNeighborsCannotReadAnEmptyPlaceholderAsAir() throws Exception {
        for (int seam : new int[]{-16, 0, 16}) for (int sign : new int[]{-1, 1}) {
            for (boolean present : new boolean[]{true, false}) try (var scene = new ParticleScene()) {
                int target = Math.floorDiv(seam, 16) - (sign < 0 ? 1 : 0);
                scene.loaded = (x, z) -> present || x != target;
                var leaf = (Leaf) type.getDeclaredConstructors()[0].newInstance(null, seam - sign * .001, 8., .5, null);
                client.wind(sign * .9, 0, 0);
                client.carry(leaf, 0);
                tick(leaf);
                assertEquals(2, scene.chunkChecks);
                assertEquals(present, leaf.isAlive());
                assertEquals(present ? 1 : 0, scene.reads.size());
                if (present) assertEquals(target, Math.floorDiv(scene.reads.getFirst().getX(), 16));
            }
        }
    }

    @Test void leavingTheAreaStopsFallbackFlightsBeforeTheirNextWorldRead() throws Exception {
        try (var scene = new ParticleScene()) {
            int continued = 0;
            for (long seed : new long[]{243, 847, 12345, -431}) {
                var random = new Random(seed);
                for (int i = 0; i < 8; i++) {
                    scene.camera = Vec3.ZERO;
                    client.wind(i % 2 == 0 ? 0 : .9, 0, i % 3 == 0 ? 1 : 0);
                    var leaf = spawn(8);
                    client.carry(leaf, random.nextDouble() * Math.TAU);
                    tick(leaf);
                    scene.camera = new Vec3(128, 8, 0);
                    for (int tick = 0; tick < 300 && leaf.isAlive(); tick++) {
                        tick(leaf);
                        if (leaf.isAlive()) continued++;
                    }
                }
            }
            System.out.printf("32 fallback leaves after travel, %d extra ticks and %d extra reads%n",
                    continued, scene.reads.size() - 32);
            assertEquals(0, continued);
            assertEquals(32, scene.reads.size());
            assertEquals(32, scene.chunkChecks);
        }
    }

    @Test void queuedCrownLeafAlreadyMatchesTheCameraFadeBeforeItsFirstTick() throws Exception {
        try (var scene = new ParticleScene()) {
            client.wind(.9, 0, 0);
            for (int height : new int[]{0, 48, 52, 56, 60, 63, 64, 80, -56}) {
                var engine = new ParticleEngine(null, null);
                var leaf = spawn(80);
                leaf.size(.075f);
                var box = leaf.getBoundingBox();
                scene.camera = new Vec3(.5, 80 + height, .5);
                int reads = scene.reads.size(), checks = scene.chunkChecks;
                String empty = engine.countParticles();
                engine.add(leaf);
                client.carry(leaf, .4);
                engine.tick(); // Admits this frame's new leaves after ticking the existing groups.
                assertNotEquals(empty, engine.countParticles());
                float visible = .075f * (float) AirBudget.fade(Math.abs(height), 48, 64);
                for (int frame = 0; frame < 16; frame++)
                    assertEquals(visible, leaf.getQuadSize(frame / 16f), 1e-6, "height " + height);
                assertEquals(box, leaf.getBoundingBox());
                assertEquals(reads, scene.reads.size());
                assertEquals(checks, scene.chunkChecks);
                tick(leaf);
                if (visible > 0) assertEquals(visible, leaf.getQuadSize(0), 1e-6);
                else assertFalse(leaf.isAlive());
            }
        }
    }

    @Test void approachingAndReturningRestoreTheOriginalSizeWithoutExtraBlockReads() throws Exception {
        try (var scene = new ParticleScene()) {
            var leaf = spawn(8);
            leaf.size(.05f);
            client.wind(0, 0, 0);
            client.carry(leaf, 1);
            int ticks = 0;
            for (int distance : new int[]{48, 52, 56, 56, 56, 60, 63, 60, 56, 52, 48, 0}) {
                var box = leaf.getBoundingBox();
                scene.camera = new Vec3(box.getCenter().x + distance, box.minY, box.getCenter().z);
                tick(leaf);
                assertEquals(++ticks, scene.reads.size());
                assertEquals(.05 * AirBudget.fade(distance, 48, 64), leaf.getQuadSize(0), 1e-6);
                for (int frame = 0; frame < 30; frame++)
                    assertEquals(leaf.getQuadSize(0), leaf.getQuadSize(frame / 30f));
            }
            scene.initialized = false;
            scene.camera = new Vec3(128, 0, 0);
            tick(leaf);
            assertTrue(leaf.isAlive());
            assertEquals(.05f, leaf.getQuadSize(0));
        }
    }

    @Test void carriedLeavesTaperBeforeExpiryWithoutChangingTheFlightOrCollisionBox() throws Exception {
        try (var scene = new ParticleScene()) {
            for (double speed : new double[]{0, .25, .9}) {
                client.wind(speed, 0, 0);
                var leaf = spawn(28);
                leaf.size(.075f);
                var control = client.flight(.25);
                client.carry(leaf, .25);
                double x = .5, y = 28, z = .5;
                float size = leaf.getQuadSize(0);
                for (int i = 1; i <= 300; i++) {
                    control.step();
                    x += control.vx();
                    y += control.vy();
                    z += control.vz();
                    tick(leaf);
                    var box = leaf.getBoundingBox();
                    assertEquals(x, box.getCenter().x, 1e-6);
                    assertEquals(y, box.minY, 1e-6);
                    assertEquals(z, box.getCenter().z, 1e-6);
                    assertEquals(.075, box.getXsize(), 1e-6);
                    float next = leaf.getQuadSize(0);
                    if (i <= 288) assertEquals(.075f, next);
                    assertTrue(next <= size && size - next <= .01);
                    size = next;
                }
                System.out.printf("Expiry at Y %.3f with %.3f of original size%n", y, size / .075);
                assertTrue(y > 0);
                assertEquals(0, size);
                tick(leaf);
                assertFalse(leaf.isAlive());
            }
        }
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

    @Test void snowStopsCarriedLeavesAtTheRenderedSurface() throws Exception {
        int contacts = 0, buried = 0;
        try (var scene = new ParticleScene()) {
            for (long seed : new long[]{243, 847, 12345, -431}) {
                var random = new Random(seed);
                for (int layers : new int[]{-1, 1, 2, 3, 4, 5, 6, 7, 8}) {
                    var snow = new ParticleScene.Cell(false, false, MapColor.SNOW, 0, layers);
                    scene.sample = p -> p.getY() == 0 ? snow : ParticleScene.AIR;
                    double surface = layers < 0 ? 1 : layers / 8.;
                    // SnowLayerBlock's collision is one layer lower than its shape.
                    // Powder snow has no collision shape for ordinary falling particles.
                    double floor = Math.max(0, layers - 1) / 8.;
                    for (int n = 0; n < 8; n++) {
                        var leaf = spawn(surface + .25 + random.nextDouble());
                        leaf.solids = List.of(Shapes.box(-16, -1, -16, 16, floor, 16));
                        client.wind(random.nextDouble(), -.4, n % 2);
                        client.carry(leaf, random.nextDouble() * Math.TAU);
                        for (int t = 0; t < 48; t++) {
                            tick(leaf);
                            if (leaf.getBoundingBox().minY <= surface) {
                                contacts++;
                                if (leaf.isAlive()) buried++;
                                break;
                            }
                            assertTrue(leaf.isAlive(), "air above snow");
                        }
                    }
                }
            }
        }
        System.out.printf("Snow contacts %d, carried leaves still flying below surface %d%n", contacts, buried);
        assertEquals(288, contacts);
        assertEquals(0, buried);
    }

    @Test void shallowWaterAndPausedFramesUseTheRealSurfaceAndParticleClock() throws Exception {
        try (var scene = new ParticleScene()) {
            client.wind(.25, -.25, 1);
            for (int depth = 1; depth <= 8; depth++) {
                var water = new ParticleScene.Cell(false, false, MapColor.WATER, depth / 9f);
                scene.sample = p -> p.getY() == -3 ? water : ParticleScene.AIR;
                var leaf = spawn(-1.95);
                var control = spawn(-1.95);
                leaf.size(.05f);
                control.size(.05f);
                client.carry(leaf, .4);
                client.carry(control, .4);
                for (int t = 0; t < 50 && leaf.isAlive(); t++) {
                    var bounds = leaf.getBoundingBox();
                    int reads = scene.reads.size();
                    for (int frame = 0; frame < 20; frame++) leaf.getQuadSize(frame / 20f);
                    assertEquals(bounds, leaf.getBoundingBox());
                    assertEquals(reads, scene.reads.size());
                    tick(leaf);
                    tick(control);
                    assertEquals(control.getBoundingBox(), leaf.getBoundingBox());
                    assertEquals(leaf.getBoundingBox().minY > -3 + (double) water.height(), leaf.isAlive());
                    assertEquals(reads + 2, scene.reads.size(), "one cell per leaf tick");
                }
                assertFalse(leaf.isAlive());
            }
        }
    }

    @Test void aLeafCanTouchWaterOrSnowBeforeLeavingTheBankInOneTick() throws Exception {
        int missed = 0, falseHits = 0, cases = 0;
        for (boolean alongX : new boolean[]{true, false}) for (int sign : new int[]{-1, 1})
        for (int seam : new int[]{-16, 0, 16}) for (double wind : new double[]{.25, .9, 2.25})
        for (int kind : new int[]{1, 8, -1, -5}) for (double hit : new double[]{.25, .75}) {
            // Match the displayed trajectory. The centre exits halfway through the last
            // tick. Only a surface reached before that can stop this particular leaf.
            double phase = Math.atan2(alongX ? 0 : sign, alongX ? sign : 0);
            client.wind(alongX ? sign * wind : 0, alongX ? 0 : sign * wind, 0);
            var path = client.flight(phase);
            double start = seam, y = -3 + (kind > 0 ? kind / 9f : -kind / 8f);
            for (int tick = 0; tick < 12; tick++) {
                path.step();
                start -= (alongX ? path.vx() : path.vz()) * (tick == 11 ? .5 : 1);
                y -= path.vy() * (tick == 11 ? hit : 1);
            }
            var cell = kind > 0 ? new ParticleScene.Cell(false, false, MapColor.WATER, kind / 9f)
                    : new ParticleScene.Cell(false, false, MapColor.SNOW, 0, -kind);
            try (var scene = new ParticleScene()) {
                scene.sample = p -> p.getY() == -3 && ((alongX ? p.getX() : p.getZ()) < seam) == (sign > 0)
                        ? cell : ParticleScene.AIR;
                var leaf = (Leaf) type.getDeclaredConstructors()[0].newInstance(null,
                        alongX ? start : .5, y, alongX ? .5 : start, null);
                client.carry(leaf, phase);
                for (int i = 0; i < 12; i++) {
                    assertTrue(leaf.isAlive());
                    tick(leaf);
                }
                assertEquals(12, scene.reads.size());
                if (hit < .5 && leaf.isAlive()) missed++;
                if (hit > .5 && !leaf.isAlive()) falseHits++;
                cases++;
            }
        }
        System.out.printf("Bank crossings %d, missed contacts %d, false contacts %d%n", cases, missed, falseHits);
        assertEquals(0, missed);
        assertEquals(0, falseHits);
    }

    @Test void gustsCanCrossTheTopAndSideOfASnowbankInOneStep() throws Exception {
        int stopped = 0, passed = 0;
        for (boolean alongX : new boolean[]{true, false}) for (int sign : new int[]{-1, 1})
        for (int seam : new int[]{-16, 0, 16}) for (int layers : new int[]{-1, 8, 7, 0})
        for (double contact : new double[]{.25, .75}) {
            client.wind(alongX ? sign : 0, alongX ? 0 : sign, 0);
            double phase = Math.atan2(alongX ? 0 : sign, alongX ? sign : 0);
            var path = client.flight(phase);
            double start = seam, y = -2;
            // Reach Y -2 before or after leaving the bank halfway through tick 8.
            for (int i = 1; i <= 8; i++) {
                path.step();
                start -= (alongX ? path.vx() : path.vz()) * (i == 8 ? .5 : 1);
                y -= path.vy() * (i == 8 ? contact : 1);
            }
            var bank = layers == 0 ? ParticleScene.AIR
                    : new ParticleScene.Cell(false, false, MapColor.SNOW, 0, layers);
            try (var scene = new ParticleScene()) {
                scene.sample = p -> p.getY() == -3 && ((alongX ? p.getX() : p.getZ()) < seam) == (sign > 0)
                        ? bank : ParticleScene.AIR;
                var leaf = (Leaf) type.getDeclaredConstructors()[0].newInstance(null,
                        alongX ? start : .5, y, alongX ? .5 : start, null);
                client.carry(leaf, phase);
                for (int i = 1; i <= 8; i++) {
                    assertTrue(leaf.isAlive());
                    tick(leaf);
                }
                boolean hit = contact < .5 && (layers == 8 || layers == -1);
                if (hit && !leaf.isAlive()) stopped++;
                if (!hit && leaf.isAlive()) passed++;
                assertTrue(scene.reads.size() <= 9);
            }
        }
        assertEquals(24, stopped);
        assertEquals(72, passed);
    }

    @Test void diagonalGustTouchesOnlyTheBankBetweenItsTwoDryEndpoints() throws Exception {
        int missed = 0, falseHits = 0;
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1})
        for (boolean xFirst : new boolean[]{true, false}) for (int seam : new int[]{-16, 3, 16})
        for (int layers : new int[]{-1, 0, 1, 5, 8}) for (double contact : new double[]{.5, .9}) {
            client.wind(sx * .6, sz * .6, 0);
            double phase = Math.atan2(sz, sx);
            var path = client.flight(phase);
            double x = seam, z = seam, y = layers < 0 ? 1 : layers == 0 ? .875 : layers / 8.;
            // Tick 12 crosses one side at .25 and the other at .75.
            for (int i = 1; i <= 12; i++) {
                path.step();
                x -= path.vx() * (i < 12 ? 1 : xFirst ? .25 : .75);
                z -= path.vz() * (i < 12 ? 1 : xFirst ? .75 : .25);
                y -= path.vy() * (i < 12 ? 1 : contact);
            }
            int bx = seam + (xFirst == (sx > 0) ? 0 : -1);
            int bz = seam + (xFirst == (sz > 0) ? -1 : 0);
            var bank = layers == 0 ? ParticleScene.WATER : new ParticleScene.Cell(false, false, MapColor.SNOW, 0, layers);
            try (var scene = new ParticleScene()) {
                scene.sample = p -> p.getX() == bx && p.getY() == 0 && p.getZ() == bz ? bank : ParticleScene.AIR;
                var leaf = (Leaf) type.getDeclaredConstructors()[0].newInstance(null, x, y, z, null);
                client.carry(leaf, phase);
                for (int i = 0; i < 12; i++) {
                    assertTrue(leaf.isAlive());
                    tick(leaf);
                }
                if (contact < .75 && leaf.isAlive()) missed++;
                if (contact > .75 && !leaf.isAlive()) falseHits++;
            }
        }
        System.out.printf("Diagonal bank misses %d, false contacts %d%n", missed, falseHits);
        assertEquals(0, missed);
        assertEquals(0, falseHits);
    }

    @Test void crossingTwoChunkFacesNeverReadsAnUnloadedSideOrClipsAnExactCorner() throws Exception {
        client.wind(.6, .6, 0);
        var path = client.flight(Math.PI / 4);
        path.step();
        for (double first : new double[]{.25, .75}) try (var scene = new ParticleScene()) {
            scene.loaded = (cx, cz) -> cx == cz;
            scene.sample = p -> {
                assertEquals(p.getX() >> 4, p.getZ() >> 4);
                return ParticleScene.AIR;
            };
            var leaf = (Leaf) type.getDeclaredConstructors()[0].newInstance(null,
                    -first * path.vx(), .5, -.75 * path.vz(), null);
            client.carry(leaf, Math.PI / 4);
            tick(leaf);
            assertEquals(first == .75, leaf.isAlive());
            assertEquals(1, scene.reads.size());
            assertEquals(first == .75 ? 2 : 3, scene.chunkChecks);
        }
    }

    @Test void aChangedBankIsCheckedAgainBeforeTrustingTheOldSurface() throws Exception {
        client.wind(.9, .9, 0);
        double phase = Math.PI / 4;
        var path = client.flight(phase);
        path.step();
        double x = -path.vx(), z = -path.vz(), y = .875 - path.vy();
        path.step();
        // Leave the column across Z at .5 and X at .75. Contact at .625
        // is already outside the column even though X has not crossed.
        x -= path.vx() * .75;
        z -= path.vz() * .5;
        for (double hit : new double[]{.25, .625})
        for (boolean drained : new boolean[]{true, false}) for (boolean wet : new boolean[]{true, false}) {
            try (var scene = new ParticleScene()) {
                var leaf = (Leaf) type.getDeclaredConstructors()[0].newInstance(null, x, y - path.vy() * hit, z, null);
                client.carry(leaf, phase);
                scene.sample = p -> ParticleScene.WATER;
                tick(leaf);
                assertTrue(leaf.isAlive());
                scene.sample = p -> (p.getX() < 0 && p.getZ() < 0 ? !drained : wet)
                        ? ParticleScene.WATER : ParticleScene.AIR;
                tick(leaf);
                assertEquals((drained || hit > .5) && !wet, leaf.isAlive());
                // Only a flight that survived both endpoints checks the intervening column.
                int endpoints = drained && hit < .5 ? 3 : 2;
                assertEquals(endpoints + (leaf.isAlive() ? 1 : 0), scene.reads.size());
            }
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

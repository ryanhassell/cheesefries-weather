package org.realisticworldgen.client;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.cheesefries.weather.SalmonSightings;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.ClassNode;

import java.lang.invoke.MethodHandles;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class SalmonLandingTests {
    record Cell(String getBlock, float getOwnHeight) {
        Cell getFluidState() { return this; }
        boolean isAir() { return getBlock.equals("air"); }
    }

    static class Scene {
        static final String WATER = "water", RIPPLE = "ring";
        static final ThreadLocal<Scene> CURRENT = new ThreadLocal<>();
        Scene gameRenderer = this, level = this;
        boolean underwater, paused, frozen, missing, enabled = true;
        ParticleStatus particles = ParticleStatus.ALL;
        FogType fog = FogType.ATMOSPHERIC;
        Cell surface = new Cell(WATER, 8 / 9f), cover = new Cell("air", 0);
        int checks, reads, queries, draws;
        Vec3 current = new Vec3(.12, 0, 0), drift;

        static Scene getInstance() { return CURRENT.get(); }
        Scene mainCamera() { return this; }
        FogType getFogType() { return fog; }
        boolean isPaused() { return paused; }
        Scene tickRateManager() { return this; }
        boolean runsNormally() { return !frozen; }
        static boolean enabled(String type) { return getInstance().enabled; }
        Scene getChunkSource() { return this; }
        Scene getChunkNow(int x, int z) {
            assertEquals(-2, x);
            assertEquals(-1, z);
            checks++;
            return missing ? null : this;
        }
        Cell getBlockState(BlockPos pos) {
            reads++;
            assertEquals(-17, pos.getX());
            assertEquals(-1, pos.getZ());
            return pos.getY() == 63 ? surface : cover;
        }
        static Vec3 velocity(Scene level, BlockPos pos) {
            assertEquals(new BlockPos(-17, 63, -1), pos);
            level.queries++;
            return level.current;
        }
        static void draw(Scene s, String type, double x, double y, double z, double dx, double dy, double dz) {
            s.draws++;
            s.drift = new Vec3(dx, dy, dz);
        }
    }

    // Execute the compiled redirect with a one-column client and a recording Air.draw.
    private static Class<?> hook() throws Exception {
        var node = new ClassNode();
        try (var in = SalmonLandingTests.class.getResourceAsStream(
                "/org/cheesefries/weather/mixin/SalmonLandingMixin.class")) {
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG);
        }
        node.innerClasses.clear();
        node.access &= ~Opcodes.ACC_ABSTRACT;
        var names = new HashMap<String, String>();
        names.put(node.name, Type.getInternalName(SalmonLandingTests.class) + "Hook");
        for (String id : new String[]{"client/Minecraft", "client/Camera", "client/renderer/GameRenderer",
                "client/multiplayer/ClientLevel", "client/multiplayer/ClientChunkCache", "world/TickRateManager",
                "world/level/chunk/LevelChunk", "world/level/BlockGetter", "world/level/block/Blocks"})
            names.put("net/minecraft/" + id, Type.getInternalName(Scene.class));
        for (String id : new String[]{"client/Air", "client/Air$State", "fabric/AtmosphereContent",
                "client/ParticleSettings", "fabric/RiverFlow"})
            names.put("org/realisticworldgen/" + id, Type.getInternalName(Scene.class));
        for (String id : new String[]{"core/particles/ParticleOptions", "core/particles/SimpleParticleType",
                "core/particles/ParticleType", "world/level/block/Block"})
            names.put("net/minecraft/" + id, "java/lang/String");
        names.put("net/minecraft/world/level/block/state/BlockState", Type.getInternalName(Cell.class));
        names.put("net/minecraft/world/level/material/FluidState", Type.getInternalName(Cell.class));
        var out = new ClassWriter(0);
        node.accept(new ClassRemapper(out, new SimpleRemapper(Opcodes.ASM9, names)));
        return MethodHandles.lookup().defineHiddenClass(out.toByteArray(), true).lookupClass();
    }

    static Vec3 run(Class<?> type, Scene s, double x, double z) throws Exception {
        var method = type.getDeclaredMethod("cheesefries$landing", Scene.class, String.class,
                double.class, double.class, double.class, double.class, double.class, double.class);
        method.setAccessible(true);
        Scene.CURRENT.set(s);
        try {
            method.invoke(type.getDeclaredConstructor().newInstance(), s, Scene.RIPPLE, x, 63 + 8 / 9f + .01, z, 0., 0., 0.);
        } finally {
            Scene.CURRENT.remove();
        }
        assertEquals(1, s.draws);
        assertTrue(s.checks <= 1 && s.reads <= 2 && s.queries <= 1);
        return s.drift;
    }

    @Test void discontinuitiesReseedInsteadOfInventingLandings() {
        var history = new SalmonSightings();
        Object fish = new Object();
        assertFalse(history.consecutive(7, fish, 100, -16, 64, 0, .7f));
        assertTrue(history.consecutive(7, fish, 101, -15.72, 64.86, 0, .7f));
        assertFalse(history.consecutive(7, fish, 101, -16, 64, 0, .7f));
        assertFalse(history.consecutive(7, fish, 103, -16, 64, 0, .7f));
        assertFalse(history.consecutive(7, fish, 24103, -16, 64, 0, .7f));
        assertFalse(history.consecutive(7, fish, 104, -16, 64, 0, .7f));
        assertFalse(history.consecutive(7, fish, 105, 0, 64, 0, .7f));
        assertFalse(history.consecutive(7, fish, 106, 0, 64, 0, .35f));
        Object replacement = new Object();
        assertFalse(history.consecutive(7, replacement, 107, 0, 64, 0, .35f));
        assertTrue(history.consecutive(7, replacement, 108, 0, 63.5, 0, .35f));
    }

    @Test void surveyChurnDoesNotLoseAnOverlappingFish() {
        var history = new SalmonSightings();
        Object fish = new Object();
        for (int tick = 0; tick < 8; tick++) {
            for (int i = 1; i <= 39; i++)
                assertFalse(history.consecutive(40 * tick + i, new Object(), tick, i, 64, 0, .7f));
            assertEquals(tick != 0, history.consecutive(0, fish, tick, 0, 64, 0, .7f));
        }
    }

    @Test void onlyAnExposedRiverLandingCanDrift() throws Exception {
        var type = hook();
        for (int i = 0; i < 13; i++) {
            var s = new Scene();
            switch (i) {
                case 0 -> s.paused = true;
                case 1 -> s.frozen = true;
                case 2 -> s.underwater = true;
                case 3 -> s.fog = FogType.WATER;
                case 4 -> s.particles = ParticleStatus.MINIMAL;
                case 5 -> s.enabled = false;
                case 6 -> s.missing = true;
                case 7 -> s.surface = new Cell("dry", 0);
                case 8 -> s.surface = new Cell("ice", 0);
                case 9 -> s.cover = new Cell("water", 8 / 9f);
                case 10 -> s.surface = new Cell("water", 7 / 9f);
                case 11 -> s.current = null;
                case 12 -> s.current = Vec3.ZERO;
            }
            assertEquals(Vec3.ZERO, run(type, s, -16.5, -.5));
            if (i < 6) assertEquals(0, s.checks);
            if (i <= 6) assertEquals(0, s.reads);
            if (i < 11) assertEquals(0, s.queries);
        }
    }

    @Test void twelveMovesFollowCurrentAndStayInTheLandingColumn() throws Exception {
        var type = hook();
        for (double x : new double[]{-16.99, -16.5, -16.01})
            for (double z : new double[]{-.99, -.5, -.01})
                for (int i = 0; i < 8; i++) {
                    var s = new Scene();
                    s.current = new Vec3(Math.cos(i * Math.PI / 4), 0, Math.sin(i * Math.PI / 4)).scale(.14);
                    var drift = run(type, s, x, z);
                    assertTrue(drift.dot(s.current) > 0);
                    assertEquals(0, drift.cross(s.current).length(), 1e-9);
                    assertTrue(drift.length() <= .0400001);
                    if (x == -16.5 && z == -.5) assertEquals(.04, drift.length(), 1e-9);
                    assertEquals(-17, Math.floor(x + 12 * drift.x));
                    assertEquals(-1, Math.floor(z + 12 * drift.z));
                }
    }

    @Test void pairedRingKeepsItsLifetimeExpansionAndWaterline() throws Exception {
        var s = new Scene();
        var drift = run(hook(), s, -16.5, -.5);
        var factory = RippleParticle.provider(ParticleLifecycleTests.SPRITES);
        double y = 63 + 8 / 9f + .01;
        var carried = (RippleParticle) factory.createParticle(null, null, -16.5, y, -.5, drift.x, 0, drift.z,
                net.minecraft.util.RandomSource.create(180));
        var still = (RippleParticle) factory.createParticle(null, null, -16.5, y, -.5, 0, 0, 0,
                net.minecraft.util.RandomSource.create(180));
        assertEquals(12, carried.getLifetime());
        assertEquals(still.getLifetime(), carried.getLifetime());
        for (int i = 1; i <= 13; i++) {
            carried.tick();
            still.tick();
            assertEquals(i <= 12, carried.isAlive());
            assertEquals(still.getQuadSize(1), carried.getQuadSize(1));
            assertEquals(still.getBoundingBox().minY, carried.getBoundingBox().minY);
            assertEquals(Math.min(i, 12) * .04,
                    carried.getBoundingBox().minX - still.getBoundingBox().minX, 1e-9);
        }
    }
}

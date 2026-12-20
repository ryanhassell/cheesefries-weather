package org.realisticworldgen.client;

import net.minecraft.tags.TagKey;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.ClassNode;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RippleSurfaceTests {
    // Run the mixin's check against one column at the negative chunk edge.
    record Cell(int amount) {
        boolean is(TagKey<?> tag) { return amount > 0; }
        float getOwnHeight() { return amount / 9f; }
    }

    static class Column {
        static final TagKey<?> WATER = null;
        int checks, reads, amount = 8, above;
        boolean loaded = true;

        Column getChunkSource() { return this; }
        Column getChunkNow(int x, int z) {
            assertEquals(-2, x);
            assertEquals(-1, z);
            checks++;
            return loaded ? this : null;
        }
        Cell getFluidState(int x, int y, int z) {
            assertTrue(loaded);
            assertEquals(-17, x);
            assertEquals(-1, z);
            assertTrue(y == -10 || y == -9);
            reads++;
            return new Cell(y == -10 ? amount : above);
        }
    }

    private static Method check() throws Exception {
        var node = new ClassNode();
        try (var in = RippleSurfaceTests.class.getResourceAsStream(
                "/org/cheesefries/weather/mixin/RippleSurfaceMixin.class")) {
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG);
        }
        node.methods.removeIf(m -> !m.name.equals("cheesefries$hasSurface"));
        var writer = new ClassWriter(0);
        var column = Type.getInternalName(Column.class);
        node.accept(new ClassRemapper(writer, new SimpleRemapper(Opcodes.ASM9, Map.of(
                node.name, Type.getInternalName(RippleSurfaceTests.class) + "Hooks",
                "net/minecraft/client/multiplayer/ClientLevel", column,
                "net/minecraft/client/multiplayer/ClientChunkCache", column,
                "net/minecraft/world/level/chunk/LevelChunk", column,
                "net/minecraft/tags/FluidTags", column,
                "net/minecraft/world/level/material/FluidState", Type.getInternalName(Cell.class)))));
        var hooks = MethodHandles.lookup().defineHiddenClass(writer.toByteArray(), true).lookupClass();
        var method = hooks.getDeclaredMethod("cheesefries$hasSurface", Column.class,
                double.class, double.class, double.class, int.class);
        method.setAccessible(true);
        return method;
    }

    @Test void stableRainAndSalmonRingsUseTwoLocalReadsEveryFourTicks() throws Exception {
        var check = check();
        for (int amount = 1; amount <= 8; amount++) for (double offset : new double[]{0, .01}) {
            var column = new Column();
            column.amount = amount;
            double y = -10 + amount / 9f + offset;
            for (int age = 0; age < 40; age++)
                assertTrue((boolean) check.invoke(null, column, -16.01, y, -.01, age));
            assertEquals(40, column.checks);
            assertEquals(20, column.reads);
        }
    }

    @Test void lostChunksRetireImmediatelyAndChangedWaterByTheNextProbe() throws Exception {
        var check = check();
        double y = -10 + 8 / 9f;
        var column = new Column();
        column.loaded = false;
        for (int age = 0; age < 4; age++)
            assertFalse((boolean) check.invoke(null, column, -16.01, y, -.01, age));
        assertEquals(0, column.reads);
        column.loaded = true;
        for (int amount : new int[]{0, 7, 8}) {
            column.amount = amount;
            column.above = amount == 8 ? 1 : 0;
            for (int age : new int[]{0, 4, 8})
                assertFalse((boolean) check.invoke(null, column, -16.01, y, -.01, age));
        }
    }
}

package org.cheesefries.weather.mixin;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.realisticworldgen.client.AtmosphereSkyMapping;

import static org.junit.jupiter.api.Assertions.*;

class SkyTravelMixinTests {
    @Test void onlyDistanceCallsHaveNonUnitSpansInThePairedStep() throws Exception {
        var type = AtmosphereSkyMapping.Smoother.class;
        var step = type.getMethod("step", AtmosphereSkyMapping.Input.class, double.class, double.class, int.class);
        var node = new ClassNode();
        try (var bytes = type.getResourceAsStream("AtmosphereSkyMapping$Smoother.class")) {
            new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG);
        }
        var method = node.methods.stream().filter(m -> m.name.equals("step")
                && m.desc.equals(Type.getMethodDescriptor(step))).findFirst().orElseThrow();
        int distances = 0, weights = 0;
        for (var instruction : method.instructions) {
            if (!(instruction instanceof MethodInsnNode call) || !call.name.equals("slew")) continue;
            assertEquals(Type.getInternalName(AtmosphereSkyMapping.class), call.owner);
            assertEquals("(DDD)D", call.desc);
            switch (call.getPrevious().getOpcode()) {
                case Opcodes.DSUB -> distances++;
                case Opcodes.DCONST_1 -> weights++;
                default -> fail("Review new smoothing span");
            }
        }
        assertEquals(4, distances); // visibility, deck, layer, under-deck
        assertEquals(4, weights);   // rain, thunder, tint, under-deck weight
    }

    @Test void arrivingInsideAnotherStormUsesItsDeckWithoutResettingTheSky() throws Exception {
        var mixin = new SkyTravelMixin() {};
        var jump = SkyTravelMixin.class.getDeclaredField("cheesefries$jump");
        jump.setAccessible(true);
        var start = SkyTravelMixin.class.getDeclaredMethod("cheesefries$distance",
                double.class, double.class, double.class);
        start.setAccessible(true);
        for (boolean moved : new boolean[]{false, true}) {
            jump.setBoolean(mixin, moved);
            for (double deck : new double[]{0, .4, 1}) {
                double target = AtmosphereSkyMapping.deckEnd(deck, 256);
                double from = (double) start.invoke(mixin, 20, target, 236);
                double end = AtmosphereSkyMapping.slew(from, target, 236);
                assertEquals(moved ? target : Math.min(target, 20 + 236 * .02), end, 1e-6);
            }
            double rain = (double) start.invoke(mixin, 1, 0, 1);
            assertEquals(.98, AtmosphereSkyMapping.slew(rain, 0, 1), 1e-6);
        }
    }
}

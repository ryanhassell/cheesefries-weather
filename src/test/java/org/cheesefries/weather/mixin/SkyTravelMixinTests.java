package org.cheesefries.weather.mixin;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.realisticworldgen.client.AtmosphereSkyMapping;

import java.util.List;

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

    private static double displayedHaze(AtmosphereSkyMapping.Input input, boolean jumped, double previous,
                                        double next, double base, double cover) throws Exception {
        var mixin = new SkyTravelMixin() {};
        var jump = SkyTravelMixin.class.getDeclaredField("cheesefries$jump");
        var old = SkyTravelMixin.class.getDeclaredField("cheesefries$previousWeight");
        var weight = SkyTravelMixin.class.getDeclaredField("underWeight");
        var update = SkyTravelMixin.class.getDeclaredMethod("cheesefries$haze",
                AtmosphereSkyMapping.Input.class, double.class, double.class, int.class,
                org.spongepowered.asm.mixin.injection.callback.CallbackInfo.class);
        for (var f : new java.lang.reflect.Field[]{jump, old, weight}) f.setAccessible(true);
        update.setAccessible(true);
        jump.setBoolean(mixin, jumped);
        old.setDouble(mixin, previous);
        weight.setDouble(mixin, next);
        update.invoke(mixin, input, base, cover, 0, null);
        return weight.getDouble(mixin);
    }

    @Test void onlyConfirmedClearArrivalsDiscardThePreviousUnderside() throws Exception {
        record Arrival(boolean jumped, boolean ready, double darkness, double lowCover, boolean clear) {}
        for (var arrival : List.of(
                new Arrival(true, true, 0, 0, true),
                new Arrival(true, true, .75, .3, true),
                new Arrival(true, true, .1, 1, true),
                new Arrival(false, true, 0, 0, false),
                new Arrival(true, false, 0, 0, false),
                new Arrival(true, true, .75, 1, false),
                new Arrival(true, true, .75, Double.NaN, false))) {
            var input = new AtmosphereSkyMapping.Input(arrival.ready, arrival.darkness, 0,
                    false, 2048, 0, 0, 0, 84, 256);
            // No mesh yet. A missing underside alone is insufficient to clear a storm.
            double displayed = displayedHaze(input, arrival.jumped, 1, .98, Double.NaN, arrival.lowCover);
            if (arrival.clear) assertEquals(0, displayed);
            else assertTrue(displayed >= .98 && displayed <= 1);
        }
    }

    @Test void aTraceAtTheDestinationCannotCarryThePreviousStormAcrossAJump() throws Exception {
        for (int range : new int[]{32, 256, 512}) {
            var input = new AtmosphereSkyMapping.Input(true, .75, 0, false, 2048, 0, 0, 0, 84, range);
            assertEquals(.02, displayedHaze(input, true, 0, .02, 104, 1), 1e-10);
            for (double cover : new double[]{.499, .501, .7, 1}) {
                for (double gap : new double[]{-1, 0, 20, 259.9, 260, Double.NaN}) {
                    double known = AtmosphereSkyMapping.underDeckWeight(gap, cover, input.skyDarkness());
                    double ceiling = Double.isFinite(gap) ? known
                            : AtmosphereSkyMapping.underDeckWeight(0, cover, input.skyDarkness());
                    double next = AtmosphereSkyMapping.slew(1, known, 1);
                    double flight = displayedHaze(input, false, 1, next, 84 + gap, cover);
                    assertTrue(flight >= .98 && flight <= 1);
                    assertEquals(Math.min(flight, ceiling), displayedHaze(input, true, 1, next, 84 + gap, cover), 1e-10);
                }
            }
        }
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

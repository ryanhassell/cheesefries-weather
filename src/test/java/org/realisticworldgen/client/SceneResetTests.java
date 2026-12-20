package org.realisticworldgen.client;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Synthetic cached surveys. No level, terrain generation or game bootstrap. */
class SceneResetTests {
    static Field field(Object instance, String name) throws Exception {
        var field = instance.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    // Preserve private nest access in an in-memory copy. Bypass the registry-backed Air wrapper
    // for fade, use an absent biome key, and allow an old level identity token for AfterRain.
    static AirEffect emitter(Class<? extends AirEffect> type) throws Exception {
        var node = new ClassNode();
        try (var in = type.getResourceAsStream(type.getSimpleName() + ".class")) {
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG);
        }
        for (var f : node.fields) if (f.name.equals("sampledLevel")) f.desc = "Ljava/lang/Object;";
        for (var method : node.methods) for (var insn : method.instructions.toArray()) {
            if (insn instanceof MethodInsnNode call && call.owner.equals(Type.getInternalName(Air.class))
                    && call.name.equals("fade")) call.owner = Type.getInternalName(AirBudget.class);
            if (insn instanceof FieldInsnNode f && f.name.equals("FYNBOS_BIOME"))
                method.instructions.set(insn, new InsnNode(Opcodes.ACONST_NULL));
            if (insn instanceof FieldInsnNode f && f.owner.equals(node.name) && f.name.equals("sampledLevel"))
                f.desc = "Ljava/lang/Object;";
        }
        if (type == Breath.class || type == WaterAir.class || type == AshFall.class)
            EmitterSpendingTests.wire(node);
        var writer = new ClassWriter(0);
        node.accept(writer);
        var lookup = MethodHandles.privateLookupIn(type, MethodHandles.lookup());
        var copy = lookup.defineHiddenClass(writer.toByteArray(), true, MethodHandles.Lookup.ClassOption.NESTMATE);
        return (AirEffect) copy.lookupClass().getDeclaredConstructor().newInstance();
    }

    @Test void rainMemoryDistinguishesElapsedTimeFromChangingWorlds() throws Exception {
        boolean reset = true;
        for (boolean canopy : new boolean[]{true, false}) {
            var effect = canopy ? emitter(AfterRain.class) : new LivingAir();
            var timer = field(effect, canopy ? "wetUntil" : "dampUntil");
            var owner = field(effect, canopy ? "sampledLevel" : "lastLevel");
            var s = new Air.State();
            s.underwater = true; // Both timers are recorded before any terrain survey.
            s.time = 100_000;
            s.rain = .8f;
            assertEquals(0, effect.want(s));
            long deadline = timer.getLong(effect);
            assertTrue(deadline > s.time);
            s.rain = 0;
            s.time++;
            effect.want(s);
            assertEquals(deadline, timer.getLong(effect));
            owner.set(effect, new Object());
            effect.want(s);
            assertNull(owner.get(effect));
            reset &= timer.getLong(effect) <= s.time;
            System.out.printf("%s remaining on same-clock level change = %d ticks%n",
                    effect.name(), Math.max(0, timer.getLong(effect) - s.time));
            s.rain = 1;
            effect.want(s);
            s.rain = 0;
            s.time = 1;
            effect.want(s);
            assertTrue(timer.getLong(effect) <= s.time, "rollback must clear impossible deadlines");
        }
        EffectProbe.check(reset, "rain and living-air timers carried across levels");
    }

    @Test @Tag("wg-followup") @SuppressWarnings("unchecked")
    void samePositionInANewLevelStartsWithFreshSurveyGates() throws Exception {
        var s = new Air.State();
        var begin = Air.State.class.getDeclaredMethod("beginLevel", Object.class, Object.class);
        var first = new Object();
        begin.invoke(s, null, first);
        s.front = 1;
        s.seaFog = .8;
        field(s, "gate").setInt(s, 12);
        field(s, "livingGate").setInt(s, 4);
        var heat = emitter(HeatAir.class);
        var gas = emitter(GasHaze.class);
        var hot = Class.forName(HeatAir.class.getName() + "$Hot").getDeclaredConstructors()[0];
        var floor = Class.forName(GasHaze.class.getName() + "$Floor").getDeclaredConstructors()[0];
        hot.setAccessible(true);
        floor.setAccessible(true);
        ((List<Object>) field(heat, "hot").get(heat)).add(hot.newInstance(0., 0., 0., true));
        ((List<Object>) field(gas, "floors").get(gas)).add(floor.newInstance(0, 0, 0, 4.));
        field(heat, "gate").setInt(heat, HeatAir.GATE);
        field(gas, "gate").setInt(gas, GasHaze.GATE);
        begin.invoke(s, first, first);
        assertEquals(1, s.front);
        assertTrue(heat.want(s) > 0 && gas.want(s) > 0);
        begin.invoke(s, first, new Object());
        assertEquals(0, s.seaFog);
        assertEquals(0, field(s, "gate").getInt(s));
        assertEquals(0, field(s, "livingGate").getInt(s));
        double heatBid = heat.want(s), gasBid = gas.want(s);
        EffectProbe.check(s.front == 0 && heatBid == 0 && gasBid == 0,
                "Post-portal front %.3f, cached heat bid %.3f, gas bid %.3f".formatted(s.front, heatBid, gasBid));
    }

    @Test void teleportBeyondFireRangeStopsBiddingEvenWithAFullCache() throws Exception {
        var fire = emitter(VeldFire.class);
        var burning = (LongArrayList) field(fire, "burning").get(fire);
        for (int i = 0; i < VeldFire.HELD; i++) burning.add(BlockPos.asLong(i % 12, 0, i / 12));
        var state = new Air.State();
        assertTrue(fire.want(state) > 0);
        state.x = 1000;
        for (int i = 0; i < 100; i++) {
            state.time++;
            assertEquals(0, fire.want(state)); // With no bid the scheduler never calls emit.
        }
        EffectProbe.check(burning.size() < VeldFire.HELD,
                "Fire cache after 100 distant ticks = %d/%d".formatted(burning.size(), VeldFire.HELD));
    }
}

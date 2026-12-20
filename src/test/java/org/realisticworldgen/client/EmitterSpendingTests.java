package org.realisticworldgen.client;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.SceneResetTests.*;

/** Feed a prepared survey into emit(). Count actual calls to Air.draw before renderer culling. */
class EmitterSpendingTests {
    private static final ThreadLocal<List<Vec3>> DRAWS = ThreadLocal.withInitial(ArrayList::new);
    @AfterEach void close() { DRAWS.remove(); }

    // Sight and submergence always succeed. Keep Air.count's actual random rounding.
    static boolean inSight(Air.State s, double x, double y, double z) { return true; }
    static int count(Air.State s, double share) { return AirBudget.count(s.random, share); }
    static void draw(Air.State s, ParticleOptions type, double x, double y, double z, double dx, double dy, double dz) {
        DRAWS.get().add(new Vec3(dx, dy, dz));
    }
    static class Animal {
        Vec3 getLookAngle() { return new Vec3(1, 0, 0); }
        double getX() { return 0; }
        double getZ() { return 0; }
        double getEyeY() { return 1.5; }
        float getBbWidth() { return .6f; }
    }

    static void wire(ClassNode node) {
        String sink = Type.getInternalName(EmitterSpendingTests.class);
        String animal = Type.getInternalName(Animal.class);
        String living = "net/minecraft/world/entity/LivingEntity";
        for (var m : node.methods) for (var insn : m.instructions.toArray()) {
            if (insn instanceof FieldInsnNode f && f.desc.endsWith("/SimpleParticleType;"))
                m.instructions.set(f, new InsnNode(Opcodes.ACONST_NULL));
            if (insn instanceof MethodInsnNode c) {
                if (c.owner.equals(Type.getInternalName(Air.class)) && List.of("inSight", "count", "draw").contains(c.name))
                    c.owner = sink;
                if (c.owner.equals(Type.getInternalName(Air.State.class)) && c.name.equals("inWater")) {
                    c.setOpcode(Opcodes.INVOKESTATIC);
                    c.owner = sink;
                    c.name = "inSight";
                    c.desc = "(" + Type.getDescriptor(Air.State.class) + "DDD)Z";
                }
            }
            if (m.name.equals("emit")) {
                if (insn instanceof TypeInsnNode t && t.desc.equals(living)) t.desc = animal;
                if (insn instanceof MethodInsnNode c && c.owner.equals(living)) c.owner = animal;
                if (insn instanceof FrameNode frame && frame.local != null)
                    java.util.Collections.replaceAll(frame.local, living, animal);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void add(AirEffect e, String name, Object value) throws Exception {
        ((List<Object>) field(e, name).get(e)).add(value);
    }

    private static void spend(AirEffect effect) {
        var air = new Air.State();
        air.random = RandomSource.create(243);
        air.windX = air.wind = 1;
        air.localWeather = true;
        effect.emit(air, 0);
        assertTrue(DRAWS.get().isEmpty());
        for (int tick = 0; tick < 512; tick++) {
            air.time++;
            effect.emit(air, 1);
        }
        double average = DRAWS.get().size() / 512.0;
        System.out.printf("%s mean requests at share 1 = %.3f%n", effect.name(), average);
        EffectProbe.check(average <= 1.15, effect.name() + " mean requests at share 1 = " + average);
        EffectProbe.check(average >= .85, effect.name() + " lost its allocation at share 1");
    }

    @Test void fortySynchronizedBreathsShareOneSlot() throws Exception {
        var breath = emitter(Breath.class);
        for (int i = 0; i < 40; i++) {
            add(breath, "breathing", new Animal());
            add(breath, "force", .08);
        }
        spend(breath);
        assertFalse(DRAWS.get().isEmpty());
        System.out.printf("Breath launch at 20 m/s: %.3f blocks/tick%n", DRAWS.get().getFirst().x);
    }

    @Test void seepBubblesConsumeOneSlotEach() throws Exception {
        var water = emitter(WaterAir.class);
        var spot = Class.forName(WaterAir.class.getName() + "$Spot").getDeclaredConstructors()[0];
        spot.setAccessible(true);
        add(water, "spots", spot.newInstance(1., 0., 0.));
        spend(water);
        assertFalse(DRAWS.get().isEmpty());
    }

    @Test void ashCloudFlickerDoesNotForceFourSegments() throws Exception {
        var ash = emitter(AshFall.class);
        field(ash, "vent").set(ash, new double[]{0, 60, 0});
        field(ash, "flashing").setBoolean(ash, true);
        spend(ash);
        // A precomputed eruption path uses strike(), separate from the dome's flicker().
        DRAWS.get().clear();
        field(ash, "pending").set(ash, new AtmosphereFlashes.Path(new double[9], new double[9], new double[9], 1));
        spend(ash);
    }
}

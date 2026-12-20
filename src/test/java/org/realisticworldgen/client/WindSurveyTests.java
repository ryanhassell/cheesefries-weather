package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.*;

import java.lang.invoke.MethodHandles;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WindSurveyTests {
    // Actual paired want(), with an empty destination survey and the addon's head hook.
    // Preserve survey's original patch clearing and stop before it queries the player.
    private static Class<?> emitter() throws Exception {
        var node = new ClassNode();
        try (var bytes = WindGroundDebris.class.getResourceAsStream("WindGroundDebris.class")) {
            new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG);
        }
        var survey = node.methods.stream().filter(m -> m.name.equals("survey")).findFirst().orElseThrow();
        var clear = survey.instructions.getFirst();
        while (!(clear instanceof MethodInsnNode call && call.name.equals("clear"))) clear = clear.getNext();
        while (clear.getNext() != null) survey.instructions.remove(clear.getNext());
        survey.instructions.add(new InsnNode(Opcodes.RETURN));

        var mixin = new ClassNode();
        String owner = "org/cheesefries/weather/mixin/WindSurveyMixin";
        try (var bytes = WindSurveyTests.class.getResourceAsStream("/" + owner + ".class")) {
            new ClassReader(bytes).accept(new ClassRemapper(mixin,
                    new SimpleRemapper(Opcodes.ASM9, owner, node.name)), ClassReader.SKIP_DEBUG);
        }
        for (var field : mixin.fields) if (field.name.startsWith("cheesefries$")) node.fields.add(field);
        var hook = mixin.methods.stream().filter(m -> m.name.equals("cheesefries$surveyRange")).findFirst().orElseThrow();
        node.methods.add(hook);
        var head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ALOAD, 0));
        head.add(new VarInsnNode(Opcodes.ALOAD, 1));
        head.add(new InsnNode(Opcodes.ACONST_NULL));
        head.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, hook.name, hook.desc, false));
        node.methods.stream().filter(m -> m.name.equals("want")).findFirst().orElseThrow().instructions.insert(head);

        var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return MethodHandles.privateLookupIn(WindGroundDebris.class, MethodHandles.lookup())
                .defineHiddenClass(writer.toByteArray(), true, MethodHandles.Lookup.ClassOption.NESTMATE).lookupClass();
    }

    @SuppressWarnings("unchecked")
    @Test void oldSandPatchesExpireAcrossShelteredTravelButSurviveNearbyPauses() throws Exception {
        var type = emitter();
        var want = type.getDeclaredMethod("want", Air.State.class);
        var patch = Class.forName(WindGroundDebris.class.getName() + "$Patch").getDeclaredConstructors()[0];
        patch.setAccessible(true);
        for (boolean underwater : new boolean[]{false, true}) {
            for (int distance : new int[]{0, 8, 64, 65, 128}) {
                var effect = type.getDeclaredConstructor().newInstance();
                var state = new Air.State();
                state.skyOpen = state.localWeather = true;
                state.windX = 1;
                state.y = 65;
                assertEquals(0., want.invoke(effect, state));
                var patches = (List<Object>) SceneResetTests.field(effect, "patches").get(effect);
                patches.add(patch.newInstance(1, 64, 0, null, WindGroundDebris.Material.SAND, 1.));
                double demand = (double) want.invoke(effect, state);
                assertTrue(demand > 0);
                state.underwater = underwater;
                state.underground = !underwater;
                for (int i = 0; i <= 128; i++) {
                    state.x = Math.min(distance, i);
                    assertEquals(0., want.invoke(effect, state));
                    assertEquals(1, patches.size(), "no terrain survey while sheltered");
                }
                state.underwater = state.underground = false;
                assertEquals(distance > 64 ? 0. : demand, want.invoke(effect, state));
                assertEquals(distance > 64, patches.isEmpty());
            }
        }
    }
}

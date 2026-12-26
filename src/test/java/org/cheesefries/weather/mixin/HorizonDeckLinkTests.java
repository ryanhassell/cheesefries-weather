package org.cheesefries.weather.mixin;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.source.AtmosphereCloudSource;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HorizonDeckLinkTests {
    @Test
    void cloudCallbacksMatchTheInstalledWorldgenSampler() throws ReflectiveOperationException {
        check("fillNear", "localCover", double.class, double.class, double.class, LayerStack.class);
        check("fillFar", "farCover", double.class, LayerStack.class);
        check("blend", "overlap", LayerStack.class, LayerStack.class, double.class, LayerStack.class);
    }

    @Test
    void fallbackIsTheOnlyCumulusLiteralBetweenByteWritesAndFeedsBothUses() throws Exception {
        var handler = HorizonDeckMixin.class.getDeclaredMethod("cheesefries$deckType",
                int.class, double.class, double.class, double.class, LayerStack.class);
        assertEquals(int.class, handler.getReturnType());
        var hook = handler.getAnnotation(ModifyConstant.class);
        assertEquals(1, hook.require());
        assertEquals(1, hook.expect());
        assertEquals(1, hook.allow());
        assertEquals(1, hook.constant().length);
        assertEquals(LayerStack.CUMULUS, hook.constant()[0].intValue());
        var slice = hook.slice()[0];
        assertEquals(0, slice.from().ordinal());
        assertEquals(1, slice.to().ordinal());
        for (var bound : java.util.List.of(slice.from(), slice.to())) {
            assertEquals("FIELD", bound.value());
            assertEquals(Opcodes.PUTFIELD, bound.opcode());
            assertEquals(Type.getDescriptor(LayerStack.class) + "lowType:B", bound.target());
        }

        var owner = sampler();
        var method = owner.methods.stream().filter(m -> (m.name + m.desc).equals(hook.method()[0]))
                .findFirst().orElseThrow();
        var code = Arrays.stream(method.instructions.toArray()).filter(i -> i.getOpcode() >= 0).toList();
        String stack = Type.getInternalName(LayerStack.class);
        var writes = code.stream().filter(i -> i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.PUTFIELD
                && f.owner.equals(stack) && f.name.equals("lowType") && f.desc.equals("B")).toList();
        assertEquals(2, writes.size());
        int deck = code.indexOf(writes.get(1));
        assertEquals(1, code.subList(code.indexOf(writes.get(0)), deck).stream()
                .filter(HorizonDeckLinkTests::cumulus).count());
        var type = (VarInsnNode) code.get(deck - 1);
        assertEquals(Opcodes.ILOAD, type.getOpcode());
        var slew = code.stream().filter(i -> i instanceof MethodInsnNode m && m.owner.equals(owner.name)
                && m.name.equals("slewed") && m.desc.equals("(DDDD)D")).findFirst().orElseThrow();
        var branch = code.subList(deck + 1, code.indexOf(slew));
        assertEquals(1, branch.stream().filter(HorizonDeckLinkTests::cumulus).count());
        int cmp = branch.indexOf(branch.stream().filter(HorizonDeckLinkTests::cumulus).findFirst().orElseThrow());
        assertTrue(branch.get(cmp - 1) instanceof VarInsnNode v && v.getOpcode() == Opcodes.ILOAD && v.var == type.var);
        assertEquals(Opcodes.IF_ICMPNE, branch.get(cmp + 1).getOpcode());
    }

    @Test
    void bothWrappedCacheKeysBindToTheSameLongBeforeBoxing() throws Exception {
        var handler = CloudWindowMixin.class.getDeclaredMethod("cheesefries$nodeKey", long.class);
        assertEquals(long.class, handler.getReturnType());
        var hook = handler.getAnnotation(ModifyArg.class);
        assertEquals(2, hook.require());
        assertEquals(2, hook.expect());
        assertEquals(2, hook.allow());
        assertEquals(0, hook.index());
        assertEquals("INVOKE", hook.at()[0].value());
        assertEquals("Ljava/lang/Long;valueOf(J)Ljava/lang/Long;", hook.at()[0].target());
        var method = sampler().methods.stream().filter(m -> (m.name + m.desc).equals(hook.method()[0]))
                .findFirst().orElseThrow();
        var boxes = Arrays.stream(method.instructions.toArray()).filter(i -> i instanceof MethodInsnNode m
                && m.getOpcode() == Opcodes.INVOKESTATIC && m.owner.equals("java/lang/Long")
                && m.name.equals("valueOf") && m.desc.equals("(J)Ljava/lang/Long;")).toList();
        assertEquals(2, boxes.size());
        var lookup = (VarInsnNode) boxes.get(0).getPrevious();
        var insert = (VarInsnNode) boxes.get(1).getPrevious();
        assertEquals(Opcodes.LLOAD, lookup.getOpcode());
        assertEquals(Opcodes.LLOAD, insert.getOpcode());
        assertEquals(lookup.var, insert.var);
    }

    private static ClassNode sampler() throws Exception {
        // Drop debug metadata even when running against a full release jar.
        var owner = new ClassNode();
        try (var in = AtmosphereCloudSource.class.getResourceAsStream("AtmosphereCloudSource.class")) {
            new ClassReader(in).accept(owner, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return owner;
    }

    private static boolean cumulus(AbstractInsnNode i) {
        return i.getOpcode() == Opcodes.ICONST_0 + LayerStack.CUMULUS;
    }

    private static void check(String name, String handler, Class<?>... parameters) throws ReflectiveOperationException {
        var target = AtmosphereCloudSource.class.getDeclaredMethod(name, parameters);
        var args = Arrays.copyOf(parameters, parameters.length + 1);
        args[parameters.length] = target.getReturnType() == void.class ? CallbackInfo.class : CallbackInfoReturnable.class;
        var callback = HorizonDeckMixin.class.getDeclaredMethod("cheesefries$" + handler, args);
        assertEquals(void.class, callback.getReturnType());
    }
}

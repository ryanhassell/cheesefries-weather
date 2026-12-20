package org.realisticworldgen.client;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

/** Check the compiled hook owners, selectors and INVOKE sites. Does not run a Mixin transformation. */
class EffectHookTests {
    @TestFactory List<DynamicTest> generatorHooksResolveInTheClientJar() {
        return List.of("WeatherFogMixin", "WaterSpeckMixin", "FallingLeavesRiverMixin", "ClientLevelLeafTintMixin",
                "CloudRendererHookMixin", "SurfLevelRendererMixin", "ParticleEngineMixin", "LocalSkyWeatherMixin",
                "LightningThunderMuteMixin", "LocalPrecipitationMixin", "LocalPrecipitationEffectsMixin")
                .stream().map(name -> dynamicTest(name, () -> check(name))).toList();
    }

    private static ClassNode read(String name) throws Exception {
        var node = new ClassNode();
        try (var bytes = EffectHookTests.class.getResourceAsStream("/" + name + ".class")) {
            assertNotNull(bytes, name);
            new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG);
        }
        return node;
    }

    private static Object attribute(AnnotationNode annotation, String name) {
        if (annotation.values == null) return null;
        for (int i = 0; i < annotation.values.size(); i += 2) {
            if (annotation.values.get(i).equals(name)) return annotation.values.get(i + 1);
        }
        return null;
    }

    private static void check(String name) throws Exception {
        String prefix = name.equals("FallingLeavesRiverMixin") ? "realistic_worldgen.river" : "realistic_worldgen";
        try (var in = EffectHookTests.class.getResourceAsStream("/" + prefix + ".mixins.json")) {
            assertNotNull(in);
            var config = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            assertTrue(config.getAsJsonArray("client").asList().stream().anyMatch(v -> name.equals(v.getAsString())));
        }
        var mixin = read("org/realisticworldgen/mixin/" + name);
        var target = mixin.invisibleAnnotations.stream().filter(a -> a.desc.endsWith("/Mixin;")).findFirst().orElseThrow();
        var owner = read(((Type) ((List<?>) attribute(target, "value")).getFirst()).getInternalName());
        int handlers = 0;
        for (var handler : mixin.methods) {
            if (handler.visibleAnnotations == null) continue;
            for (var hook : handler.visibleAnnotations) {
                if (!(attribute(hook, "method") instanceof List<?> selectors)) continue;
                handlers++;
                var raw = attribute(hook, "at");
                var sites = raw instanceof List<?> list ? list : List.of(raw);
                for (var selector : selectors) {
                    var matches = owner.methods.stream().filter(m -> m.name.equals(selector)
                            || (m.name + m.desc).equals(selector)).toList();
                    assertFalse(matches.isEmpty(), owner.name + "." + selector);
                    // A selector by name still resolves if a game method gains an argument,
                    // as setupFog did in 26.4. Check the complete callback for each such hook.
                    if (hook.desc.equals(Type.getDescriptor(Inject.class))) {
                        for (var method : matches) {
                            var arguments = new ArrayList<>(List.of(Type.getArgumentTypes(method.desc)));
                            arguments.add(Type.getType(Type.getReturnType(method.desc).equals(Type.VOID_TYPE)
                                    ? CallbackInfo.class : CallbackInfoReturnable.class));
                            assertEquals(Type.getMethodDescriptor(Type.VOID_TYPE, arguments.toArray(Type[]::new)),
                                    handler.desc, name + "." + handler.name + " for " + owner.name + "." + selector);
                        }
                    }
                    for (var item : sites) {
                        var at = (AnnotationNode) item;
                        if (!"INVOKE".equals(attribute(at, "value"))) continue;
                        var expected = attribute(at, "target");
                        int count = 0;
                        for (var m : matches) for (var insn : m.instructions)
                            if (insn instanceof MethodInsnNode call &&
                                    ("L" + call.owner + ";" + call.name + call.desc).equals(expected)) count++;
                        int ordinal = attribute(at, "ordinal") instanceof Integer n ? Math.max(0, n) : 0;
                        assertTrue(count > ordinal, selector + " missing " + expected + " at ordinal " + ordinal);
                    }
                }
            }
        }
        assertTrue(handlers > 0, name + " has no selectors");
    }
}

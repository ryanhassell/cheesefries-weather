package org.realisticworldgen.client;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

class ParticleAssetsTests {
    static MethodNode method(String owner, String name) throws Exception {
        var node = new ClassNode();
        try (var bytes = ParticleAssetsTests.class.getResourceAsStream(owner + ".class")) {
            assertNotNull(bytes);
            new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG);
        }
        return node.methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
    }

    static Handle provider(String field) throws Exception {
        boolean match = false;
        for (var insn : method("PlanetClient", "onInitializeClient").instructions) {
            if (insn instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETSTATIC)
                match = f.name.equals(field);
            if (match && insn instanceof InvokeDynamicInsnNode indy && indy.bsmArgs[1] instanceof Handle factory)
                return factory;
        }
        throw new AssertionError("No provider for " + field);
    }

    @Test void clientParticleFieldsHaveUniqueDefinitionsAndResolvableTextures() throws Exception {
        // Inspect registration methods without booting the client or initializing game registries.
        // In this preview all particle fields have the same name as their lower-case path.
        var ids = new HashSet<String>();
        var textures = new HashSet<String>();
        for (String hub : List.of("PlanetClient", "RiverLifeClient")) {
            var method = method(hub, hub.equals("PlanetClient") ? "onInitializeClient" : "particles");
            for (var insn : method.instructions) {
                if (!(insn instanceof FieldInsnNode field) || field.getOpcode() != Opcodes.GETSTATIC
                        || !field.desc.endsWith("ParticleType;")) continue;
                String id = field.name.toLowerCase(Locale.ROOT);
                assertTrue(ids.add(id), "duplicate provider field " + id);
                try (var json = getClass().getResourceAsStream("/assets/realistic_worldgen/particles/" + id + ".json")) {
                    assertNotNull(json, id);
                    var reader = new InputStreamReader(json, StandardCharsets.UTF_8);
                    var refs = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("textures");
                    assertFalse(refs.isEmpty(), id);
                    for (var ref : refs) {
                        String[] parts = ref.getAsString().split(":", 2);
                        String path = "/assets/" + parts[0] + "/textures/particle/" + parts[1] + ".png";
                        assertNotNull(getClass().getResource(path), id + " missing " + path);
                        textures.add(path);
                    }
                }
            }
        }
        System.out.printf("%d particle definitions, %d distinct textures%n", ids.size(), textures.size());
        assertTrue(ids.contains("rapid_spray"));
        for (int frame = 0; frame < 4; frame++)
            assertTrue(textures.contains("/assets/realistic_worldgen/textures/particle/rapid_spray_" + frame + ".png"));
        assertTrue(ids.contains("garnet_wash"));
        assertTrue(textures.contains("/assets/realistic_worldgen/textures/particle/garnet_sand_a.png"));
        assertEquals(48, ids.size(), "review changes to the preview effect register");
    }
}

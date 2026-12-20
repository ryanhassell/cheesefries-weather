package org.realisticworldgen.client;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

class ParticleAssetsTests {
    @Test void clientParticleFieldsHaveUniqueDefinitionsAndResolvableTextures() throws Exception {
        // Inspect registration methods without booting the client or initializing game registries.
        // In this preview all particle fields have the same name as their lower-case path.
        var ids = new HashSet<String>();
        var textures = new HashSet<String>();
        for (String hub : List.of("PlanetClient", "RiverLifeClient")) {
            var node = new ClassNode();
            try (var bytes = getClass().getResourceAsStream(hub + ".class")) {
                assertNotNull(bytes);
                new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG);
            }
            var method = node.methods.stream()
                    .filter(m -> m.name.equals(hub.equals("PlanetClient") ? "onInitializeClient" : "particles"))
                    .findFirst().orElseThrow();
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
        assertEquals(46, ids.size(), "review changes to the preview effect register");
    }
}

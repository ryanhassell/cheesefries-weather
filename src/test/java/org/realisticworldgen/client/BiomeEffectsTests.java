package org.realisticworldgen.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.util.ARGB;
import org.cheesefries.weather.WeatherClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.net.JarURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@Tag("integration")
class BiomeEffectsTests {
    private static final String ROOT = "data/realistic_worldgen/worldgen/biome/";
    private static final String PACK = "resourcepacks/animal_spawns/";
    private static final String VISUAL = "minecraft:visual/";
    private static final Map<String, JsonObject> base = new HashMap<>(), variants = new HashMap<>();

    @BeforeAll static void readBiomeJar() throws Exception {
        var anchor = BiomeEffectsTests.class.getResource("/" + ROOT + "salar.json");
        assertNotNull(anchor);
        var connection = (JarURLConnection) anchor.openConnection();
        connection.setUseCaches(false);
        try (var jar = connection.getJarFile()) {
            for (var entry : jar.stream().toList()) {
                String path = entry.getName();
                boolean variant = path.startsWith(PACK);
                String prefix = variant ? PACK + ROOT : ROOT;
                if (!path.startsWith(prefix) || !path.endsWith(".json")) continue;
                var visual = new JsonObject();
                try (var in = new JsonReader(new InputStreamReader(jar.getInputStream(entry), StandardCharsets.UTF_8))) {
                    // Read keys before Gson's tree parser can silently replace a duplicate.
                    in.beginObject();
                    while (in.hasNext()) {
                        String section = in.nextName();
                        if (!section.equals("attributes") && !section.equals("effects")) { in.skipValue(); continue; }
                        in.beginObject();
                        while (in.hasNext()) {
                            String key = in.nextName();
                            if (section.equals("attributes") && !key.startsWith(VISUAL)) { in.skipValue(); continue; }
                            assertFalse(visual.has(key), path + " duplicate " + key);
                            assertNotEquals("water_fog_color", key, path + " obsolete key");
                            visual.add(key, JsonParser.parseReader(in));
                        }
                        in.endObject();
                    }
                    in.endObject();
                }
                (variant ? variants : base).put(path.substring(prefix.length(), path.length() - 5), visual);
            }
        }
    }

    @Test void animalSpawnPackPreservesAllVisuals() {
        // The Biomes jar includes 63 active entries and one old chunk palette key.
        assertEquals(64, base.size());
        assertTrue(base.containsKey("fairy_chimneys"));
        assertEquals(14, variants.size());
        assertTrue(base.keySet().containsAll(variants.keySet()));
        for (String river : List.of("blackwater_river", "clear_river", "meltwater_river", "muddy_river", "tufa_river"))
            assertFalse(base.containsKey(river), river);
        variants.forEach((name, visual) -> assertEquals(base.get(name), visual, name));
    }

    @Test void vanillaIceCavesKeepTheirOwnFogAndWaterTintInClearWeather() throws Exception {
        String path = "data/minecraft/worldgen/biome/ice_caves.json";
        var resources = getClass().getClassLoader().resources(path).toList();
        assertEquals(1, resources.size(), "a mod is shadowing the vanilla Ice Caves definition");
        assertNull(getClass().getResource("/" + PACK + path));
        JsonObject biome;
        try (var reader = new InputStreamReader(resources.getFirst().openStream(), StandardCharsets.UTF_8)) {
            biome = JsonParser.parseReader(reader).getAsJsonObject();
        }
        var weather = new WeatherClient();
        int rgb = Integer.decode(biome.getAsJsonObject("attributes").get(VISUAL + "fog_color").getAsString());
        var fog = new FogData();
        fog.color.set(ARGB.vector3fFromRGB24(rgb), 1);
        fog.environmentalEnd = 1024;
        fog.skyEnd = fog.renderDistanceEnd = 256;
        fog.cloudEnd = 2048;
        var original = FogDensity.Snapshot.of(fog);
        weather.mist(fog, 0, 0, 0, 256, 256);
        assertEquals(original, FogDensity.Snapshot.of(fog));
        int water = Integer.decode(biome.getAsJsonObject("effects").get("water_color").getAsString());
        assertEquals(water, weather.tint(water, weather.foamBand(0, 0, 0)));
    }

    @Test void waterTintAndUnderwaterVisibilityRemainSeparate() {
        base.forEach((name, visual) -> assertTrue(visual.has("water_color"), name));
        for (String name : List.of("tower_karst", "drowned_tower_karst", "tepui_summit", "tepui_wall", "tepui_talus", "salar"))
            assertTrue(base.get(name).has(VISUAL + "water_fog_color"), name);
        Map.of("glacial_flour_lakes", 0.30, "peat_bog", 0.55).forEach((name, factor) -> {
            assertNotNull(base.get(name), name);
            var distance = base.get(name).getAsJsonObject(VISUAL + "water_fog_end_distance");
            assertNotNull(distance, name);
            assertEquals("multiply", distance.get("modifier").getAsString(), name);
            assertEquals(factor, distance.get("argument").getAsDouble(), 1e-6, name);
        });
    }

    @Test void ambientParticlesResolveWithNonzeroProbabilities() {
        var callers = Map.of(
                "minecraft:white_ash", List.of("crater_lake", "volcano", "peat_bog", "gypsum_dunes", "yardangs", "hyperarid_desert"),
                "minecraft:snowflake", List.of("ice_shelf", "glacier", "patterned_ground", "thermokarst"),
                "minecraft:falling_water", List.of("crystal_caves"), "minecraft:falling_dust", List.of("mercury_caves"),
                "realistic_worldgen:fog", List.of("lomas"), "realistic_worldgen:ash", List.of("volcanic_depths"));
        String key = VISUAL + "ambient_particles";
        assertTrue(base.get("salar").getAsJsonArray(key).isEmpty());
        callers.forEach((id, names) -> names.forEach(name -> {
            var list = base.get(name).get(key);
            if (name.equals("volcano") || name.equals("crater_lake")) {
                assertEquals("append", list.getAsJsonObject().get("modifier").getAsString(), name);
                list = list.getAsJsonObject().get("argument");
            }
            assertEquals(1, list.getAsJsonArray().size(), name);
            var item = list.getAsJsonArray().get(0).getAsJsonObject();
            var particle = item.getAsJsonObject("particle");
            assertEquals(id, particle.get("type").getAsString(), name);
            double probability = item.get("probability").getAsDouble();
            assertTrue(probability > 0 && probability <= 1, name);
            if (name.equals("mercury_caves")) assertEquals("minecraft:iron_block", particle.get("block_state").getAsString());
            if (id.startsWith("realistic_worldgen:"))
                assertNotNull(getClass().getResource("/assets/realistic_worldgen/particles/" + id.split(":")[1] + ".json"), name);
        }));
    }
}

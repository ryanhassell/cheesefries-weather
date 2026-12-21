package org.cheesefries.weather;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** The sky pass publishes a sighting. Only the client tick can unlock or save it. */
final class ConstellationJournal {
    private static final Identifier TELESCOPE = Identifier.fromNamespaceAndPath("realistic_worldgen", "telescope");
    private static final int DWELL = 14, NO_FRAME = -2;
    private static final AtomicInteger sighting = new AtomicInteger(NO_FRAME);
    private static final Set<String> known = new HashSet<>();
    private static int target = -1, held, missed, announce;
    private static boolean open, loaded;
    private static Path journal;

    private ConstellationJournal() {}

    static void install() {
        ClientTickEvents.END_CLIENT_TICK.register(ConstellationJournal::tick);
        ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> resetFocus());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            resetFocus();
            loaded = false;
            journal = null;
            known.clear();
        });
        HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR,
                Identifier.fromNamespaceAndPath("cheesefries_weather", "constellation_journal"),
                ConstellationJournal::draw);
    }

    static void observe(int index) {
        sighting.set(index);
    }

    private static void resetFocus() {
        sighting.set(NO_FRAME);
        open = false;
        target = -1;
        held = missed = announce = 0;
    }

    private static boolean viewing(Minecraft mc) {
        var player = mc.player;
        if (player == null || mc.level == null || !player.isScoping() || !player.isAlive()
                || mc.gui.screen() != null || !mc.isWindowActive() || !mc.options.getCameraType().isFirstPerson()
                || mc.level.dimension() != Level.OVERWORLD || mc.level.isRaining()) return false;
        var item = player.getUseItem();
        // A vanilla spyglass in the off hand also leaves the main hand empty.
        return item.isEmpty() ? player.getMainHandItem().isEmpty()
                : TELESCOPE.equals(BuiltInRegistries.ITEM.getKey(item.getItem()));
    }

    private static void tick(Minecraft mc) {
        if (!viewing(mc)) {
            resetFocus();
            return;
        }
        int next = sighting.getAndSet(NO_FRAME);
        // Low frame rates can leave a tick without a new sky pass. Never count stale sightings.
        if (next == NO_FRAME) {
            if (++missed >= 4) resetFocus();
            return;
        }
        missed = 0;
        if (next < 0 || next >= Constellations.ALL.size()) next = -1;
        open = next >= 0 || mc.player.getXRot() < -10 && mc.level.getSkyDarken() >= 7;
        if (next != target) {
            target = next;
            held = announce = 0;
        }
        if (!open) return;
        if (!loaded) load(mc);
        if (announce > 0) announce--;
        if (target < 0 || held >= DWELL) return;
        held++;
        if (held < DWELL) return;
        String id = Constellations.ALL.get(target).id();
        if (known.add(id)) {
            announce = 60;
            save(id);
        }
    }

    private static void load(Minecraft mc) {
        loaded = true;
        try {
            var local = mc.getSingleplayerServer();
            String world;
            if (local != null) {
                world = "local/" + local.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize()
                        + "/" + local.getWorldGenSettings().options().seed();
            } else {
                var server = mc.getCurrentServer();
                if (server == null || server.ip == null || server.ip.isBlank()) return;
                world = "remote/" + server.ip;
            }
            byte[] key = MessageDigest.getInstance("SHA-256").digest(
                    (mc.player.getUUID() + "/" + world).getBytes(StandardCharsets.UTF_8));
            journal = FabricLoader.getInstance().getConfigDir().resolve("cheesefries-weather")
                    .resolve("constellations").resolve(HexFormat.of().formatHex(key) + ".txt");
            if (Files.exists(journal)) {
                var saved = new HashSet<>(Files.readAllLines(journal));
                for (var figure : Constellations.ALL) if (saved.contains(figure.id())) known.add(figure.id());
            }
        } catch (IOException | SecurityException | NoSuchAlgorithmException ignored) {
            journal = null;
        }
    }

    private static void save(String id) {
        if (journal == null) return;
        try {
            Files.createDirectories(journal.getParent());
            Files.writeString(journal, id + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException | SecurityException ignored) {
            journal = null;
        }
    }

    private static void draw(GuiGraphicsExtractor g) {
        if (!open) return;
        Minecraft mc = Minecraft.getInstance();
        if (!viewing(mc)) {
            resetFocus();
            return;
        }
        var window = mc.getWindow();
        int scale = Math.max(1, window.getGuiScale());
        int center = window.getWidth() / (2 * scale), height = window.getHeight() / scale;
        int y = Math.max(height / 2 + 16, Math.min(height * 3 / 4, height - 75));
        var title = target < 0 ? Component.translatable("weather.constellations.seek")
                : held < DWELL ? Component.translatable("weather.constellations.hold")
                : Component.literal(Constellations.ALL.get(target).name());
        var count = Component.translatable(announce > 0 ? (journal == null
                ? "weather.constellations.session" : "weather.constellations.new") : "weather.constellations.count",
                known.size(), Constellations.ALL.size());
        g.text(mc.font, title, center - mc.font.width(title) / 2, y, 0xfff8ebc7, true);
        g.text(mc.font, count, center - mc.font.width(count) / 2, y + 13,
                announce > 0 ? 0xffffd37b : 0xffb6cbdf, true);
        if (target >= 0 && held < DWELL) {
            g.fill(center - 21, y + 10, center + 21, y + 11, 0x80587493);
            g.fill(center - 21, y + 10, center - 21 + 42 * held / DWELL, y + 11, 0xfff8ebc7);
        }
    }
}

package org.cheesefries.weather;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.HitResult;
import org.realisticworldgen.client.AtmosphereView;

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
import java.util.concurrent.atomic.AtomicLong;

/** The sky pass publishes a sighting. Only the client tick can unlock or save it. */
final class ConstellationJournal {
    private static final Identifier TELESCOPE = Identifier.fromNamespaceAndPath("realistic_worldgen", "telescope");
    private static final int DWELL = 14, NO_FRAME = -2;
    private static final AtomicLong sighting = new AtomicLong(NO_FRAME);
    static final MeteorWatch meteors = new MeteorWatch();
    private static StarGuide.Bearing landmark;
    private static Component landmarkTitle;
    private static Component meteor;
    private static int meteorTicks;
    private static final StarGuide guide = new StarGuide();
    private static final String GUIDE = "weather.constellations.guide.";
    private static Component guideName, guideSteps;
    private static StarGuide.Aim lastAim;
    private static boolean spoken;
    private static final Set<String> known = new HashSet<>();
    private static int target = -1, held, missed, announce;
    private static boolean open, loaded, blocked;
    private static int checkIn;
    private static Path journal;

    private ConstellationJournal() {}

    static void install() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(command()));
        ClientTickEvents.END_CLIENT_TICK.register(ConstellationJournal::tick);
        ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> resetWorld());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            resetWorld();
            loaded = false;
            journal = null;
            known.clear();
        });
        HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR,
                Identifier.fromNamespaceAndPath("cheesefries_weather", "constellation_journal"),
                ConstellationJournal::draw);
    }

    static LiteralArgumentBuilder<FabricClientCommandSource> command() {
        return ClientCommands.literal("stargaze")
                .executes(ctx -> request(ctx.getSource(), ""))
                .then(ClientCommands.argument("figure", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            if (!loaded) {
                                var mc = ctx.getSource().getClient();
                                if (mc.player != null && mc.level != null) load(mc);
                            }
                            for (String id : StarGuide.choices(known)) {
                                if (id.startsWith(builder.getRemainingLowerCase())) builder.suggest(id);
                            }
                            return builder.buildFuture();
                        })
                        .executes(ctx -> request(ctx.getSource(), StringArgumentType.getString(ctx, "figure"))));
    }

    private static int request(FabricClientCommandSource source, String id) {
        var mc = source.getClient();
        if (mc.player == null || mc.level == null) return 0;
        if ("off".equalsIgnoreCase(id)) {
            guide.clear();
            source.sendFeedback(Component.translatable(GUIDE + "off"));
            return 1;
        }
        if (!NightSkyRenderer.enabled()) {
            source.sendFeedback(Component.translatable(GUIDE + "disabled"));
            return 0;
        }
        if (!loaded) load(mc);
        if (id.isEmpty()) {
            var ids = StarGuide.choices(known);
            source.sendFeedback(ids.isEmpty() ? Component.translatable(GUIDE + "empty")
                    : Component.translatable(GUIDE + "list", String.join(", ", ids)));
            return 1;
        }
        if (mc.level.dimension() != Level.OVERWORLD || mc.level.isRaining() || mc.level.getSkyDarken() < 7) {
            source.sendFeedback(Component.translatable(GUIDE + "night"));
            return 0;
        }
        int index = guide.select(known, id.toLowerCase(java.util.Locale.ROOT));
        if (index < 0) {
            source.sendFeedback(Component.translatable(GUIDE + "unknown"));
            return 0;
        }
        spoken = false;
        source.sendFeedback(Component.translatable(GUIDE + "ready", Constellations.ALL.get(index).name()));
        return 1;
    }

    // The renderer may publish while the client ticks. Keep focus and angle from the same sky pass.
    static void observe(int index, float angle) {
        sighting.set(StarGuide.frame(index, angle));
    }

    private static void resetWorld() {
        meteors.reset(true);
        guide.clear();
        resetFocus();
    }

    private static void resetFocus() {
        meteors.reset(false);
        meteorTicks = 0;
        sighting.set(NO_FRAME);
        open = false;
        lastAim = null;
        landmark = null;
        target = -1;
        held = missed = announce = checkIn = 0;
        blocked = false;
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
        boolean viewing = viewing(mc);
        int requested = guide.tick(viewing);
        if (!viewing) {
            resetFocus();
            return;
        }
        // Expire in client ticks, even when several ticks share a sky frame.
        if (meteorTicks > 0) meteorTicks--;
        long frame = sighting.getAndSet(NO_FRAME);
        int next = (int) frame;
        // Low frame rates can leave a tick without a new sky pass. Never count stale sightings.
        if (next == NO_FRAME) {
            if (++missed >= 4) resetFocus();
            return;
        }
        missed = 0;
        if (next < 0 || next >= Constellations.ALL.size()) next = -1;
        var aim = requested < 0 ? null : StarGuide.aim(requested, frame, mc.gui.hud.isHidden(),
                mc.player.getYRot(), mc.player.getXRot());
        if (aim != null && !aim.equals(lastAim)) updateGuide(mc, aim);
        lastAim = aim;
        open = aim != null || next >= 0 || Float.isFinite(StarGuide.angle(frame))
                && mc.player.getXRot() < -10 && mc.level.getSkyDarken() >= 7;
        if (next != target) {
            landmark = null;
            target = next;
            held = announce = checkIn = 0;
            blocked = false;
        }
        updateMeteor(mc, open && next < 0 && requested < 0 && Float.isFinite(StarGuide.angle(frame)));
        if (!open) return;
        if (!loaded) load(mc);
        if (announce > 0) announce--;
        if (target < 0) return;
        // Sky passes precede terrain. Check on lock, periodically and again before recording.
        if (--checkIn <= 0 || held == DWELL - 1) {
            var ray = StarGuide.sight(frame);
            blocked = ray == null || !clearLine(mc, ray.x, ray.y, ray.z);
            checkIn = 5;
        }
        if (blocked) {
            landmark = null;
            held = announce = 0;
            open = mc.player.getXRot() < 0 && !mc.gui.hud.isHidden();
            return;
        }
        boolean acquiring = held < DWELL;
        if (acquiring) {
            held++;
            if (held < DWELL) return;
            if (requested == target) guide.clear();
            String id = Constellations.ALL.get(target).id();
            if (known.add(id)) {
                announce = 60;
                save(id);
            }
        }
        if (announce > 0) return;
        var at = mc.gui.hud.isHidden() ? null : StarGuide.landmark(frame, known);
        if (at != null && !at.equals(landmark)) {
            landmarkTitle = Component.translatable(GUIDE + "bearing", Constellations.ALL.get(target).name(),
                    at.direction() + " " + at.azimuth() + "°", at.elevation());
            if (acquiring && requested < 0) mc.getNarrator().saySystemQueued(landmarkTitle);
        }
        landmark = at;
    }

    private static boolean clearLine(Minecraft mc, double x, double y, double z) {
        var from = mc.gameRenderer.mainCamera().position();
        var to = from.add(128 * x, 128 * y, 128 * z);
        return mc.level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL,
                ClipContext.Fluid.ANY, mc.player)).getType() == HitResult.Type.MISS;
    }

    private static void updateMeteor(Minecraft mc, boolean idle) {
        var hit = meteors.poll(mc.level.getGameTime());
        if (!idle || mc.gui.hud.isHidden()) {
            meteorTicks = 0;
            return;
        }
        if (hit == null) return;
        // Check the existing camera sample and a single sight line only on a new crossing.
        var sky = AtmosphereView.player();
        if (!sky.ready()) return;
        var p = sky.camera();
        if (!MeteorWatch.clearSky(p.cloudLow(), p.cloudMid(), p.cloudHigh(),
                p.cloudConvective(), p.fogDensity())) return;
        if (!clearLine(mc, hit.x(), hit.y(), hit.z())) return;
        meteor = Component.translatable(GUIDE + "bearing", Component.translatable("weather.constellations.meteor"),
                hit.direction(), hit.elevation());
        meteorTicks = 40;
        mc.getNarrator().saySystemQueued(meteor);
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

    private static void updateGuide(Minecraft mc, StarGuide.Aim aim) {
        var name = Constellations.ALL.get(aim.index()).name();
        if (aim.elevation() < 0) {
            guideName = Component.literal(name);
            var sky = mc.level.dimensionType();
            var at = MidnightSky.lookup(aim.index(), sky.timelines(), sky.attributes());
            guideSteps = at == null ? Component.translatable(GUIDE + "below")
                    : Component.translatable(GUIDE + "midnight", at.direction(), at.elevation());
        } else {
            guideName = Component.translatable(GUIDE + "bearing", name, aim.direction(), aim.elevation());
            var turn = Component.translatable(GUIDE + (aim.turn() < 0 ? "left" : "right"), Math.abs(aim.turn()));
            var lift = Component.translatable(GUIDE + (aim.lift() < 0 ? "down" : "up"), Math.abs(aim.lift()));
            guideSteps = aim.turn() == 0 ? lift : aim.lift() == 0 ? turn
                    : Component.translatable(GUIDE + "both", turn, lift);
        }
        if (!spoken) {
            mc.getNarrator().saySystemQueued(Component.translatable(GUIDE + "both", guideName, guideSteps));
            spoken = true;
        }
    }

    static int promptTop(int height) {
        int below = Math.max(height / 2 + 16, Math.min(height * 3 / 4, height - 75));
        // Forced Unicode can round the GUI scale up. Keep both lines (13 + 9)
        // above the armour row at height - 49, with two pixels of clearance.
        return below + 22 <= height - 51 ? below : Math.max(2, height / 2 - 16 - 22);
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
        int y = promptTop(height);
        if (lastAim != null) {
            if (mc.gui.hud.isHidden()) return;
            g.text(mc.font, guideName, center - mc.font.width(guideName) / 2, y, 0xfff8ebc7, true);
            g.text(mc.font, guideSteps, center - mc.font.width(guideSteps) / 2, y + 13, 0xffb6cbdf, true);
            return;
        }
        var title = meteorTicks > 0 && !mc.gui.hud.isHidden() ? meteor
                : target < 0 ? Component.translatable("weather.constellations.seek")
                : blocked ? Component.translatable("weather.constellations.blocked")
                : held < DWELL ? Component.translatable("weather.constellations.hold")
                : landmark != null && !mc.gui.hud.isHidden() ? landmarkTitle
                : Component.literal(Constellations.ALL.get(target).name());
        var count = Component.translatable(announce > 0 ? (journal == null
                ? "weather.constellations.session" : "weather.constellations.new") : "weather.constellations.count",
                known.size(), Constellations.ALL.size());
        g.text(mc.font, title, center - mc.font.width(title) / 2, y, 0xfff8ebc7, true);
        g.text(mc.font, count, center - mc.font.width(count) / 2, y + 13,
                announce > 0 ? 0xffffd37b : 0xffb6cbdf, true);
        if (target >= 0 && !blocked && held < DWELL) {
            g.fill(center - 21, y + 10, center + 21, y + 11, 0x80587493);
            g.fill(center - 21, y + 10, center - 21 + 42 * held / DWELL, y + 11, 0xfff8ebc7);
        }
    }
}

package org.realisticworldgen.client;

import it.unimi.dsi.fastutil.ints.Int2ByteMap;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Integration jars only. Exercise the actual Mobs code without loading the game or registering content. */
@Tag("integration")
class MobsEffectTests {
    private static Class<?> client(String name) throws ClassNotFoundException {
        return Class.forName("org.realisticworldgen.client." + name);
    }

    private static AirEffect effect(String name) throws Exception {
        return (AirEffect) client(name).getDeclaredConstructor().newInstance();
    }

    @Test void mobBidsAreBoundedAndEmptySurveysRequestNothing() throws Exception {
        var air = new Air.State();
        for (String name : List.of("OtterThrows", "BearThrows", "MuskOxThrows", "WhaleThrows", "OrcaThrows",
                "BeaverThrows", "RiverOtterThrows", "HeronThrows", "WildBoarThrows", "BaitballChurn")) {
            var effect = effect(name);
            assertTrue(effect.cap() > 0 && effect.cap() <= AirThrows.MOST_PER_TICK, name);
            // Whale and orca searches query ClientLevel directly.
            if (!name.equals("WhaleThrows") && !name.equals("OrcaThrows")) {
                assertEquals(0, effect.want(air), name);
                effect.emit(air, 0);
            }
        }
    }

    @Test void whaleAndOrcaSpoutsKeepTheirHeightAndLimitCrosswind() {
        for (var blow : List.of(AirThrows.HUMPBACK, AirThrows.ORCA)) {
            for (int i = 0; i <= 100; i++) {
                double u = i * .01;
                double[] puff = AirThrows.puff(blow, u, 0, 0, 3, -4);
                double drag = 1 - AirThrows.BLOW_DRAG;
                assertEquals(blow.height() * Math.sqrt(u), puff[1] / drag, 1e-8);
                assertEquals(AirThrows.MOST_LEAN * Math.sqrt(u), Math.hypot(puff[0], puff[2]) / drag, 1e-8);
                assertEquals(0, 4 * puff[0] + 3 * puff[2], 1e-8);
            }
        }
    }

    @Test void otterAndBearEventHistoryHasAnIdleLimit() throws Exception {
        assertAll(() -> checkHistory("OtterThrows", "blows", "work", 64),
                () -> checkHistory("BearThrows", "was", "phase", 96));
    }

    private static Int2ByteMap history(AirEffect effect, String name) throws Exception {
        var field = effect.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (Int2ByteMap) field.get(effect);
    }

    private static void checkHistory(String name, String first, String second, int limit) throws Exception {
        var effect = effect(name);
        var air = new Air.State();
        var a = history(effect, first);
        var b = history(effect, second);
        air.time = 100_000;
        effect.want(air);
        a.put(7, (byte) 1);
        b.put(7, (byte) 80);
        // Mirror WG's level-change notification. Diagnostics for the Mobs owner, no assertion requiring stale IDs.
        Air.State.class.getDeclaredField("levelEpoch").setLong(air, 1);
        air.time++;
        assertEquals(0, effect.want(air));
        System.out.printf("%s level epoch changed, retained ID 7 in %s=%s %s=%s%n",
                name, first, a.containsKey(7), second, b.containsKey(7));
        boolean cleared = !a.containsKey(7) && !b.containsKey(7);
        for (int id = 0; id <= limit; id++) {
            a.put(id, (byte) 1);
            b.put(id, (byte) 80);
        }
        assertEquals(0, effect.want(air));
        assertTrue(a.size() <= limit && b.size() <= limit);
        assertEquals(a.keySet(), b.keySet());
        EffectProbe.check(cleared, name + " retained previous level's event history");
    }

    @Test void baitballRefreshExpiryAndForget() throws Exception {
        var churn = effect("BaitballChurn");
        var type = churn.getClass();
        var ball = Class.forName("org.realisticworldgen.fabric.BaitballPackets$Ball");
        var packet = ball.getDeclaredConstructor(int.class, float.class, float.class, float.class,
                float.class, int.class, float.class).newInstance(7, 40f, 63f, 0f, 2f, 36, 1f);
        var receive = type.getDeclaredMethod("receive", ball, long.class);
        var forget = type.getDeclaredMethod("forget");
        var field = type.getDeclaredField("BALLS");
        field.setAccessible(true);
        var balls = (Map<?, ?>) field.get(null);
        // Calling want with a live ball initializes the game's block registry via Air.fade.
        // Run its removeIf predicate directly, then call want on the expired entry.
        var expires = Arrays.stream(type.getDeclaredMethods())
                .filter(m -> m.isSynthetic() && m.getReturnType() == boolean.class && m.getName().startsWith("lambda$want$"))
                .findFirst().orElseThrow();
        expires.setAccessible(true);
        var air = new Air.State();
        try {
            receive.invoke(null, packet, 99_990L);
            receive.invoke(null, packet, 100_000L);
            assertEquals(1, balls.size());
            var seen = balls.get(7);
            air.time = 100_029;
            assertEquals(false, expires.invoke(null, air, seen));
            air.time = 0;
            boolean expiredOnRollback = (boolean) expires.invoke(null, air, seen);
            air.time = 100_031;
            assertEquals(true, expires.invoke(null, air, seen));
            assertEquals(0, churn.want(air));
            assertTrue(balls.isEmpty());
            receive.invoke(null, packet, air.time);
            assertEquals(1, balls.size());
            EffectProbe.check(expiredOnRollback, "baitball at 100000 should expire on rollback to 0");
        } finally {
            forget.invoke(null);
        }
        assertTrue(balls.isEmpty());
    }

    @Test void movingAnimalsLeaveSpacedTracksThatFadeAndRecycle() {
        boolean reset = true;
        for (var kind : TrackDecals.Kind.values()) {
            int gap = kind == TrackDecals.Kind.J_MARK ? 8 : 10;
            double step = kind == TrackDecals.Kind.J_MARK ? .12 : .5;
            var ring = new TrackDecals.Ring();
            var followers = new TrackDecals.Followers();
            assertFalse(followers.follow(ring, 7, 0, 0, 0, 0, kind, 0, 100_000, step, gap));
            assertFalse(followers.follow(ring, 7, 1, 0, 0, 0, kind, 0, 100_000 + gap - 1, step, gap));
            int born = 100_000 + gap;
            assertFalse(followers.follow(ring, 7, step / 2, 0, 0, 0, kind, 0, born, step, gap));
            assertTrue(followers.follow(ring, 7, step, 0, 0, 0, kind, 0, born, step, gap));
            assertFalse(followers.follow(ring, 7, 1, 0, 0, 0, kind, 0, born, step, gap));
            assertEquals(.5f, TrackDecals.alpha(born, born + TrackDecals.FADE / 2));
            assertEquals(0, ring.alive(born + TrackDecals.FADE));
            int revived = ring.alive(0);
            followers.follow(ring, 7, 1, 0, 0, 0, kind, 0, 0, step, gap);
            boolean resumed = followers.follow(ring, 7, 2, 0, 0, 0, kind, 0, gap, step, gap);
            reset &= revived == 0 && resumed;
            System.out.printf("%s rollback, old marks visible=%d, resumed after %d ticks=%s%n", kind, revived, gap, resumed);
            for (int i = 0; i <= TrackDecals.MAX; i++) ring.add(i, 0, 0, 0, kind, 0, i);
            assertEquals(TrackDecals.MAX, ring.size());
            assertEquals(TrackDecals.MAX, ring.alive(TrackDecals.MAX));
            ring.clear();
            followers.clear();
            assertEquals(0, ring.size());
            assertEquals(0, followers.tracked());
        }
        EffectProbe.check(reset, "old tracks reappeared or blocked new tracks after rollback");
    }

    @Test void anglerfishLureNeverSparksTwiceInAFrameOrOutsideItsRange() throws Exception {
        var glow = Class.forName("org.realisticworldgen.fabric.fauna.Anglerfish$Glow");
        var spark = client("AnglerfishRenderer").getMethod("sparkDue",
                int.class, int.class, float.class, glow, double.class, boolean.class);
        for (var mode : glow.getEnumConstants()) {
            int last = -1, count = 0;
            for (int tick = 0; tick < 400; tick++) {
                assertEquals(false, spark.invoke(null, tick, last, .5f, mode, 256.01, true));
                assertEquals(false, spark.invoke(null, tick, last, .5f, mode, 0, false));
                if ((boolean) spark.invoke(null, tick, last, .5f, mode, 256, true)) {
                    last = tick;
                    count++;
                    assertEquals(false, spark.invoke(null, tick, last, .5f, mode, 256, true));
                }
            }
            assertEquals(List.of("LIT", "BRIGHT").contains(mode.toString()) ? 10 : 0, count);
        }
    }

    @Test void combJellyFlashOverridesNightGlowAndTheDayClearsIt() throws Exception {
        var renderer = client("CombJellyRenderer");
        var type = client("CombJellyRenderState");
        var state = type.getDeclaredConstructor().newInstance();
        var fill = renderer.getMethod("fill", type, float.class, float.class, float.class, long.class);
        var sheet = renderer.getMethod("sheet", type);
        for (long tick = 0; tick < 36; tick++) {
            fill.invoke(null, state, 0f, 0f, .5f, tick);
            assertEquals((int) (tick / 3 % 6), sheet.invoke(null, state));
            fill.invoke(null, state, 0f, .5f, 1f, tick);
            assertEquals(-1, sheet.invoke(null, state));
            fill.invoke(null, state, 0f, 0f, .49f, tick);
            assertEquals(-2, sheet.invoke(null, state));
        }
    }

    @Test void krillCountIsCappedAndCulledAtDistance() throws Exception {
        var members = client("SwarmDraw").getMethod("members", int.class, double.class, int.class);
        assertEquals(0, members.invoke(null, -1, 0, 48));
        assertEquals(30, members.invoke(null, 30, 24 * 24, 48));
        assertEquals(48, members.invoke(null, 60, 24 * 24, 48));
        assertEquals(0, members.invoke(null, 60, 24 * 24 + .01, 48));
    }

    @Test void trackAndEmissiveTexturesHaveVisiblePixelsAndClearBackgrounds() throws Exception {
        for (String path : List.of("track/glisten", "track/j_mark", "krill/krill_swarm_glow",
                "anglerfish/anglerfish_glow_dim", "anglerfish/anglerfish_glow_lit", "anglerfish/anglerfish_glow_bright",
                "smoldered/smoldered_embers", "smoldered/smoldered_baby_embers", "embered/embered_embers",
                "marine_hatchetfish", "comb_jelly/comb_jelly_glow_flash")) assertVisible(path);
        for (int i = 0; i < 6; i++) assertVisible("comb_jelly/comb_jelly_glow_" + i);
    }

    private static void assertVisible(String path) throws Exception {
        try (var bytes = MobsEffectTests.class.getResourceAsStream("/assets/realistic_worldgen/textures/entity/" + path + ".png")) {
            assertNotNull(bytes, path);
            var image = ImageIO.read(bytes);
            assertNotNull(image, path);
            boolean lit = false, clear = false;
            for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
                int argb = image.getRGB(x, y);
                clear |= (argb >>> 24) == 0;
                lit |= (argb >>> 24) != 0 && (argb & 0xffffff) != 0;
            }
            assertTrue(lit && clear, path);
        }
    }
}

package org.cheesefries.weather;

import java.util.List;
import java.util.Set;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StarGuideTests {
    private static final Set<String> JOURNAL = Set.of("orion", "big_dipper", "obsolete");
    private static final long MIDNIGHT = StarGuide.frame(-1, (float) Math.PI);

    @Test void discoveryRequiresAnAboveHorizonRayFromTheFocusedFrame() {
        assertNull(StarGuide.sight(MIDNIGHT));
        assertNull(StarGuide.sight(StarGuide.frame(0, Float.NaN)));
        assertNull(StarGuide.sight(StarGuide.frame(1, (float) Math.PI / 2)));
        for (int i = 0; i < Constellations.ALL.size(); i++) {
            var f = Constellations.ALL.get(i);
            for (int degrees = 90; degrees <= 270; degrees += 5) {
                float angle = (float) Math.toRadians(degrees);
                var centre = new Vector3f(1, 0, 0).rotateZ(f.altitude()).rotateY(-f.yaw());
                var world = new Matrix4f().rotateY(-(float) Math.PI / 2).rotateX(angle).transformDirection(centre);
                var ray = StarGuide.sight(StarGuide.frame(i, angle));
                if (world.y <= 0) {
                    assertNull(ray);
                } else {
                    assertNotNull(ray);
                    assertEquals(world.x, ray.x, 1e-6);
                    assertEquals(world.y, ray.y, 1e-6);
                    assertEquals(world.z, ray.z, 1e-6);
                }
            }
        }
    }

    @Test void namesAndSelectionsAreRestrictedToSavedFigures() {
        var g = new StarGuide();
        assertTrue(StarGuide.choices(Set.of()).isEmpty());
        assertEquals(List.of("orion", "big_dipper"), StarGuide.choices(JOURNAL));
        assertEquals(-1, g.select(JOURNAL, "mask"));
        assertEquals(-1, g.select(JOURNAL, "obsolete"));
        assertEquals(-1, g.select(Set.of(), "orion"));
        assertEquals(-1, g.tick(true));
        assertEquals(1, g.select(JOURNAL, "big_dipper"));
        assertEquals(1, g.tick(true));
    }

    @Test void requestWaitsForScopeAndExpiresOnReleaseResetOrTimeout() {
        var g = new StarGuide();
        g.select(JOURNAL, "orion");
        assertEquals(-1, g.tick(false));
        assertEquals(0, g.tick(true));
        assertEquals(0, g.tick(true));
        assertEquals(-1, g.tick(false));
        assertEquals(-1, g.tick(true));
        g.select(JOURNAL, "orion");
        g.clear();
        assertEquals(-1, g.tick(true));
        g.select(JOURNAL, "orion");
        for (int i = 0; i < StarGuide.LIFETIME; i++) assertEquals(0, g.tick(true));
        assertEquals(-1, g.tick(true));
    }

    @Test void respectTargetDwellMissingFramesBrightnessAndHiddenHud() {
        assertNull(StarGuide.aim(0, MIDNIGHT, true, 0, 0));
        assertNull(StarGuide.aim(0, -2L, false, 0, 0));
        assertNull(StarGuide.aim(0, StarGuide.frame(-1, Float.NaN), false, 0, 0));
        for (int i = 0; i < Constellations.ALL.size(); i++) {
            long frame = StarGuide.frame(i, (float) Math.PI);
            assertEquals(i, (int) frame);
            assertNull(StarGuide.aim(0, frame, false, 0, 0));
        }
    }

    @Test void orionRisesAndMovesWithTheActualStarAngle() {
        var below = StarGuide.aim(0, StarGuide.frame(-1, (float) Math.PI / 2), false, 0, 0);
        assertEquals(-1, below.elevation());
        assertEquals("", below.direction());
        var at = StarGuide.aim(0, MIDNIGHT, false, 0, 0);
        assertEquals("SE", at.direction());
        assertEquals(42, at.elevation());
        assertEquals(-23, at.turn());
        assertEquals(42, at.lift());
        var turned = StarGuide.aim(0, MIDNIGHT, false, 170, -55);
        assertEquals(167, turned.turn());
        assertEquals(-13, turned.lift());
    }

    @Test void midnightHintMatchesTheLiveScopeEvenAfterTheFigureSets() {
        int rising = 0, set = 0;
        for (int i = 0; i < Constellations.ALL.size(); i++) {
            var hint = StarGuide.midnight(i, 180, .5f);
            assertEquals(StarGuide.aim(i, MIDNIGHT, false, 0, 0), hint);
            assertTrue(hint.elevation() > 0);
            for (int angle : new int[]{110, 250}) {
                var live = StarGuide.aim(i, StarGuide.frame(-1, (float) Math.toRadians(angle)), false, 0, 0);
                if (live.elevation() >= 0) continue;
                assertEquals("", live.direction()); // Never present a future bearing as current.
                if (angle < 180) rising++;
                else set++;
            }
        }
        assertTrue(rising > 0 && set > 0);
        assertEquals("SE", StarGuide.midnight(0, 180, .5f).direction());
        assertEquals(42, StarGuide.midnight(0, 180, .5f).elevation());
    }

    @Test void midnightUsesTheSuppliedSkyAndRequiresAnObservableCentre() {
        assertNull(StarGuide.midnight(0, 90, .5f)); // Orion is still below this sky.
        assertNull(StarGuide.midnight(0, 180, .1f));
        assertNull(StarGuide.midnight(0, Float.NaN, .5f));
        assertNull(StarGuide.midnight(0, 180, Float.NaN));
        assertNull(StarGuide.midnight(-1, 180, .5f));
        var shifted = StarGuide.midnight(0, 150, .5f);
        assertNotNull(shifted);
        assertNotEquals(StarGuide.midnight(0, 180, .5f), shifted);
        assertEquals(StarGuide.aim(0, StarGuide.frame(-1, (float) Math.toRadians(150)), false, 0, 0), shifted);
    }

    @Test void telescopePromptClearsSurvivalHudAtSmallUnicodeScales() {
        for (int height = 120; height <= 360; height++) {
            int y = ConstellationJournal.promptTop(height);
            assertTrue(y >= 0 && y + 22 <= height - 51, "HUD at " + height);
            assertTrue(y + 22 <= height / 2 - 16 || y >= height / 2 + 16, "lens at " + height);
        }
        assertEquals(22, ConstellationJournal.promptTop(120)); // 320x240 with forced Unicode
        assertEquals(165, ConstellationJournal.promptTop(240));
        assertEquals(205, ConstellationJournal.promptTop(280));
        assertEquals(270, ConstellationJournal.promptTop(360));
    }

    @Test void landmarkRequiresAnIdentifiedFocusedFigureAndUsableHorizon() {
        float midnight = (float) Math.PI;
        long orion = StarGuide.frame(0, midnight);
        assertNull(StarGuide.landmark(orion, Set.of()));
        assertNull(StarGuide.landmark(StarGuide.frame(2, midnight), JOURNAL));
        assertNull(StarGuide.landmark(MIDNIGHT, JOURNAL));
        assertNull(StarGuide.landmark(-2L, JOURNAL));
        assertNull(StarGuide.landmark(StarGuide.frame(Constellations.ALL.size(), midnight), JOURNAL));
        assertNull(StarGuide.landmark(StarGuide.frame(0, Float.NaN), JOURNAL));
        assertNull(StarGuide.landmark(StarGuide.frame(0, midnight / 2), JOURNAL));
        // The Pickaxe passes directly overhead. A horizontal direction would flip there.
        assertNull(StarGuide.landmark(StarGuide.frame(7, (float) Math.toRadians(119)), Set.of("pickaxe")));
        assertEquals(new StarGuide.Bearing("SE", 157, 42), StarGuide.landmark(orion, JOURNAL));
        assertEquals(new StarGuide.Bearing("NW", 320, 41),
                StarGuide.landmark(StarGuide.frame(6, midnight), Set.of("salmon")));
    }

    @Test void compassTracksRotatingSkyOnBothSidesOfNorth() {
        var all = new java.util.HashSet<String>();
        for (var f : Constellations.ALL) all.add(f.id());
        int north = 0, south = 0, wrap = 0;
        for (int angle = 90; angle <= 270; angle++) {
            float radians = (float) Math.toRadians(angle);
            var sky = new Matrix4f().rotateY((float) -Math.PI / 2).rotateX(radians);
            for (int i = 0; i < Constellations.ALL.size(); i++) {
                var f = Constellations.ALL.get(i);
                var world = new Vector3f(1, 0, 0).rotateZ(f.altitude()).rotateY(-f.yaw());
                sky.transformDirection(world);
                var at = StarGuide.landmark(StarGuide.frame(i, radians), all);
                double height = Math.toDegrees(Math.asin(Math.clamp(world.y, -1f, 1f)));
                if (Math.round(height) <= 0 || Math.round(height) >= 89) {
                    assertNull(at);
                    continue;
                }
                assertNotNull(at);
                assertEquals(height, at.elevation(), .501);
                assertTrue(at.azimuth() >= 0 && at.azimuth() < 360);
                double bearing = Math.toDegrees(Math.atan2(world.x, -world.z));
                assertEquals(0, Math.IEEEremainder(bearing - at.azimuth(), 360), .501);
                if (world.z < 0) north++;
                if (world.z > 0) south++;
                if (at.azimuth() == 359 || at.azimuth() == 0) {
                    assertEquals("N", at.direction());
                    wrap++;
                }
            }
        }
        assertTrue(north > 0 && south > 0 && wrap > 0);
        System.out.printf("Known centres: north=%d south=%d 359/0=%d%n", north, south, wrap);
    }

    @Test void roundedInstructionsReacquireEveryVisibleFigureInTheRenderer() {
        int solved = 0, below = 0;
        for (int angle = 90; angle <= 270; angle++) {
            float radians = (float) Math.toRadians(angle);
            var sky = new Matrix4f().rotateY((float) -Math.PI / 2).rotateX(radians);
            for (int i = 0; i < Constellations.ALL.size(); i++) {
                var f = Constellations.ALL.get(i);
                double r = Math.cos(f.altitude());
                var n = new Vector3f((float) (r * Math.cos(f.yaw())), (float) Math.sin(f.altitude()),
                        (float) (r * Math.sin(f.yaw())));
                var world = sky.transformDirection(n);
                float yaw = angle * 19 - i * 41, pitch = (angle * 7 + i) % 170 - 85;
                var aim = StarGuide.aim(i, StarGuide.frame(-1, radians), false, yaw, pitch);
                if (world.y <= 0) {
                    assertEquals(-1, aim.elevation());
                    below++;
                    continue;
                }
                assertTrue(Math.abs(aim.turn()) <= 180);
                assertEquals(Math.toDegrees(Math.asin(world.y)), aim.elevation(), .501);
                double h = Math.toRadians(yaw + aim.turn()), a = Math.toRadians(aim.lift() - pitch);
                var line = new Vector3f((float) (-Math.sin(h) * Math.cos(a)), (float) Math.sin(a),
                        (float) (Math.cos(h) * Math.cos(a)));
                var view = new Matrix4f().lookAlong(line, new Vector3f(0,1,0)).mul(sky);
                assertEquals(i, NightSky.target(view), f.id() + " at " + angle);
                solved++;
            }
        }
        assertTrue(solved > 1500 && below > 0);
        System.out.println("Reacquired " + solved + " visible centres, hid bearings for " + below + " below horizon.");
    }
}

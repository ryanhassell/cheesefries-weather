package org.cheesefries.weather;

import java.util.HashSet;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ConstellationsTests {
    @Test void distinctConnectedChartsFitTheScope() {
        var ids = new HashSet<String>();
        var names = new HashSet<String>();
        assertEquals(12, Constellations.ALL.size());
        assertEquals(6, Constellations.ALL.stream().filter(Constellations.Figure::real).count());
        for (var figure : Constellations.ALL) {
            assertTrue(figure.id().matches("[a-z_]+") && ids.add(figure.id()));
            assertTrue(!figure.name().isBlank() && names.add(figure.name()));
            var points = figure.points();
            assertTrue(points.length >= 4);
            for (int i = 0; i < points.length; i++) {
                var p = points[i];
                assertEquals(3, p.length);
                assertTrue(p[2] >= .65f && p[2] <= 1);
                assertTrue(Math.hypot(p[0], p[1]) <= 3, figure.id());
                for (int j = 0; j < i; j++) {
                    var q = points[j];
                    assertTrue(Math.hypot(p[0] - q[0], p[1] - q[1]) > .5, figure.id());
                }
            }
            var links = new HashSet<Integer>();
            var reached = new HashSet<Integer>();
            reached.add(0);
            for (var edge : figure.edges()) {
                assertEquals(2, edge.length);
                int a = Math.min(edge[0], edge[1]), b = Math.max(edge[0], edge[1]);
                assertTrue(a >= 0 && a < b && b < points.length, figure.id());
                assertTrue(links.add(a * points.length + b), figure.id());
            }
            for (int pass = 1; pass < points.length; pass++) {
                for (var edge : figure.edges()) {
                    if (reached.contains(edge[0])) reached.add(edge[1]);
                    if (reached.contains(edge[1])) reached.add(edge[0]);
                }
            }
            assertEquals(points.length, reached.size(), figure.id());
        }
    }

    @Test void maskHasTwoClosedSquareEyesAtDifferentHeights() {
        var mask = Constellations.ALL.stream().filter(f -> f.id().equals("mask")).findFirst().orElseThrow();
        assertEquals("The Mask", mask.name());
        assertFalse(mask.real());
        var p = mask.points();
        assertTrue(Math.abs(p[13][1] - p[17][1]) > .25f);
        for (int first : new int[]{13, 17}) {
            float side = Math.abs(p[first][0] - p[first + 1][0]);
            assertTrue(side > .7f);
            for (int corner = 0; corner < 4; corner++) {
                int a = first + corner, b = first + (corner + 1) % 4;
                boolean linked = false;
                for (int[] e : mask.edges()) {
                    if ((e[0] == a && e[1] == b) || (e[0] == b && e[1] == a)) linked = true;
                }
                assertTrue(linked);
                int axis = corner % 2;
                assertEquals(side, Math.abs(p[a][axis] - p[b][axis]), .0001f);
                assertEquals(p[a][1 - axis], p[b][1 - axis]);
            }
        }
    }

    private static Vector3f direction(Constellations.Figure f) {
        double c = Math.cos(f.altitude());
        return new Vector3f((float) (c * Math.cos(f.yaw())), (float) Math.sin(f.altitude()),
                (float) (c * Math.sin(f.yaw())));
    }

    @Test void everyCentreIsIndividuallyTargetableAndClearOfMoon() {
        var figures = Constellations.ALL;
        for (int i = 0; i < figures.size(); i++) {
            var figure = figures.get(i);
            var n = direction(figure);
            assertTrue(n.y < -.3f && n.y > -.9f, figure.id());
            assertTrue(Math.abs(n.z) < .9f, figure.id());
            for (int j = 0; j < i; j++) {
                assertTrue(n.dot(direction(figures.get(j))) < Math.cos(Math.toRadians(20)), figure.id());
            }
            var view = new Matrix4f().lookAlong(n, new Vector3f(0, -1, 0));
            assertEquals(i, NightSky.target(view), figure.id());
            assertEquals(figure.edges().length * 6, NightSky.lineCount(i));
        }
    }

    @Test void severalChartsStayWellAboveTheHorizonThroughoutTheNight() {
        // SkyRenderer.renderSunMoonAndStars rotates Y(-90 degrees) then X(starAngle).
        for (int degrees = 90; degrees <= 270; degrees++) {
            var sky = new Matrix4f().rotateY((float) Math.toRadians(-90)).rotateX((float) Math.toRadians(degrees));
            int visible = 0;
            for (int i = 0; i < Constellations.ALL.size(); i++) {
                var figure = Constellations.ALL.get(i);
                var n = direction(figure);
                var world = sky.transformDirection(n, new Vector3f());
                if (degrees == 90) assertEquals(-n.z, world.y, 1e-6f, figure.id());
                if (world.y <= Math.sin(Math.toRadians(15))) continue;
                visible++;
                var view = new Matrix4f().lookAlong(world, new Vector3f(0, 1, 0)).mul(sky);
                assertEquals(i, NightSky.target(view), figure.id());
            }
            assertTrue(visible >= 4, "sky rotation " + degrees);
            if (degrees == 180) assertEquals(Constellations.ALL.size(), visible);
        }
    }
}

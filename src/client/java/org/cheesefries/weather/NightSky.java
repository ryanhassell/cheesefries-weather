package org.cheesefries.weather;

import java.nio.ByteBuffer;
import java.util.Random;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Stable celestial coordinates. Nothing in the sky mesh depends on the viewer or on frame time. */
final class NightSky {
    static final int STRIDE = 16;
    static final int SEGMENTS = 128, ROWS = 18;
    // Trade a few background flecks for the catalogue and its line ranges, keeping the buffer size.
    private static final Vector3f[] CENTRES = new Vector3f[Constellations.ALL.size()];
    private static final int[] LINES = new int[CENTRES.length + 1];
    private static final int MEMBERS;
    static {
        int members = 0;
        for (int i = 0; i < CENTRES.length; i++) {
            var figure = Constellations.ALL.get(i);
            double yaw = figure.yaw(), alt = figure.altitude();
            CENTRES[i] = new Vector3f((float) (Math.cos(alt) * Math.cos(yaw)), (float) Math.sin(alt),
                    (float) (Math.cos(alt) * Math.sin(yaw)));
            LINES[i + 1] = LINES[i] + 6 * figure.edges().length;
            members += figure.points().length;
        }
        MEMBERS = members;
    }
    private static final int LINKS = LINES[CENTRES.length];
    static final int FIELD = 2100, CLUSTERS = Math.max(0, 920 - MEMBERS - LINKS / 6);
    static final int SKY = (SEGMENTS * ROWS + FIELD + CLUSTERS + MEMBERS) * 6;
    static final int METEOR = 6 + 6;
    static final int BYTES = (SKY + METEOR + LINKS) * STRIDE;
    private static final double TAU = 2 * Math.PI;
    private static final float TILT = 1.02f;

    // Day timeline peaks at 0.5. The second input is Minecraft's 1 - local rain.
    static float light(float stars, float clear) {
        return smooth(2 * stars) * smooth(clear);
    }

    private static float smooth(float t) {
        return t <= 0 ? 0 : t >= 1 ? 1 : t * t * (3 - 2 * t);
    }

    private static long mix(long x) {
        x = (x ^ (x >>> 30)) * 0xbf58476d1ce4e5b9L;
        x = (x ^ (x >>> 27)) * 0x94d049bb133111ebL;
        return x ^ (x >>> 31);
    }

    private static float sample(long seed) {
        return (mix(seed) >>> 40) * 0x1p-24f;
    }

    // One brief event across the entire sky in each jittered 56 second window.
    static final int WINDOW = 1120;
    record Meteor(float yaw, float altitude, float roll, float travel, float intensity) {
        Matrix4f orient(Matrix4f view) {
            return view.rotateY(yaw).rotateX(-altitude).rotateZ(roll).rotateY(travel);
        }
    }

    static Meteor meteor(double tick) {
        long window = (long) Math.floor(tick / WINDOW);
        long seed = window * 0x9e3779b97f4a7c15L + 127;
        double age = tick - window * (double) WINDOW - (224 + (int) (672 * sample(seed)));
        if (age <= 0 || age >= 17) return null;
        float t = (float) age / (11 + (int) (7 * sample(seed + 1)));
        if (t >= 1) return null;
        float roll = -.28f - 1.01f * sample(seed + 2);
        if (seed < 0) roll = (float) -Math.PI - roll;
        return new Meteor((float) TAU * sample(seed + 3), .49f + .81f * sample(seed + 4),
                roll, (t - .5f) * (.32f + .18f * sample(seed + 5)),
                smooth(t * 5) * smooth((1 - t) * 2.6f));
    }

    private static void point(ByteBuffer out, Vector3f v, float r, float g, float b) {
        out.putFloat(v.x).putFloat(v.y).putFloat(v.z)
                .put(channel(r)).put(channel(g)).put(channel(b)).put((byte) 255);
    }

    private static byte channel(float f) {
        return (byte) Math.min(255, Math.round(255 * f));
    }

    private static Vector3f direction(double lon, double lat) {
        double radius = Math.cos(lat);
        return new Vector3f((float) (radius * Math.sin(lon)), (float) Math.sin(lat),
                (float) (radius * Math.cos(lon))).rotateZ(TILT);
    }

    // Periodic interpolated knots give the galactic plane a few broad clouds and a broken dust lane.
    private static float knots(double u, int count, int salt) {
        double x = u * count;
        int i = (int) x;
        float a = sample(salt + i % count), b = sample(salt + (i + 1) % count);
        return a + (b - a) * smooth((float) (x - i));
    }

    private static float lane(double u) {
        return .115f * (knots(u, 17, 101) - .5f);
    }

    private static void band(ByteBuffer out, int column, int row) {
        int x = column % SEGMENTS;
        double u = x / (double) SEGMENTS;
        float lat = (row - ROWS * .5f) * .039f;
        float core = knots(u, 7, 38);
        float width = .105f + .086f * knots(u, 13, 65);
        float offset = lat - lane(u);
        float ridge = (float) Math.exp(-offset * offset / (width * width));
        float gap = smooth(1 - Math.abs(offset) / .063f) * knots(u, 24, 93);
        float mist = ridge * (.40f + .60f * core) * (1 - .84f * gap)
                * (.66f + .34f * sample(813 + x * 32L + row)) * smooth((.35f - Math.abs(lat)) / .13f);
        point(out, direction(u * TAU, lat).mul(100), mist * (.051f + .018f * core), mist * .075f, mist * .117f);
    }

    private static void star(ByteBuffer out, Random random, boolean clustered) {
        double u = random.nextDouble();
        double lat = clustered ? lane(u) + .098 * random.nextGaussian() : Math.asin(random.nextDouble() * 2 - 1);
        Vector3f n = direction(u * TAU, lat);
        float rank = random.nextFloat();
        rank *= rank * rank;
        float size = clustered ? .077f + .046f * rank : .092f + .108f * rank;
        float value = clustered ? .077f + .24f * rank : .139f + .68f * rank;
        // The vanilla moon is half a turn from the star angle, along local -Y.
        // Leave its disc clear across all eight phases and feather the surrounding glare.
        value *= smooth((n.y + .986f) / .020f);
        float warmth = random.nextFloat() * 2 - 1;
        star(out, n, size, value, warmth);
    }

    private static void star(ByteBuffer out, Vector3f n, float size, float value, float warmth) {
        float r = value * (1 + .31f * Math.min(warmth, 0));
        float g = value * (1 - .12f * Math.abs(warmth));
        float b = value * (1 - .36f * Math.max(warmth, 0));
        Vector3f right = new Vector3f(0, 1, 0);
        if (Math.abs(n.y) > .98f) right.set(1, 0, 0);
        right.cross(n).normalize(size);
        Vector3f up = new Vector3f(n).cross(right);
        n = new Vector3f(n).mul(100);
        Vector3f a = new Vector3f(n).sub(right).sub(up);
        Vector3f c = new Vector3f(n).add(right).add(up);
        point(out, a, r, g, b);
        point(out, new Vector3f(n).add(right).sub(up), r, g, b);
        point(out, c, r, g, b);
        point(out, a, r, g, b);
        point(out, c, r, g, b);
        point(out, new Vector3f(n).sub(right).add(up), r, g, b);
    }

    // The view's negative Z row is the sight line expressed in the rotating sky frame.
    private static float alignment(Matrix4f view, int i) {
        Vector3f n = CENTRES[i];
        return -(view.m02() * n.x + view.m12() * n.y + view.m22() * n.z);
    }

    static int target(Matrix4f view) {
        float nearest = .99956f; // 1.7 degrees, well inside the telescope rim
        int index = -1;
        for (int i = 0; i < CENTRES.length; i++) {
            float dot = alignment(view, i);
            if (dot > nearest) {
                nearest = dot;
                index = i;
            }
        }
        return index;
    }

    static float lineLight(Matrix4f view, int index) {
        return smooth((alignment(view, index) - .99956f) / .00038f);
    }

    static int firstLine(int index) { return SKY + METEOR + LINES[index]; }
    static int lineCount(int index) { return LINES[index + 1] - LINES[index]; }

    private static void figures(ByteBuffer out) {
        ByteBuffer lines = out.duplicate().order(out.order());
        lines.position(firstLine(0) * STRIDE);
        for (int i = 0; i < CENTRES.length; i++) {
            var figure = Constellations.ALL.get(i);
            Vector3f n = CENTRES[i];
            Vector3f right = new Vector3f(-(float) Math.sin(figure.yaw()), 0, (float) Math.cos(figure.yaw()));
            Vector3f up = new Vector3f(right).cross(n);
            float[][] points = figure.points();
            Vector3f[] stars = new Vector3f[points.length];
            for (int j = 0; j < points.length; j++) {
                float[] p = points[j];
                Vector3f dir = new Vector3f(n).fma((float) Math.tan(Math.toRadians(p[0])), right)
                        .fma((float) Math.tan(Math.toRadians(p[1])), up).normalize();
                float brightness = p[2] * smooth((dir.y + .986f) / .020f);
                star(out, dir, .04f + .165f * p[2], brightness, sample(1223L * i + j + 43) - .55f);
                stars[j] = dir.mul(100);
            }
            for (int[] edge : figure.edges()) {
                Vector3f a = stars[edge[0]], b = stars[edge[1]];
                Vector3f along = new Vector3f(b).sub(a);
                if (along.lengthSquared() > .25f) along.normalize(.21f);
                else along.mul(.4f);
                Vector3f width = new Vector3f(a).cross(b).normalize(.013f);
                Vector3f start = new Vector3f(a).add(along);
                Vector3f end = new Vector3f(b).sub(along);
                Vector3f left = new Vector3f(start).sub(width);
                Vector3f far = new Vector3f(end).add(width);
                for (var v : new Vector3f[]{left, end.sub(width), far, left, far, start.add(width)}) {
                    point(lines, v, .17f, .27f, .36f);
                }
            }
        }
    }

    static void build(ByteBuffer out) {
        for (int x = 0; x < SEGMENTS; x++) {
            for (int y = 0; y < ROWS; y++) {
                band(out, x, y);
                band(out, x + 1, y);
                band(out, x + 1, y + 1);
                band(out, x, y);
                band(out, x + 1, y + 1);
                band(out, x, y + 1);
            }
        }
        Random random = new Random(0x4c594152L);
        for (int i = 0; i < FIELD + CLUSTERS; i++) star(out, random, i >= FIELD);

        figures(out);

        // Local +Z, flying to the right. The same arc rotation moves the head and tail.
        int[] quad = {0, 1, 2, 0, 2, 3};
        for (int i : quad) {
            float sign = i < 2 ? -1 : 1;
            if (i == 0 || i == 3) point(out, new Vector3f(-11, sign * .055f, 100), 0, 0, 0);
            else point(out, new Vector3f(-.20f, sign * .14f, 100), .52f, .70f, .86f);
        }
        for (int i : quad) {
            point(out, new Vector3f(i == 0 || i == 3 ? -.20f : .24f, i < 2 ? -.21f : .21f, 100), 1, .99f, .91f);
        }
        out.position(BYTES); // line vertices were filled through the duplicate view
    }

    private NightSky() {}
}

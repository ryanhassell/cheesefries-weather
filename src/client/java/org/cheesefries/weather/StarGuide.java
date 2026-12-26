package org.cheesefries.weather;

import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Set;

/** One client request, scoped to the current journal. All angles except the renderer's starAngle are degrees. */
final class StarGuide {
    static final int LIFETIME = 60 * 20;
    private static final String[] POINTS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
    private int index = -1, remaining;
    private boolean used;

    static List<String> choices(Set<String> known) {
        return Constellations.ALL.stream().map(Constellations.Figure::id).filter(known::contains).toList();
    }

    int select(Set<String> known, String id) {
        clear();
        if (known.contains(id)) {
            for (int i = 0; i < Constellations.ALL.size(); i++) {
                if (Constellations.ALL.get(i).id().equals(id)) {
                    index = i;
                    remaining = LIFETIME;
                    break;
                }
            }
        }
        return index;
    }

    void clear() {
        index = -1;
        remaining = 0;
        used = false;
    }

    int tick(boolean viewing) {
        if (index < 0) return -1;
        if (remaining-- <= 0 || (used && !viewing)) clear();
        if (!viewing) return -1;
        used = index >= 0;
        return index;
    }

    record Aim(int index, int turn, int lift, int elevation, String direction) {}

    static long frame(int index, float angle) {
        return ((long) Float.floatToRawIntBits(angle) << 32) | (index & 0xffffffffL);
    }

    static Aim aim(int index, long frame, boolean hidden, float yaw, float pitch) {
        // Only an unfocused, dark telescope frame can borrow the journal's two lines.
        if (hidden || (int) frame != -1) return null;
        return project(index, angle(frame), yaw, pitch);
    }

    record Bearing(String direction, int azimuth, int elevation) {}

    // A centred, learned figure is a landmark. Measure its azimuth clockwise from
    // world north (Minecraft yaw -180), independent of player yaw and latitude.
    static Bearing landmark(long frame, Set<String> known) {
        int index = (int) frame;
        if (index < 0 || index >= Constellations.ALL.size()
                || !known.contains(Constellations.ALL.get(index).id())) return null;
        var at = project(index, angle(frame), -180, 0);
        // A centre at the horizon or nearly overhead within the telescope lock cone
        // cannot give a reliable direction to follow on the ground.
        if (at == null || at.elevation() <= 0 || at.elevation() >= 89) return null;
        return new Bearing(at.direction(), Math.floorMod(at.turn(), 360), at.elevation());
    }

    static float angle(long frame) {
        return Float.intBitsToFloat((int) (frame >>> 32));
    }

    // A clear-sky reference for a known figure, never a forecast of local weather.
    static Aim midnight(int index, float degrees, float stars) {
        if (!Float.isFinite(stars) || NightSky.light(stars, 1) < .25f) return null;
        var at = project(index, (float) Math.toRadians(degrees), 0, 0);
        return at != null && at.elevation() > 0 ? at : null;
    }

    // Use the rendered centre, not the rounded journal bearing or the edge of the lock cone.
    static Vec3 sight(long frame) {
        var ray = direction((int) frame, angle(frame));
        return ray != null && ray.y > 0 ? ray : null;
    }

    private static Vec3 direction(int index, float starAngle) {
        if (index < 0 || index >= Constellations.ALL.size() || !Float.isFinite(starAngle)) return null;
        var f = Constellations.ALL.get(index);
        // Exact SkyRenderer order: Y(-90 degrees) * X(starAngle), before applying the camera.
        double r = Math.cos(f.altitude()), x = r * Math.cos(f.yaw()), y = Math.sin(f.altitude()), z = r * Math.sin(f.yaw());
        double s = Math.sin(starAngle), c = Math.cos(starAngle);
        return new Vec3(-(y * s + z * c), y * c - z * s, x);
    }

    private static Aim project(int index, float starAngle, float yaw, float pitch) {
        var ray = direction(index, starAngle);
        if (ray == null || !Float.isFinite(yaw) || !Float.isFinite(pitch)) return null;
        double altitude = Math.toDegrees(Math.asin(Math.clamp(ray.y, -1, 1)));
        if (altitude <= 0) return new Aim(index, 0, 0, -1, "");
        // Minecraft yaw is zero looking south, positive to the right. Pitch increases downward.
        double heading = Math.toDegrees(Math.atan2(-ray.x, ray.z));
        double delta = Math.IEEEremainder(heading - yaw, 360);
        return new Aim(index, (int) Math.round(delta), (int) Math.round(altitude + pitch),
                (int) Math.round(altitude), compass(heading));
    }

    static String compass(double heading) {
        return POINTS[(int) Math.floor((heading + 202.5) / 45) % 8];
    }
}

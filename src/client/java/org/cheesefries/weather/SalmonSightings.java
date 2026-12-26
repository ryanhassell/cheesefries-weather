package org.cheesefries.weather;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;

import java.lang.ref.WeakReference;

/** A numeric entity ID can survive a gap in the survey or be reused by a different fish. */
public final class SalmonSightings {
    // Air surveys at most 40 entities. Keep room for two disjoint surveys without retaining a level.
    private final Int2ObjectLinkedOpenHashMap<Last> recent = new Int2ObjectLinkedOpenHashMap<>();

    private static final class Last extends WeakReference<Object> {
        long time;
        double x, y, z;
        float width;

        Last(Object fish) { super(fish); }
    }

    public boolean consecutive(int id, Object fish, long time, double x, double y, double z, float width) {
        Last last = recent.getAndMoveToFirst(id);
        boolean continuous = false;
        if (last == null || last.get() != fish) {
            last = new Last(fish);
            recent.putAndMoveToFirst(id, last);
            if (recent.size() > 80) recent.removeLast();
        } else {
            double dx = x - last.x, dy = y - last.y, dz = z - last.z;
            // A falls launch is under one block/tick. Allow interpolation, reject hard snaps
            // and variant resizes that can change water contact without a leap.
            continuous = time == last.time + 1 && width == last.width && dx*dx + dy*dy + dz*dz <= 4;
        }
        last.time = time;
        last.x = x;
        last.y = y;
        last.z = z;
        last.width = width;
        return continuous;
    }
}

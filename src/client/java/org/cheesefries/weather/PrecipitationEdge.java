package org.cheesefries.weather;

import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Camera-relative limits of the square precipitation grid in 26.3. */
public final class PrecipitationEdge {
    private PrecipitationEdge() {}

    public static void omitCenter(List<ColumnInstance> columns, Vec3 camera) {
        // The direction table divides by zero at (0, 0). Omit that invisible
        // quad before the renderer counts vertices and computes draw offsets.
        int x = (int) Math.floor(camera.x), z = (int) Math.floor(camera.z);
        for (int i = 0; i < columns.size(); i++) {
            ColumnInstance column = columns.get(i);
            if (column.x() == x && column.z() == z) {
                columns.remove(i);
                return;
            }
        }
    }

    public static float alpha(float original, ColumnInstance column, Vec3 camera, int radius) {
        double x = Math.abs(column.x() + .5 - camera.x);
        double z = Math.abs(column.z() + .5 - camera.z);
        double distance = Math.max(x, z);
        if (distance < 1) return original * smooth((distance - .5) * 2);
        if (distance <= radius - .5) return original;
        // Opposite rows trade opacity over one block. Weight each axis
        // independently so diagonal movement also fades the corners.
        return original * smooth(radius + .5 - x) * smooth(radius + .5 - z);
    }

    private static float smooth(double t) {
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        return (float) (t * t * (3 - 2 * t));
    }
}

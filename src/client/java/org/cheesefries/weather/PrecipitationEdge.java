package org.cheesefries.weather;

import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Camera-relative limits of the square precipitation grid in 26.3. */
public final class PrecipitationEdge {
    private float widthX, widthZ;

    public float widthX() { return widthX; }
    public float widthZ() { return widthZ; }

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

    /** Prepare the unit width tangent and opacity once per column, before the renderer writes its vertices. */
    public float prepare(float original, ColumnInstance column, Vec3 camera, int radius) {
        double x = column.x() + .5 - camera.x;
        double z = column.z() + .5 - camera.z;
        double length = Math.sqrt(x * x + z * z);
        widthX = length > 0 ? (float) (-z / length) : 0;
        widthZ = length > 0 ? (float) (x / length) : 0;
        return alpha(original, Math.abs(x), Math.abs(z), radius);
    }

    private static float alpha(float original, double x, double z, int radius) {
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

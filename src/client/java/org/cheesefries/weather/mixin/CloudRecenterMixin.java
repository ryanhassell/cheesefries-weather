package org.cheesefries.weather.mixin;

import org.realisticworldgen.client.AtmosphereView;
import org.realisticworldgen.planet.PlanetConfig.Topology;
import org.realisticworldgen.planet.atmosphere.WeatherFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "org.realisticworldgen.client.AtmosphereCloudFeed")
abstract class CloudRecenterMixin {
    @Shadow public abstract double tick();

    // WG caches this rectangle once per tick/window. Its sampler interpolates
    // A to B, but the detail boundary otherwise jumps to B at zero weight.
    @Inject(method = "nearExtent", at = @At("RETURN"))
    private void cheesefries$recenter(double[] bounds, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ()) return;
        var now = AtmosphereView.player();
        if (!now.ready() || now.holding()) return;
        var a = now.frameA();
        var b = now.frameB();
        if (a == null || b == null || a == b || a.sourceId() != now.sourceId()
                || b.sourceId() != now.sourceId() || b.tick() <= a.tick()
                || a.originX() == b.originX() && a.originZ() == b.originZ()) return;
        double alpha = (tick() - a.tick()) / (b.tick() - a.tick());
        cheesefries$align(bounds, a, b, alpha);
    }

    @Unique
    private static void cheesefries$align(double[] bounds, WeatherFrame a, WeatherFrame b, double alpha) {
        double width = b.cellWidth();
        if (!(alpha >= 0 && alpha < 1 && width > 0) || a.cellWidth() != width
                || a.topology() != b.topology() || a.cellsX() != b.cellsX() || a.cellsZ() != b.cellsZ()
                || a.globalCellsX() != b.globalCellsX() || a.globalCellsZ() != b.globalCellsZ()) return;
        // A replacement can arrive between publication and capture. Only shift
        // the matching rectangle, never an unrelated destination's new window.
        double x = b.blockX(b.originX()), z = b.blockZ(b.originZ());
        if (bounds[0] != x - width / 2 || bounds[1] != z - width / 2 || bounds[4] != width) return;
        double dx = a.blockX(a.originX()) - x, dz = a.blockZ(a.originZ()) - z;
        if (b.topology() == Topology.WRAPPED) {
            dx = Math.IEEEremainder(dx, width * b.globalCellsX());
            dz = Math.IEEEremainder(dz, width * b.globalCellsZ());
        }
        // No common bilinear support on a long teleport. Use the new site immediately.
        if (!(Math.abs(dx) < (b.cellsX() - 1) * width && Math.abs(dz) < (b.cellsZ() - 1) * width)) return;
        dx *= 1 - alpha;
        dz *= 1 - alpha;
        bounds[0] += dx;
        bounds[2] += dx;
        bounds[1] += dz;
        bounds[3] += dz;
    }
}

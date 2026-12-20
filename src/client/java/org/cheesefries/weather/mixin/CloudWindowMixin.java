package org.cheesefries.weather.mixin;

import org.realisticworldgen.client.clouds.source.AtmosphereCloudSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Choose cloud detail in the same wrapped copy as the received weather window. */
@Mixin(AtmosphereCloudSource.class)
abstract class CloudWindowMixin {
    @Shadow private boolean cacheWrapped;
    @Shadow @Final private double[] wrapBuf;
    @Shadow @Final private double[] ext;

    // Only the distance to the window changes. Both samplers and the wind
    // lattice still receive the original world coordinates.
    @ModifyVariable(method = "nearWeight(DD)D", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double cheesefries$windowX(double x) {
        return cacheWrapped ? cheesefries$nearest(x, ext[0], ext[2], wrapBuf[0]) : x;
    }

    @ModifyVariable(method = "nearWeight(DD)D", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private double cheesefries$windowZ(double z) {
        return cacheWrapped ? cheesefries$nearest(z, ext[1], ext[3], wrapBuf[1]) : z;
    }

    @Unique
    private static double cheesefries$nearest(double coordinate, double start, double end, double period) {
        double delta = coordinate - (start + end) * .5;
        if (!(period > 0) || Math.abs(delta) <= period * .5) return coordinate;
        return coordinate - Math.rint(delta / period) * period;
    }
}

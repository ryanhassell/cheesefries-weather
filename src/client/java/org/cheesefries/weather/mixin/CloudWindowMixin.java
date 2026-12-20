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

    // A growing or clearing cumulus must keep its history across a wrap. Change
    // only the packed map key after the two long node indices, leaving the
    // coordinates used for sampling, drift and the exact-node fast path intact.
    @ModifyVariable(method = "node", at = @At("STORE"), ordinal = 2, require = 1, allow = 1)
    private long cheesefries$nodeKey(long key) {
        if (!cacheWrapped) return key;
        int x = cheesefries$nodeIndex((int) (key >> 32), wrapBuf[0]);
        int z = cheesefries$nodeIndex((int) key, wrapBuf[1]);
        return ((long) x << 32) | (z & 0xffff_ffffL);
    }

    @Unique
    private static int cheesefries$nodeIndex(int index, double period) {
        double count = period / AtmosphereCloudSource.LATTICE;
        int n = (int) count;
        // Custom map widths can end partway through a cell. Never merge distinct nodes.
        if (n <= 0 || n != count) return index;
        return (n & (n - 1)) == 0 ? index & (n - 1) : Math.floorMod(index, n);
    }

    @Unique
    private static double cheesefries$nearest(double coordinate, double start, double end, double period) {
        double delta = coordinate - (start + end) * .5;
        if (!(period > 0) || Math.abs(delta) <= period * .5) return coordinate;
        return coordinate - Math.rint(delta / period) * period;
    }
}

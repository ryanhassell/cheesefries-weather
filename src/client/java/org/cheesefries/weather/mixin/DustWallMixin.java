package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.core.particles.ParticleOptions;
import org.cheesefries.weather.DustWallExposure;
import org.cheesefries.weather.LeafSurface;
import org.realisticworldgen.client.Air;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(targets = "org.realisticworldgen.client.WindAir")
abstract class DustWallMixin {
    // Scale only the sample shared by fog and roar. The moving front retains
    // its original strength for re-entry, and local event packets stay independent.
    @ModifyArg(method = "want", index = 7, at = @At(value = "INVOKE",
            target = "Lorg/realisticworldgen/client/SandLook$Wall;<init>(DDDDDDDDFFF)V"))
    private double cheesefries$wallStrength(double prevX, double prevZ, double x, double z,
                                            double dx, double dz, double ground, double strength,
                                            float r, float g, float b, @Local(argsOnly = true) Air.State state) {
        return DustWallExposure.at(state, x, z, dx, dz, ground, strength);
    }

    @Shadow private boolean snowAt(Air.State state, int x, int y, int z) { throw new AssertionError(); }

    // The helix can lean several columns away from its snowy centre. GroundParticle
    // takes its colour from the actual release column, including after a thaw.
    @WrapWithCondition(method = "spin", at = @At(value = "INVOKE",
            target = "Lorg/realisticworldgen/client/Air;draw(Lorg/realisticworldgen/client/Air$State;"
                    + "Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"), require = 1, allow = 1)
    private boolean cheesefries$swirl(Air.State state, ParticleOptions type, double x, double y, double z,
                                      double vx, double vy, double vz) {
        if (!LeafSurface.loaded(state.level, x, z)) return false;
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int top = state.top(bx, bz);
        return DustWallExposure.reachesSnow(y, top) && snowAt(state, bx, top, bz);
    }
}

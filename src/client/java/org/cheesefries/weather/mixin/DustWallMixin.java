package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import org.cheesefries.weather.DustWallExposure;
import org.realisticworldgen.client.Air;
import org.spongepowered.asm.mixin.Mixin;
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
}

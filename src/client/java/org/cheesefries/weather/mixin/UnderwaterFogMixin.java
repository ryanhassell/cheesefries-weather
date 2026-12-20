package org.cheesefries.weather.mixin;

import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.world.level.material.FogType;
import org.realisticworldgen.client.AirSky;
import org.realisticworldgen.client.AirWater;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AirSky.class)
abstract class UnderwaterFogMixin {
    @Shadow private static double murk;

    // This call is inside the immersed-water branch, after AirWater.start but before
    // the unscaled incoming horizon is overwritten. A negative start is behind the eye.
    @Inject(method = "applyUnscaled", at = @At(value = "INVOKE",
            target = "Lorg/realisticworldgen/client/AirWater;end(FD)F"))
    private static void cheesefries$waterStart(FogData fog, FogType medium, CallbackInfo ci) {
        float far = fog.environmentalEnd;
        if (medium != FogType.WATER || !(fog.environmentalStart < 0) || !Float.isFinite(far)) return;
        float end = AirWater.end(far, murk);
        if (end > 0 && end < far) fog.environmentalStart *= end / far;
    }
}

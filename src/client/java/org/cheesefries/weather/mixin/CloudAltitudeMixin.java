package org.cheesefries.weather.mixin;

import org.cheesefries.weather.CloudAltitude;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.source.AtmosphereCloudSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AtmosphereCloudSource.class)
abstract class CloudAltitudeMixin implements CloudAltitude.Raised {
    // One transform after near/far blending, shared by all styles and shadow sampling.
    @Inject(method = "layers", at = @At("TAIL"), require = 1, allow = 1)
    private void cheesefries$altitude(double x, double z, double ground, LayerStack stack, CallbackInfo ci) {
        CloudAltitude.raise(stack, ground);
    }
}

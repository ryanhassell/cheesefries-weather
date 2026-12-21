package org.cheesefries.weather.mixin;

import org.cheesefries.weather.CloudAltitude;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.source.AtmosphereCloudSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AtmosphereCloudSource.class)
abstract class CloudAltitudeMixin implements CloudAltitude.Raised {
    // Both layers and the unknown-ground layersAndRain fast path finish here. Apply the
    // display transform once after blending, including the fallback rain return.
    @Inject(method = "readColumn", at = @At("RETURN"), require = 1)
    private void cheesefries$altitude(double x, double z, double ground, LayerStack stack, boolean includeRain,
                                      CallbackInfoReturnable<Float> ci) {
        CloudAltitude.raise(stack, ground);
    }
}

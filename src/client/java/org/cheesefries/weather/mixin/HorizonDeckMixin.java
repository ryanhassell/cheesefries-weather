package org.cheesefries.weather.mixin;

import org.cheesefries.weather.CloudHorizon;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.source.AtmosphereCloudSource;
import org.realisticworldgen.planet.atmosphere.WeatherSample;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AtmosphereCloudSource.class)
abstract class HorizonDeckMixin {
    @Shadow @Final private WeatherSample sample;
    @Shadow private Object cacheWindow;

    @ModifyVariable(method = "fillNear", at = @At("STORE"), ordinal = 0, require = 1, allow = 1)
    private byte cheesefries$deckType(byte type, double x, double z, double groundY, LayerStack out) {
        return CloudHorizon.fallback(type, sample, cacheWindow, x, z);
    }

    @Inject(method = "blend", at = @At("TAIL"))
    private static void cheesefries$overlap(LayerStack near, LayerStack far, double t, LayerStack out, CallbackInfo ci) {
        CloudHorizon.overlap(near, far, t, out);
    }
}

package org.cheesefries.weather.mixin;

import org.cheesefries.weather.CloudHorizon;
import org.cheesefries.weather.CloudLook;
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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AtmosphereCloudSource.class)
abstract class HorizonDeckMixin {
    @Shadow @Final private WeatherSample sample;
    @Shadow private Object cacheWindow;
    @Shadow @Final private double[] far;

    @Inject(method = "fillNear", at = @At("TAIL"))
    private void cheesefries$localCover(double x, double z, double groundY, LayerStack out, CallbackInfoReturnable<Boolean> ci) {
        CloudLook.distribute(out, CloudLook.wet(sample.rainIntensity, sample.snowIntensity));
    }

    @Inject(method = "fillFar", at = @At("TAIL"))
    private void cheesefries$farCover(double groundY, LayerStack out, CallbackInfo ci) {
        CloudLook.distribute(out, CloudLook.distantWet(far[3]));
    }

    @ModifyVariable(method = "fillNear", at = @At("STORE"), ordinal = 0, require = 1, allow = 1)
    private byte cheesefries$deckType(byte type, double x, double z, double groundY, LayerStack out) {
        return CloudHorizon.fallback(type, sample, cacheWindow, x, z);
    }

    @Inject(method = "blend", at = @At("TAIL"))
    private static void cheesefries$overlap(LayerStack near, LayerStack far, double t, LayerStack out, CallbackInfo ci) {
        CloudHorizon.overlap(near, far, t, out);
    }
}

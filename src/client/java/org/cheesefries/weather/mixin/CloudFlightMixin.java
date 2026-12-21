package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import org.cheesefries.weather.CloudFlightHaze;
import org.cheesefries.weather.CloudFlightLight;
import org.cheesefries.weather.OrdinaryFog;
import org.realisticworldgen.client.AtmosphereFacade;
import org.realisticworldgen.client.AtmosphereSky;
import org.realisticworldgen.client.AtmosphereView;
import org.realisticworldgen.client.FogDensityOption;
import org.realisticworldgen.client.clouds.CloudStyleRouter;
import org.realisticworldgen.client.clouds.gpu.CloudFrameValues;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CloudStyleRouter.class)
abstract class CloudFlightMixin {
    @Unique private static final CloudFlightLight cheesefries$light = new CloudFlightLight();
    @Unique private static final CloudFlightHaze cheesefries$flight = new CloudFlightHaze();

    @Inject(method = "clearFrame", at = @At("HEAD"))
    private static void cheesefries$clearFlight(CallbackInfo ci) {
        cheesefries$flight.clear();
        cheesefries$light.clear();
    }

    // Adjust the shared input to the cloud palettes only. The sampled
    // darkness, vanilla rain, weather timeline and solar clock stay live.
    @ModifyExpressionValue(method = "frameValues(Lorg/realisticworldgen/client/clouds/CloudStyleRouter$Frame;)"
            + "Lorg/realisticworldgen/client/clouds/gpu/CloudFrameValues;", at = @At(value = "INVOKE",
            target = "Lorg/realisticworldgen/client/AtmosphereFacade;cloudDarkness(DD)F"), require = 1, allow = 1)
    private static float cheesefries$flightLight(float darkness) {
        var eye = Minecraft.getInstance().player;
        var now = AtmosphereView.player();
        return cheesefries$light.palette(darkness, now, eye.getX(), eye.getEyeY(), eye.getZ());
    }

    // The overload without arguments reads the last frame. Change only the newly built uniforms.
    @ModifyReturnValue(method = "frameValues(Lorg/realisticworldgen/client/clouds/CloudStyleRouter$Frame;)"
            + "Lorg/realisticworldgen/client/clouds/gpu/CloudFrameValues;", at = @At("RETURN"))
    private static CloudFrameValues cheesefries$flightHaze(CloudFrameValues frame) {
        var client = Minecraft.getInstance();
        var eye = client.player;
        if (eye == null || !AtmosphereFacade.active(client.level)) {
            cheesefries$light.clear();
            cheesefries$flight.clear();
        } else {
            cheesefries$light.daylight(frame, AtmosphereSky.thunderLevel());
            double haze = AtmosphereSky.underDeckHaze();
            cheesefries$light.restoreHaze(frame, haze);
            if (haze > 0) cheesefries$flight.update(frame, AtmosphereView.player(), eye.getX(), eye.getEyeY(), eye.getZ());
            else cheesefries$flight.clear();
            OrdinaryFog.aerial(frame, FogDensityOption.density());
        }
        return frame;
    }
}

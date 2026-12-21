package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import org.cheesefries.weather.CloudFlightHaze;
import org.realisticworldgen.client.AtmosphereFacade;
import org.realisticworldgen.client.AtmosphereSky;
import org.realisticworldgen.client.AtmosphereView;
import org.realisticworldgen.client.clouds.CloudStyleRouter;
import org.realisticworldgen.client.clouds.gpu.CloudFrameValues;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CloudStyleRouter.class)
abstract class CloudFlightMixin {
    @Unique private static final CloudFlightHaze cheesefries$flight = new CloudFlightHaze();

    @Inject(method = "clearFrame", at = @At("HEAD"))
    private static void cheesefries$clearFlight(CallbackInfo ci) {
        cheesefries$flight.clear();
    }

    // The overload without arguments reads the last frame. Change only the newly built uniforms.
    @ModifyReturnValue(method = "frameValues(Lorg/realisticworldgen/client/clouds/CloudStyleRouter$Frame;)"
            + "Lorg/realisticworldgen/client/clouds/gpu/CloudFrameValues;", at = @At("RETURN"))
    private static CloudFrameValues cheesefries$flightHaze(CloudFrameValues frame) {
        var client = Minecraft.getInstance();
        var eye = client.player;
        if (eye == null || !AtmosphereFacade.active(client.level) || !(AtmosphereSky.underDeckHaze() > 0)) {
            cheesefries$flight.clear();
        } else {
            cheesefries$flight.update(frame, AtmosphereView.player(), eye.getX(), eye.getEyeY(), eye.getZ());
        }
        return frame;
    }
}

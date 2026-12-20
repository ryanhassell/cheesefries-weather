package org.cheesefries.weather.mixin;

import org.cheesefries.weather.SkyTravel;
import org.realisticworldgen.client.Air;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "org.realisticworldgen.client.WaterLight")
abstract class WaterTravelMixin {
    @Shadow private static int depthGate;
    @Shadow private static int bedGate;
    @Shadow private static double turbidity;
    @Shadow private static float tintShare;

    @Inject(method = "tick", at = @At("HEAD"))
    private static void cheesefries$refresh(Air.State state, CallbackInfo ci) {
        // Reuse both regular surveys without discarding the current grotto packet.
        if (((SkyTravel.Arrival) (Object) state).cheesefries$waterArrival()) {
            depthGate = bedGate = 0;
        }
    }

    @Inject(method = "tick", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lorg/realisticworldgen/client/WaterLight;survey(Lorg/realisticworldgen/client/Air$State;)V"))
    private static void cheesefries$waterSurvey(Air.State state, CallbackInfo ci) {
        // Resume WG's easing at the new sediment values on the arrival tick.
        if (((SkyTravel.Arrival) (Object) state).cheesefries$waterArrival()) {
            AirSkyAccess.cheesefries$setMurk(turbidity);
            AirSkyAccess.cheesefries$setCast(tintShare);
        }
    }
}

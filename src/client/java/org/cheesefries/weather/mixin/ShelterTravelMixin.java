package org.cheesefries.weather.mixin;

import org.cheesefries.weather.SkyTravel;
import org.objectweb.asm.Opcodes;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AtmosphereView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Air.State.class)
abstract class ShelterTravelMixin implements SkyTravel.Arrival {
    @Shadow private int gate;
    @Unique private final SkyTravel cheesefries$travel = new SkyTravel();
    @Unique private boolean cheesefries$arrival;

    @Override public boolean cheesefries$waterArrival() { return cheesefries$travel.waterArrival(); }

    @Inject(method = "beginLevel", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lorg/realisticworldgen/client/Air$State;gate:I"))
    private void cheesefries$reset(CallbackInfo ci) {
        cheesefries$travel.clear();
        cheesefries$arrival = false;
    }

    @Inject(method = "read", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lorg/realisticworldgen/client/Air$State;gate:I"))
    private void cheesefries$checkShelter(CallbackInfo ci) {
        var state = (Air.State) (Object) this;
        // Reuse the normal survey, once. The prior sky access reading can be 19 ticks old.
        cheesefries$arrival = cheesefries$travel.needsShelterSurvey(AtmosphereView.player(), state);
        if (cheesefries$arrival) gate = 0;
    }

    @Inject(method = "survey", at = @At("RETURN"))
    private void cheesefries$surveyed(CallbackInfo ci) {
        if (cheesefries$arrival) SkyTravel.surveyed((Air.State) (Object) this);
        cheesefries$arrival = false;
    }
}

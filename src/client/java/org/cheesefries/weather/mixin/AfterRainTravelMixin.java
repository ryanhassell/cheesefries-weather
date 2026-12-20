package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.cheesefries.weather.SkyTravel;
import org.objectweb.asm.Opcodes;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AtmosphereView;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(targets = "org.realisticworldgen.client.AfterRain")
abstract class AfterRainTravelMixin {
    @Shadow private double landing;
    @Unique private final SkyTravel cheesefries$canopy = new SkyTravel();

    // WG has already gated landing rain for this tick, including hazard overrides.
    // Gate incoming water and the final survey check. Leave drainage and dawn mist alone.
    @ModifyExpressionValue(method = "want", require = 2, expect = 2, allow = 2, at = {
            @At(value = "FIELD", slice = "water", target = "Lorg/realisticworldgen/client/Air$State;rain:F"),
            @At(value = "FIELD", slice = "survey", target = "Lorg/realisticworldgen/client/Air$State;rain:F")
    }, slice = {
            @Slice(id = "water", from = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
                    target = "Lorg/realisticworldgen/client/AfterRain;landing:D"),
                    to = @At(value = "INVOKE", target =
                            "Lorg/realisticworldgen/planet/CanopyInterception;step(DDD)Lorg/realisticworldgen/planet/CanopyInterception$State;")),
            @Slice(id = "survey", from = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
                    target = "Lorg/realisticworldgen/client/AfterRain;throughfall:D"))
    })
    private float cheesefries$displayedRain(float rain) {
        return landing > 0 ? rain : 0;
    }

    // Reuse WG's reset before it records the new site's rain. Both the sound
    // and particle calls pass through here. Earlier WG builds lack this clock.
    @ModifyExpressionValue(method = "beginTick", require = 0, at = @At(value = "INVOKE",
            target = "Lorg/realisticworldgen/client/Air$SurveyClock;changed(Lorg/realisticworldgen/client/Air$State;)Z"))
    private boolean cheesefries$canopyChanged(boolean changed, Air.State state) {
        if (changed) cheesefries$canopy.clear();
        var now = state.localWeather ? AtmosphereView.player() : AtmosphereNow.EMPTY;
        return cheesefries$canopy.needsSurvey(now, state) || changed;
    }
}

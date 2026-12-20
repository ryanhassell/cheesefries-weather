package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.cheesefries.weather.SkyTravel;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AtmosphereView;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "org.realisticworldgen.client.AfterRain")
abstract class AfterRainTravelMixin {
    @Unique private final SkyTravel cheesefries$canopy = new SkyTravel();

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

package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import org.cheesefries.weather.CloudHaze;
import org.cheesefries.weather.SkyTravel;
import org.realisticworldgen.client.AtmosphereSkyMapping;
import org.realisticworldgen.client.AtmosphereView;
import org.realisticworldgen.client.FogDensityOption;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AtmosphereSkyMapping.Smoother.class)
abstract class SkyTravelMixin {
    @Unique private static final String CHEESEFRIES_STEP =
            "step(Lorg/realisticworldgen/client/AtmosphereSkyMapping$Input;DDI)V";
    @Unique private final SkyTravel cheesefries$travel = new SkyTravel();
    @Unique private boolean cheesefries$jump;
    @Shadow private double underWeight;
    @Shadow private double renderEnd;
    @Unique private double cheesefries$previousWeight;

    // Only change the comparison feeding WeatherClient.mist. Keep the raw deck
    // distance intact for cloudShare(), the next tick and the density slider.
    @ModifyExpressionValue(method = "fogEnd()D", at = @At(value = "FIELD",
            target = "Lorg/realisticworldgen/client/AtmosphereSkyMapping$Smoother;deckEnd:D"))
    private double cheesefries$deckVisibility(double end) {
        return CloudHaze.deckVisibility(end, renderEnd);
    }

    @Inject(method = "reset", at = @At("HEAD"))
    private void cheesefries$reset(CallbackInfo ci) {
        cheesefries$travel.clear();
    }

    @ModifyVariable(method = CHEESEFRIES_STEP, at = @At("HEAD"), argsOnly = true)
    private AtmosphereSkyMapping.Input cheesefries$sample(AtmosphereSkyMapping.Input input) {
        cheesefries$previousWeight = underWeight;
        cheesefries$jump = false;
        var client = Minecraft.getInstance();
        if (client == null || client.player == null) return input;
        var player = client.player;
        // An unready Input.clear has no camera height. Continue tracking ordinary
        // movement through packet gaps without consuming a jump on a missing sample.
        var now = input.ready() ? AtmosphereView.player() : AtmosphereNow.EMPTY;
        double x = player.getX(), z = player.getZ();
        cheesefries$jump = cheesefries$travel.moved(now, x, player.getEyeY(), z);
        return SkyTravel.localSky(input, now, x, z);
    }

    @Inject(method = CHEESEFRIES_STEP, at = @At("RETURN"))
    private void cheesefries$haze(AtmosphereSkyMapping.Input input, double base, double cloud, int color,
                                  CallbackInfo ci) {
        // A destination mesh may still be warming up. Clear the old haze only
        // when the weather sample rules it out even at the closest possible base.
        if (cheesefries$jump && input.ready() && Double.isFinite(input.skyDarkness())
                && Double.isFinite(cloud) && AtmosphereSkyMapping.underDeckWeight(0, cloud, input.skyDarkness()) == 0) {
            underWeight = 0;
        } else if (underWeight != cheesefries$previousWeight) {
            underWeight = CloudHaze.limit(cheesefries$previousWeight, underWeight,
                    input.skyDarkness(), FogDensityOption.density());
        }
    }

    // Keep the paired calculation of each target. Only distances have spans above one.
    // Rain, thunder and color weights retain their normal unit-interval transitions.
    @ModifyArg(method = CHEESEFRIES_STEP, index = 0, at = @At(value = "INVOKE",
            target = "Lorg/realisticworldgen/client/AtmosphereSkyMapping;slew(DDD)D"))
    private double cheesefries$distance(double previous, double target, double span) {
        return cheesefries$jump && span > 1 ? target : previous;
    }
}

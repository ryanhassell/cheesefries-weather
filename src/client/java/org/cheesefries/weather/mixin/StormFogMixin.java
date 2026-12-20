package org.cheesefries.weather.mixin;

import net.minecraft.client.renderer.fog.FogData;
import org.realisticworldgen.client.FogDensity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogDensity.class)
abstract class StormFogMixin {
    // AirSky applies sand and blizzard limits after WeatherVisuals.mist. Only now do we
    // have the final slider-adjusted end and the original vanilla rain interval together.
    @Inject(method = "scale", at = @At("RETURN"))
    private static void cheesefries$stormStart(FogData fog, FogDensity.Snapshot before,
                                                double slider, double obscurity, CallbackInfo ci) {
        float end = fog.environmentalEnd;
        if (obscurity > 0 && before.start() < 0 && Float.isFinite(before.start())
                && end > 0 && end < before.end() && Float.isFinite(before.end())) {
            float start = before.start() * (end / before.end());
            fog.environmentalStart = Math.max(fog.environmentalStart, start);
        }
    }
}

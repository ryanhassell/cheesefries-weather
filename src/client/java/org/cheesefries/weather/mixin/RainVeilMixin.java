package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import org.cheesefries.weather.OrdinaryFog;
import org.realisticworldgen.client.AtmosphereFacade;
import org.realisticworldgen.client.FogDensityOption;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AtmosphericFogEnvironment.class)
abstract class RainVeilMixin {
    // The sole float max in 26.4.1 setupFog produces the rain-adjusted
    // environmentalEnd. Boss fog caps it afterwards. FogRenderer independently
    // computes renderDistanceStart/End and dispatches fluid and effect fog.
    @ModifyExpressionValue(method = "setupFog", require = 1, allow = 1, at = @At(value = "INVOKE",
            target = "Ljava/lang/Math;max(FF)F"))
    private float cheesefries$airEnd(float end, @Local(argsOnly = true) ClientLevel level) {
        return AtmosphereFacade.active(level) ? OrdinaryFog.terrainEnd(end, FogDensityOption.density()) : end;
    }

    // 26.4.1 applies -160 and -256 to atmospheric start/end at full rain.
    // Leave the vanilla rain timer and subsequent boss cap intact.
    @ModifyExpressionValue(method = "setupFog", require = 2, allow = 2, at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/renderer/fog/environment/AtmosphericFogEnvironment;rainFogMultiplier:F"))
    private float cheesefries$rainOffsets(float value, @Local(argsOnly = true) ClientLevel level) {
        return value > 0 && AtmosphereFacade.active(level)
                ? OrdinaryFog.rain(value, FogDensityOption.density()) : value;
    }
}

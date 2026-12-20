package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.phys.Vec3;
import org.cheesefries.weather.PrecipitationEdge;
import org.realisticworldgen.client.AtmospherePrecipitation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
abstract class PrecipitationEdgeMixin {
    @Unique private boolean cheesefries$localPrecipitation;

    @Inject(method = "prepare", at = @At("HEAD"))
    private void cheesefries$beginGrid(Vec3 camera, WeatherRenderState state, CallbackInfo ci) {
        cheesefries$localPrecipitation = state.intensity > 0 && AtmospherePrecipitation.atmosphereRain();
        if (!cheesefries$localPrecipitation) return;
        PrecipitationEdge.omitCenter(state.rainColumns, camera);
        PrecipitationEdge.omitCenter(state.snowColumns, camera);
    }

    @ModifyArg(method = "prepareInstances", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/ARGB;white(F)I"))
    private float cheesefries$gridAlpha(float alpha, @Local ColumnInstance column,
            @Local(argsOnly = true) Vec3 camera, @Local(argsOnly = true) int radius) {
        return cheesefries$localPrecipitation ? PrecipitationEdge.alpha(alpha, column, camera, radius) : alpha;
    }
}

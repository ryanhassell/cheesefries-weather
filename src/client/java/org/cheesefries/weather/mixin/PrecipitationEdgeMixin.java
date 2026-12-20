package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.cheesefries.weather.PrecipitationEdge;
import org.realisticworldgen.client.AtmosphereFacade;
import org.realisticworldgen.client.AtmospherePrecipitation;
import org.realisticworldgen.client.AtmosphereView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(WeatherEffectRenderer.class)
abstract class PrecipitationEdgeMixin {
    @Unique private boolean cheesefries$localPrecipitation;
    @Unique private boolean cheesefries$liquidGrid;
    @Unique private final PrecipitationEdge cheesefries$edge = new PrecipitationEdge();

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void cheesefries$gridType(ClientLevel level, float partial, Vec3 camera,
            WeatherRenderState state, CallbackInfo ci) {
        cheesefries$liquidGrid = AtmosphereFacade.active(level);
    }

    // WG moves generated snow columns into the rain list at RETURN. Select
    // the rain factory before vanilla assigns snow motion and boosted light.
    @ModifyVariable(method = "extractRenderState", at = @At("STORE"), ordinal = 0, allow = 1)
    private Biome.Precipitation cheesefries$columnPhase(Biome.Precipitation phase) {
        return PrecipitationEdge.columnPhase(phase, cheesefries$liquidGrid);
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void cheesefries$captureWind(ClientLevel level, float partial, Vec3 camera,
            WeatherRenderState state, CallbackInfo ci) {
        if (state.intensity > 0 && cheesefries$liquidGrid) {
            var sample = AtmosphereView.player().camera();
            cheesefries$edge.capture(state, level, sample.windX(), sample.windZ());
        } else {
            cheesefries$edge.capture(state, level, 0, 0);
        }
    }

    @Inject(method = "prepare", at = @At("HEAD"))
    private void cheesefries$beginGrid(Vec3 camera, WeatherRenderState state, CallbackInfo ci) {
        cheesefries$localPrecipitation = state.intensity > 0 && AtmospherePrecipitation.atmosphereRain();
        cheesefries$edge.begin(state, Minecraft.getInstance().level);
        // The fallback reads the direction table directly, including when
        // atmosphere authority changes between extraction and preparation.
        PrecipitationEdge.omitCenter(state.rainColumns, camera);
        PrecipitationEdge.omitCenter(state.snowColumns, camera);
    }

    @ModifyArg(method = "prepareInstances", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/ARGB;white(F)I"))
    private float cheesefries$gridAlpha(float alpha, @Local ColumnInstance column,
            @Local(argsOnly = true) Vec3 camera, @Local(argsOnly = true) int radius,
            @Local(argsOnly = true) List<ColumnInstance> columns) {
        return cheesefries$localPrecipitation ? cheesefries$edge.prepare(alpha, column, camera, radius, columns) : alpha;
    }

    // The two table lookups rotate nearby quads by up to 45 degrees when the camera crosses
    // a block edge. Keep vanilla's width and let WG shear the resulting top vertices as usual.
    @Redirect(method = "prepareInstances", at = @At(value = "FIELD", args = "array=get",
            target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;columnSizeX:[F"))
    private float cheesefries$widthX(float[] table, int index) {
        return cheesefries$localPrecipitation ? cheesefries$edge.widthX() : table[index];
    }

    @Redirect(method = "prepareInstances", at = @At(value = "FIELD", args = "array=get",
            target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;columnSizeZ:[F"))
    private float cheesefries$widthZ(float[] table, int index) {
        return cheesefries$localPrecipitation ? cheesefries$edge.widthZ() : table[index];
    }
}

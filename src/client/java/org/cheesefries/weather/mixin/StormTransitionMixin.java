package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.fog.FogData;
import org.cheesefries.weather.OrdinaryFog;
import org.cheesefries.weather.SkyTravel;
import org.cheesefries.weather.StormTransition;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AirSky;
import org.realisticworldgen.client.AtmosphereView;
import org.realisticworldgen.client.FogDensity;
import org.realisticworldgen.client.FogDensityOption;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AirSky.class)
abstract class StormTransitionMixin {
    @Shadow private static double eventSand;
    @Shadow private static double eventBlizzard;
    @Shadow private static double eventObscurity;

    // AirSky enters this call only for ordinary air. Preserve the incoming
    // biome and effect fog, then let the original slider and hazards run.
    @WrapOperation(method = "applyUnscaled", require = 1, allow = 1, at = @At(value = "INVOKE", target =
            "Lorg/realisticworldgen/client/AtmosphereSky;applyFog(Lnet/minecraft/client/renderer/fog/FogData;DD)V"))
    private static void cheesefries$weatherMist(FogData fog, double bank, double ground, Operation<Void> original) {
        var before = FogDensity.Snapshot.of(fog);
        original.call(fog, bank, ground);
        OrdinaryFog.mist(fog, before);
    }

    // Front gloom has its own colour and distance pull after the bank pass.
    // Do not change the actual storm signal, dust or snow strengths.
    @ModifyExpressionValue(method = "applyUnscaled", require = 4, allow = 4, at = @At(value = "FIELD",
            target = "Lorg/realisticworldgen/client/AirSky;gloom:D"))
    private static double cheesefries$frontVeil(double gloom) {
        return gloom * OrdinaryFog.SHARE;
    }

    // WG assigns the stronger of blowing snow and dust to sand whenever a wall
    // contributes at all. A trace at the edge can then give sand half the
    // fog blend. Bound its weight by the already smoothed dust reading.
    @Inject(method = "tickEventFog", at = @At("RETURN"))
    private static void cheesefries$wallShare(CallbackInfo ci) {
        eventSand = Math.min(eventSand, AirSky.eventDust());
    }

    // The front tracker can see an old window's clamped storm during travel.
    // Gate only its local cast before WG combines it with distant storm cues
    // and eases the result. Snow and dust have their own event packets.
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target =
            "Lorg/realisticworldgen/client/AirStorm;gloom(DDD)D"))
    private static double cheesefries$localGloom(double strength, Air.State state) {
        if (strength <= 0 || !state.localWeather) return strength;
        return SkyTravel.covered(AtmosphereView.player(), state.x, state.z) ? strength : 0;
    }

    @Shadow static void applyEventFog(FogData fog, double strength, double sand, double snow) {
        throw new AssertionError();
    }

    @Inject(method = "applyEventFog(Lnet/minecraft/client/renderer/fog/FogData;DDD)V",
            at = @At("HEAD"), cancellable = true)
    private static void cheesefries$overlap(FogData fog, double strength, double sand, double snow, CallbackInfo ci) {
        // Each endpoint goes through WG's unmodified single-event path.
        if (strength <= .001 || sand <= .001 || snow <= .001) return;
        StormTransition.blend(fog, strength, sand, snow, StormTransitionMixin::applyEventFog);
        ci.cancel();
    }

    // Wrap only the outer call. During handover both policies must blend before the limit.
    @WrapOperation(method = "applyUnscaled", at = @At(value = "INVOKE", target =
            "Lorg/realisticworldgen/client/AirSky;applyEventFog(Lnet/minecraft/client/renderer/fog/FogData;DDD)V"))
    private static void cheesefries$stormHorizon(FogData fog, double strength, double sand, double snow,
                                                  Operation<Void> original) {
        float terrain = fog.environmentalEnd, sky = fog.skyEnd, cloud = fog.cloudEnd;
        original.call(fog, strength, sand, snow);
        if (strength > .001)
            StormTransition.limit(fog, terrain, sky, cloud, Math.min(strength, sand + snow), FogDensityOption.density());
    }

    // Only the first tint after applyEventFog is sand. Preserve storm gloom and snow tint.
    @ModifyArg(method = "applyUnscaled", index = 2,
            slice = @Slice(from = @At(value = "INVOKE", target =
                    "Lorg/realisticworldgen/client/AirSky;applyEventFog(Lnet/minecraft/client/renderer/fog/FogData;DDD)V")),
            at = @At(value = "INVOKE", ordinal = 0, target =
                    "Lorg/realisticworldgen/client/AirSky;tint(Lnet/minecraft/client/renderer/fog/FogData;[FF)V"))
    private static float cheesefries$sandShare(float amount) {
        double total = Math.max(eventObscurity, eventSand + eventBlizzard);
        return total > eventSand ? (float) (amount * eventSand / total) : amount;
    }

    // SandstormFogPolicy.apply already colors the fog with the same DustWallLook
    // tan. Keep the separate dust-only path and any excess beyond the sand signal.
    @ModifyArg(method = "applyUnscaled", index = 1,
            slice = @Slice(from = @At(value = "INVOKE", target =
                    "Lorg/realisticworldgen/client/AirSky;applyEventFog(Lnet/minecraft/client/renderer/fog/FogData;DDD)V")),
            at = @At(value = "INVOKE", target =
                    "Lorg/realisticworldgen/client/SandstormFogPolicy;tint(Lnet/minecraft/client/renderer/fog/FogData;D)V"))
    private static double cheesefries$remainingDust(double dust) {
        return eventObscurity > .001 && eventSand > .001 ? Math.max(0, dust - eventSand) : dust;
    }
}

package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import org.cheesefries.weather.LeafSurface;
import org.cheesefries.weather.WeatherClient;
import org.realisticworldgen.client.WeatherVisuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.random.RandomGenerator;

@Mixin(targets = "org.realisticworldgen.client.RiverLeafParticle")
abstract class RiverLeafMixin extends SingleQuadParticle {
    @Shadow private WeatherVisuals.Flight flight;
    @Unique private double cheesefries$flowX, cheesefries$flowZ;

    protected RiverLeafMixin(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
    }

    // Read the completed float move before WG copies x/z into xo/zo. A bank
    // can have clipped either axis even when the requested current was strong.
    @Inject(method = "tick()V", at = @At("HEAD"))
    private void cheesefries$rememberCurrent(CallbackInfo ci) {
        if (flight == null && age > 0) {
            cheesefries$flowX = x - xo;
            cheesefries$flowZ = z - zo;
        }
    }

    @ModifyExpressionValue(method = "tick()V", at = @At(value = "INVOKE", target =
            "Lorg/realisticworldgen/client/WeatherVisuals;flight(D)Lorg/realisticworldgen/client/WeatherVisuals$Flight;"))
    private WeatherVisuals.Flight cheesefries$leaveCurrent(WeatherVisuals.Flight next) {
        // The particle can render before its first tick. Start from that visible
        // roll too. The delivered current is zero until the leaf has floated.
        return WeatherClient.leaveCurrent(next, cheesefries$flowX, cheesefries$flowZ, roll);
    }

    // A leaf may float for a minute. Refresh its wind before WG combines it with
    // the current, including the first wet tick after a gust changed in flight.
    @WrapWithCondition(method = "tick()V", at = @At(value = "INVOKE", target =
            "Lorg/realisticworldgen/client/LeafDrift;step(Lorg/realisticworldgen/client/LeafDrift$State;DLorg/realisticworldgen/client/LeafDrift$Sample;Ljava/util/random/RandomGenerator;)V"))
    private boolean cheesefries$riverWind(@Coerce Object state, double y, @Coerce Object sample, RandomGenerator random) {
        if (WeatherVisuals.current() instanceof WeatherClient weather) weather.riverWind((LeafDriftAccess) state);
        return true;
    }

    // LeafDrift keeps the last airborne velocity on water entry. A wall can have
    // stopped the leaf even though its wind model kept requesting forward motion.
    @WrapWithCondition(method = "tick()V", at = @At(value = "INVOKE", target =
            "Lorg/realisticworldgen/client/LeafDrift;afterMove(Lorg/realisticworldgen/client/LeafDrift$State;DLjava/util/random/RandomGenerator;)V"))
    private boolean cheesefries$delivered(@Coerce Object state, double distance, RandomGenerator random) {
        if (flight != null) {
            var motion = (LeafDriftAccess) state;
            if (Math.abs(x - xo - flight.vx()) > 1e-7) motion.cheesefries$setX(x - xo);
            if (Math.abs(z - zo - flight.vz()) > 1e-7) motion.cheesefries$setZ(z - zo);
        }
        return true;
    }

    // Camera.reset leaves the previous position intact until setup. Do not let a
    // previous level's position discard a fresh leaf before its first frame.
    @ModifyExpressionValue(method = "tick()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;mainCamera()Lnet/minecraft/client/Camera;"))
    private Camera cheesefries$activeCamera(Camera camera) {
        return camera != null && camera.isInitialized() ? camera : null;
    }

    // WG already culled distant particles. A missing chunk otherwise reports empty
    // fluid and puts even a snagged or floating leaf back into free fall.
    @Inject(method = "tick()V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/multiplayer/ClientLevel;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"),
            cancellable = true)
    private void cheesefries$checkChunk(CallbackInfo ci) {
        if (LeafSurface.loaded(level, x, z)) return;
        remove();
        ci.cancel();
    }

    @Inject(method = "tick()V", at = @At("TAIL"))
    private void cheesefries$snowBank(CallbackInfo ci) {
        // A leaf released near water can land on the bank instead. WG drops the
        // flight on handoff, so floating, snagged and sinking leaves stay with WG.
        if (removed) return;
        if (!LeafSurface.stillLoaded(level, xo, zo, x, z)) {
            remove();
            return;
        }
        // WG writes fresh drift alpha every tick and culls beyond 48 blocks. Fade
        // just the rendered alpha, so a returning camera restores the current drift.
        alpha *= LeafSurface.cameraFade(x, y, z, 40, 48);
        if (flight == null) return;
        var pos = BlockPos.containing(x, y, z);
        if (LeafSurface.snow(level.getBlockState(pos), level, pos, y)) remove();
    }
}

package org.cheesefries.weather.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.cheesefries.weather.LeafSurface;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = {"org.realisticworldgen.client.SpringSteamParticle", "org.realisticworldgen.client.SulfurSteamParticle"})
abstract class SteamParticleMixin extends SingleQuadParticle {
    protected SteamParticleMixin(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
    }

    // ParticleEngine drains new arrivals after ticking the groups. The first
    // rendered frame can therefore precede the provider's age-based fade.
    @Inject(method = "<init>", at = @At("RETURN"))
    private void cheesefries$startClear(CallbackInfo ci) {
        setAlpha(0);
    }

    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true)
    private void cheesefries$checkSource(CallbackInfo ci) {
        if (LeafSurface.loaded(level, x, z)) return;
        remove();
        ci.cancel();
    }

    @Inject(method = "tick()V", at = @At("TAIL"))
    private void cheesefries$checkDrift(CallbackInfo ci) {
        if (!removed && !LeafSurface.stillLoaded(level, xo, zo, x, z)) remove();
    }
}

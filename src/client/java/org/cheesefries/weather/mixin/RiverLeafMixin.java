package org.cheesefries.weather.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import org.cheesefries.weather.LeafSurface;
import org.realisticworldgen.client.WeatherVisuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "org.realisticworldgen.client.RiverLeafParticle")
abstract class RiverLeafMixin extends SingleQuadParticle {
    @Shadow private WeatherVisuals.Flight flight;

    protected RiverLeafMixin(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
    }

    @Inject(method = "tick()V", at = @At("TAIL"))
    private void cheesefries$snowBank(CallbackInfo ci) {
        // A leaf released near water can land on the bank instead. WG drops the
        // flight on handoff, so floating, snagged and sinking leaves stay with WG.
        if (removed) return;
        // WG writes fresh drift alpha every tick and culls beyond 48 blocks. Fade
        // just the rendered alpha, so a returning camera restores the current drift.
        alpha *= LeafSurface.cameraFade(x, y, z, 40, 48);
        if (flight == null) return;
        var pos = BlockPos.containing(x, y, z);
        if (LeafSurface.snow(level.getBlockState(pos), level, pos, y)) remove();
    }
}

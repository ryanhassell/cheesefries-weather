package org.cheesefries.weather.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.cheesefries.weather.LeafSurface;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "org.realisticworldgen.client.AshParticle")
abstract class AshBedMixin extends SingleQuadParticle {
    @Shadow @Final private boolean bed;

    protected AshBedMixin(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
    }

    // Only the flat ground patch depends on this chunk. The same provider
    // also draws airborne ash from distant vents outside the terrain view.
    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true)
    private void cheesefries$checkBed(CallbackInfo ci) {
        if (!bed || LeafSurface.loaded(level, x, z)) return;
        remove();
        ci.cancel();
    }
}

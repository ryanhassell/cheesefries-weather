package org.cheesefries.weather.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.tags.FluidTags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "org.realisticworldgen.client.RippleParticle")
abstract class RippleSurfaceMixin extends SingleQuadParticle {
    protected RippleSurfaceMixin(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
    }

    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true)
    private void cheesefries$checkRing(CallbackInfo ci) {
        if (age >= lifetime || cheesefries$hasSurface(level, x, y, z, age)) return;
        remove();
        ci.cancel();
    }

    @Unique
    @SuppressWarnings("deprecation") // Use the same water tag as WG's Air.State.waterSurface.
    private static boolean cheesefries$hasSurface(ClientLevel level, double x, double y, double z, int age) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        var chunk = level.getChunkSource().getChunkNow(bx >> 4, bz >> 4);
        if (chunk == null) return false;
        // Rings are stationary. Check on the first visible tick and every
        // four ticks after that, using only the two cells in this chunk.
        if ((age & 3) != 0) return true;
        int by = (int) Math.floor(y);
        var water = chunk.getFluidState(bx, by, bz);
        // SalmonThrows places its ring .01 above the face. A single
        // flowing-water step is 1/9 of a block. Water above buries the ring.
        return water.is(FluidTags.WATER) && Math.abs(y - (by + water.getOwnHeight())) < .011
                && !chunk.getFluidState(bx, by + 1, bz).is(FluidTags.WATER);
    }
}

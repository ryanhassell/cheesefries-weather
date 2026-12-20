package org.cheesefries.weather.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The crown and downstream water searches receive chunk coordinates directly. */
@Mixin(targets = "org.realisticworldgen.client.AutumnLeaves")
abstract class CrownChunkMixin {
    @Redirect(method = "survey", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;hasChunk(II)Z"))
    private boolean cheesefries$loadedCrown(ClientLevel level, int cx, int cz) {
        return level.getChunkSource().hasChunk(cx, cz);
    }

    @Redirect(method = "waterSurfaceIn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;hasChunk(II)Z"))
    private static boolean cheesefries$loadedWater(ClientLevel level, int cx, int cz) {
        return level.getChunkSource().hasChunk(cx, cz);
    }
}

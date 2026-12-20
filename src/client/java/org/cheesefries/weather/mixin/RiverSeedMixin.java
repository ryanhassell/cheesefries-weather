package org.cheesefries.weather.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import org.realisticworldgen.client.Air;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "org.realisticworldgen.client.RiverLeafDrift")
abstract class RiverSeedMixin {
    @Shadow private int gate;
    @Unique private double cheesefries$riverX, cheesefries$riverZ;

    @Inject(method = "survey", at = @At("HEAD"))
    private void cheesefries$riverOrigin(Air.State state, CallbackInfo ci) {
        cheesefries$riverX = state.x;
        cheesefries$riverZ = state.z;
    }

    // The upstream column list has its own 40-tick gate. Match the wind survey's
    // travel threshold, but leave eligibility and the actual survey to WG.
    @Inject(method = "want", at = @At("HEAD"))
    private void cheesefries$riverTravel(Air.State state, CallbackInfoReturnable<Double> cir) {
        if (gate <= 1 || state.underwater || state.underground) return;
        double dx = state.x - cheesefries$riverX, dz = state.z - cheesefries$riverZ;
        if (dx * dx + dz * dz > 64 * 64) gate = 0;
    }

    // ClientLevel.hasChunk always reports true. The survey and upstream walk
    // both use columnAt, so reject missing chunks before either height lookup.
    @Redirect(method = "columnAt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;hasChunk(II)Z"))
    private static boolean cheesefries$loadedColumn(ClientLevel level, int cx, int cz) {
        return level.getChunkSource().hasChunk(cx, cz);
    }
}

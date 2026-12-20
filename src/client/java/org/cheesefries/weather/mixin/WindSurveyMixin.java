package org.cheesefries.weather.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.cheesefries.weather.LeafSurface;
import org.realisticworldgen.client.Air;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = {"org.realisticworldgen.client.AutumnLeaves", "org.realisticworldgen.client.WindGroundDebris"})
abstract class WindSurveyMixin {
    @Shadow(remap = false) private int gate;
    @Shadow(remap = false) private Object lastLevel;
    @Unique private double cheesefries$x, cheesefries$y, cheesefries$z;

    // An empty client chunk reports VOID_AIR, which otherwise qualifies as an open release face.
    @Redirect(method = {"survey", "emitLeaves", "emit"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;hasChunkAt(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean cheesefries$loadedFace(ClientLevel level, BlockPos pos) {
        return LeafSurface.loaded(level, pos.getX(), pos.getZ());
    }

    @Inject(method = "want", at = @At("HEAD"))
    private void cheesefries$surveyRange(Air.State state, CallbackInfoReturnable<Double> cir) {
        // Both surveys pre-decrement their timer only in eligible weather. Travel through
        // a tunnel or underwater can otherwise leave distant samples active indefinitely.
        if (gate > 1 && lastLevel == state.level) {
            if (state.distanceSqr(cheesefries$x, cheesefries$y, cheesefries$z) <= 64 * 64) return;
            gate = 0;
        }
        cheesefries$x = state.x;
        cheesefries$y = state.y;
        cheesefries$z = state.z;
    }
}

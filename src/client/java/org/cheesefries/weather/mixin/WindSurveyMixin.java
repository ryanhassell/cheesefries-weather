package org.cheesefries.weather.mixin;

import org.realisticworldgen.client.Air;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = {"org.realisticworldgen.client.AutumnLeaves", "org.realisticworldgen.client.WindGroundDebris"})
abstract class WindSurveyMixin {
    @Shadow(remap = false) private int gate;
    @Shadow(remap = false) private Object lastLevel;
    @Unique private double cheesefries$x, cheesefries$y, cheesefries$z;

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

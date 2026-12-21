package org.cheesefries.weather.mixin;

import org.cheesefries.weather.CloudRelief;
import org.realisticworldgen.client.clouds.CloudSource;
import org.realisticworldgen.client.clouds.GroundSnapshot;
import org.realisticworldgen.client.clouds.LayerStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "org.realisticworldgen.client.clouds.style.c.StyleCScene$Recording")
abstract class RidgeRecordingMixin {
    @Shadow @Final private GroundSnapshot terrain;
    @Shadow private double shiftX;
    @Shadow private double shiftZ;
    @Unique private final LayerStack cheesefries$lifted = new LayerStack();
    @Unique private CloudSource cheesefries$source;

    // Reuse the delegate's input. Calling Recording.layers again would
    // recursively write a second texel with the drift applied twice.
    @Inject(method = "<init>", at = @At("RETURN"))
    private void cheesefries$captureSource(CloudSource source, double ox, double oz, float[] low,
                                           GroundSnapshot ground, CallbackInfo ci) {
        cheesefries$source = source;
    }

    // The sliced capture samples at the current drift but writes the original
    // texel. Apply the same floor before either copy of that texel is written.
    @Inject(method = "layers", at = @At(value = "INVOKE", shift = At.Shift.AFTER, target =
            "Lorg/realisticworldgen/client/clouds/style/c/StyleCScene$Delegate;layers(DDDLorg/realisticworldgen/client/clouds/LayerStack;)V"))
    private void cheesefries$ridge(double x, double z, double groundY, LayerStack out, CallbackInfo ci) {
        CloudRelief.support(terrain, x + shiftX, z + shiftZ, out, cheesefries$source, cheesefries$lifted);
    }
}

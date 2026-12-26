package org.cheesefries.weather.mixin;

import org.cheesefries.weather.CloudHorizon;
import org.cheesefries.weather.CloudLook;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.source.AtmosphereCloudSource;
import org.realisticworldgen.planet.atmosphere.WeatherSample;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AtmosphereCloudSource.class)
abstract class HorizonDeckMixin {
    @Shadow @Final private WeatherSample sample;
    @Shadow private Object cacheWindow;
    @Shadow @Final private double[] far;

    @Inject(method = "fillNear", at = @At("TAIL"))
    private void cheesefries$localCover(double x, double z, double groundY, LayerStack out, CallbackInfoReturnable<Boolean> ci) {
        CloudLook.distribute(out, CloudLook.wet(sample.rainIntensity, sample.snowIntensity));
    }

    @Inject(method = "fillFar", at = @At("TAIL"))
    private void cheesefries$farCover(double groundY, LayerStack out, CallbackInfo ci) {
        CloudLook.distribute(out, CloudLook.distantWet(far[3]));
    }

    // Only the fallback arm between the fog and deck writes. The later CUMULUS
    // comparison must stay vanilla so a recovered deck bypasses cumulus slew.
    // JVM int constants retain their type even when javac omits the byte local.
    @ModifyConstant(method = "fillNear(DDDLorg/realisticworldgen/client/clouds/LayerStack;)Z",
            slice = @Slice(
                    from = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, ordinal = 0,
                            target = "Lorg/realisticworldgen/client/clouds/LayerStack;lowType:B"),
                    to = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, ordinal = 1,
                            target = "Lorg/realisticworldgen/client/clouds/LayerStack;lowType:B")),
            constant = @Constant(intValue = LayerStack.CUMULUS), require = 1, expect = 1, allow = 1)
    private int cheesefries$deckType(int type, double x, double z, double groundY, LayerStack out) {
        return CloudHorizon.fallback((byte) type, sample, cacheWindow, x, z);
    }

    @Inject(method = "blend", at = @At("TAIL"))
    private static void cheesefries$overlap(LayerStack near, LayerStack far, double t, LayerStack out, CallbackInfo ci) {
        CloudHorizon.overlap(near, far, t, out);
    }
}

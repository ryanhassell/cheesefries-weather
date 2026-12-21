package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import org.cheesefries.weather.CloudAltitude;
import org.cheesefries.weather.CloudLook;
import org.realisticworldgen.client.clouds.LayerStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(targets = "org.realisticworldgen.planet.atmosphere.WeatherSampler$Point")
abstract class CloudImmersionMixin {
    @Shadow @Final private double groundIn;

    // The first three inside tests are a storm tower, bank fog and valley fog.
    // Only the following three test airborne slabs. The original sampler then
    // combines these with local rain, snow, fog and packet health as before.
    @ModifyArg(method = "run", index = 0, require = 3, expect = 3, allow = 3,
            slice = @Slice(from = @At(value = "INVOKE", ordinal = 3,
                    target = "Lorg/realisticworldgen/planet/atmosphere/WeatherSampler;inside(DDD)D")),
            at = @At(value = "INVOKE",
                    target = "Lorg/realisticworldgen/planet/atmosphere/WeatherSampler;inside(DDD)D"))
    private double cheesefries$deckEye(double y, @Local(name = "lowOn") boolean low,
            @Local(name = "midOn") boolean mid, @Local(name = "lowBase") double lowBase,
            @Local(name = "midBase") double midBase, @Local(name = "highBase") double highBase) {
        if (!CloudAltitude.camera()) return y;
        double base = low ? lowBase : mid ? midBase : highBase;
        return CloudAltitude.physical(y) - CloudAltitude.clearance(groundIn, base);
    }

    // coverIn calls in Point.run are tower, low, mid, high, bank fog and valley fog.
    // Only redistribute the three airborne decks, before the sampler computes both
    // immersion and extinction. No change to the sample's weather or its layer heights.
    @Unique private static final String CHEESEFRIES_COVER =
            "Lorg/realisticworldgen/planet/atmosphere/WeatherSampler;coverIn(D)D";

    @ModifyArg(method = "run(D)V", index = 0, require = 1, allow = 1,
            at = @At(value = "INVOKE", target = CHEESEFRIES_COVER, ordinal = 1))
    private double cheesefries$lowCover(double low, @Local(name = "midRaw") double mid,
            @Local(name = "highRaw") double high, @Local(name = "rainI") double rain,
            @Local(name = "snowI") double snow) {
        if (low <= .45 || !CloudAltitude.camera()) return low;
        if (CloudAltitude.decksHidden()) return 0;
        return cheesefries$visible(low, mid, high, rain, snow).lowCover;
    }

    @ModifyArg(method = "run(D)V", index = 0, require = 1, allow = 1,
            at = @At(value = "INVOKE", target = CHEESEFRIES_COVER, ordinal = 2))
    private double cheesefries$midCover(double mid, @Local(name = "lowRaw") double low,
            @Local(name = "highRaw") double high, @Local(name = "rainI") double rain,
            @Local(name = "snowI") double snow) {
        if (mid <= .45 || !CloudAltitude.camera()) return mid;
        if (CloudAltitude.decksHidden()) return 0;
        return cheesefries$visible(low, mid, high, rain, snow).midCover;
    }

    @ModifyArg(method = "run(D)V", index = 0, require = 1, allow = 1,
            at = @At(value = "INVOKE", target = CHEESEFRIES_COVER, ordinal = 3))
    private double cheesefries$highCover(double high, @Local(name = "lowRaw") double low,
            @Local(name = "midRaw") double mid, @Local(name = "rainI") double rain,
            @Local(name = "snowI") double snow) {
        if (high <= .45 || !CloudAltitude.camera()) return high;
        if (CloudAltitude.decksHidden()) return 0;
        return cheesefries$visible(low, mid, high, rain, snow).highCover;
    }

    // coverIn is already zero at or below .45. Only the camera query above
    // that threshold needs a temporary stack, never the tile and particle probes.
    @Unique
    private static LayerStack cheesefries$visible(double low, double mid, double high, double rain, double snow) {
        var layers = new LayerStack();
        layers.lowCover = (float) low;
        layers.midCover = (float) mid;
        layers.highCover = (float) high;
        CloudLook.distribute(layers, CloudLook.wet((float) rain, (float) snow));
        return layers;
    }
}

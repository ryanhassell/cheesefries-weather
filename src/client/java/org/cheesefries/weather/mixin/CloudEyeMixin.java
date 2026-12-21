package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import org.cheesefries.weather.CloudAltitude;
import org.realisticworldgen.client.AtmosphereSky;
import org.realisticworldgen.planet.atmosphere.WeatherSample;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AtmosphereSky.class)
abstract class CloudEyeMixin {
    @WrapOperation(method = "tick", require = 1, allow = 1, at = @At(value = "INVOKE",
            target = "Lorg/realisticworldgen/client/AtmosphereView;sampleAt(DDDDD"
                    + "Lorg/realisticworldgen/planet/atmosphere/WeatherSample;)"
                    + "Lorg/realisticworldgen/planet/atmosphere/WeatherSample;"))
    private static WeatherSample cheesefries$eye(double x, double y, double z, double ground, double partial,
                                                 WeatherSample out, Operation<WeatherSample> query) {
        boolean showDecks = Minecraft.getInstance().options.getCloudStatus() != CloudStatus.OFF;
        return CloudAltitude.camera(showDecks, () -> query.call(x, y, z, ground, partial, out));
    }
}

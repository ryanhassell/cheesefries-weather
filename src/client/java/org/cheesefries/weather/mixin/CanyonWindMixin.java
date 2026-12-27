package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.planet.atmosphere.WeatherSampler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "org.realisticworldgen.client.BiomeVoices")
abstract class CanyonWindMixin {
    // WG has already checked the biome and the source. Its legacy .075 gale
    // scale mistakes 1.5 m/s for a gale on live worlds.
    @WrapOperation(method = "voice", require = 1, allow = 1, at = @At(value = "INVOKE",
            target = "Lorg/realisticworldgen/client/Air;speak(Lorg/realisticworldgen/client/Air$State;Ljava/lang/String;DDDFF)Z"))
    private boolean cheesefries$canyonWind(Air.State s, String sound, double x, double y, double z,
                                            float gain, float pitch, Operation<Boolean> play) {
        if (s.localWeather && "ambient.slot_canyon.grain".equals(sound)) {
            if (s.underwater || s.underground || !Double.isFinite(s.wind)) return false;
            // WindAir starts lifting grit at .020 on its .075 = 24 m/s scale.
            // Match the sand grain ceiling and retain the shared ambient gate.
            double speed = s.wind * WeatherSampler.TICKS_PER_SECOND;
            if (speed <= 6.4) return false;
            gain = Math.min(gain, .075F * (float) Math.min(1, (speed - 6.4) / (24 - 6.4)));
        } else if (s.localWeather && "ambient.kelp_forest.creak".equals(sound)) {
            if (!Double.isFinite(s.wind)) return false;
            // Keep the underwater creak's .8 base and calm floor. AirWind's gale
            // represents 24 m/s, including the gust already in the live sample.
            double speed = s.wind * WeatherSampler.TICKS_PER_SECOND;
            gain = Math.min(gain, .8F * (float) Math.clamp(.6 + speed / 24 * .6, .6, 1.3));
        }
        return play.call(s, sound, x, y, z, gain, pitch);
    }
}

package org.cheesefries.weather.mixin;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AtmosphereView;
import org.realisticworldgen.planet.PlanetConfig.Topology;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.planet.atmosphere.SkyTravelTests.sample;
import static org.realisticworldgen.planet.atmosphere.SkyTravelTests.window;

class AfterRainTravelTests {
    @Test void particlesAndVoiceShareOneResetOnlyAfterTheDestinationIsCovered() throws Exception {
        var mixin = new AfterRainTravelMixin() {};
        var hook = AfterRainTravelMixin.class.getDeclaredMethod("cheesefries$canopyChanged", boolean.class, Air.State.class);
        hook.setAccessible(true);
        var current = AtmosphereView.class.getDeclaredField("now");
        current.setAccessible(true);
        var saved = current.get(null);
        try {
            var s = new Air.State();
            s.localWeather = true;
            var world = window(Topology.BOUNDED, 0, 8);
            current.set(null, sample(world, world, .5));
            assertEquals(true, hook.invoke(mixin, true, s));
            assertEquals(false, hook.invoke(mixin, false, s));
            s.x = 64;
            assertEquals(false, hook.invoke(mixin, false, s));
            s.x = 256;
            current.set(null, AtmosphereNow.EMPTY);
            assertEquals(false, hook.invoke(mixin, false, s));
            current.set(null, sample(world, world, .5));
            assertEquals(true, hook.invoke(mixin, false, s));
            assertEquals(false, hook.invoke(mixin, false, s));
            s.x = -256;
            s.localWeather = false;
            assertEquals(false, hook.invoke(mixin, false, s));

            var seam = window(Topology.WRAPPED, 6, 4);
            current.set(null, sample(seam, seam, .5));
            s.localWeather = true;
            s.x = 511;
            assertEquals(true, hook.invoke(mixin, true, s));
            s.x = -511;
            assertEquals(false, hook.invoke(mixin, false, s));
        } finally {
            current.set(null, saved);
        }
    }
}

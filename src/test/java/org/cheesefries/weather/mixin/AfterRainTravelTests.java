package org.cheesefries.weather.mixin;

import net.minecraft.server.level.ParticleStatus;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AtmosphereView;
import org.realisticworldgen.planet.CanopyInterception;
import org.realisticworldgen.planet.PlanetConfig.Topology;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.planet.atmosphere.SkyTravelTests.sample;
import static org.realisticworldgen.planet.atmosphere.SkyTravelTests.window;

class AfterRainTravelTests {
    @Test void cachedSpotsResumeBiddingAsSoonAsParticlesAreEnabled() throws Exception {
        var mixin = new AfterRainTravelMixin() {};
        var hook = AfterRainTravelMixin.class.getDeclaredMethod("cheesefries$skipParticleBid",
                boolean.class, Air.State.class);
        hook.setAccessible(true);
        var state = new Air.State();
        for (var status : new ParticleStatus[]{ParticleStatus.ALL, ParticleStatus.MINIMAL,
                ParticleStatus.DECREASED, ParticleStatus.MINIMAL, ParticleStatus.ALL}) {
            state.particles = status;
            assertEquals(status == ParticleStatus.MINIMAL, hook.invoke(mixin, false, state));
            assertEquals(true, hook.invoke(mixin, true, state));
        }
    }

    @Test void aHiddenTraceCannotWetADryCanopyButStoredWaterStillDrains() throws Exception {
        var mixin = new AfterRainTravelMixin() {};
        var hook = AfterRainTravelMixin.class.getDeclaredMethod("cheesefries$displayedRain", float.class);
        var landing = AfterRainTravelMixin.class.getDeclaredField("landing");
        hook.setAccessible(true);
        landing.setAccessible(true);
        float trace = (float) ((.12f - .05) / .95);
        for (boolean visible : new boolean[]{false, true}) {
            landing.setDouble(mixin, visible ? trace : 0);
            for (double initial : new double[]{0, .55}) {
                double storage = initial;
                int drips = 0, surveys = 0;
                for (int tick = 0; tick < 120; tick++) {
                    float input = (float) hook.invoke(mixin, trace);
                    var canopy = CanopyInterception.step(storage, input, 1);
                    var expected = CanopyInterception.step(storage, visible ? trace : 0, 1);
                    assertEquals(expected, canopy);
                    storage = canopy.storage();
                    if (canopy.throughfall() > .02) drips++;
                    // AfterRain.want, midday with no recent heavy rain or puddles.
                    float gateInput = (float) hook.invoke(mixin, trace);
                    if (canopy.throughfall() > 0 || landing.getDouble(mixin) > 0 || gateInput > .04f) surveys++;
                }
                assertEquals(visible || initial > 0 ? 120 : 0, drips);
                assertEquals(drips, surveys);
            }
        }
    }

    @Test void aSnowyWalkCannotCarryRunoffToADistantCanopy() throws Exception {
        var mixin = new AfterRainTravelMixin() {};
        var hook = AfterRainTravelMixin.class.getDeclaredMethod("cheesefries$canopyChanged", boolean.class, Air.State.class);
        var water = AfterRainTravelMixin.class.getDeclaredField("canopyWater");
        var current = AtmosphereView.class.getDeclaredField("now");
        hook.setAccessible(true);
        water.setAccessible(true);
        current.setAccessible(true);
        var saved = current.get(null);
        try {
            var seam = window(Topology.WRAPPED, 6, 4);
            current.set(null, sample(seam, seam, .5));
            var s = new Air.State();
            s.localWeather = true;
            s.x = 480;
            s.rain = .2f;
            assertEquals(true, hook.invoke(mixin, true, s));
            water.setDouble(mixin, .4);
            s.rain = 0;
            s.snow = .5f;
            for (int i = 1; i <= 65; i++) {
                s.time++;
                s.x = Math.IEEEremainder(480 + i, 1024);
                assertEquals(i == 65, hook.invoke(mixin, false, s));
                assertEquals(false, hook.invoke(mixin, false, s));
            }
            // A full warp can land close to the held anchor. Check both legs,
            // even when the outward walk crossed the planet seam.
            s.x = 480;
            s.snow = 0;
            assertEquals(true, hook.invoke(mixin, true, s));
            s.snow = .5f;
            for (int i = 1; i <= 55; i++) {
                s.time++;
                s.x = Math.IEEEremainder(480 + i, 1024);
                assertEquals(false, hook.invoke(mixin, false, s));
            }
            s.time++;
            s.x = 450;
            assertEquals(true, hook.invoke(mixin, false, s));
            assertEquals(false, hook.invoke(mixin, false, s));

            // Start a new wet spell at the destination, after the warp reset.
            s.time++;
            s.rain = .5f;
            s.snow = 0;
            assertEquals(false, hook.invoke(mixin, false, s));
            water.setDouble(mixin, .4);
            s.rain = 0;
            s.snow = .5f;
            // Liquid resumes right after 64 snowy steps. The camera advanced
            // only one block, so the first real rain tick must still land.
            for (int i = 1; i <= 64; i++) {
                s.time++;
                s.x--;
                assertEquals(false, hook.invoke(mixin, false, s));
            }
            s.time++;
            s.x--;
            s.snow = 0;
            s.rain = .5f;
            assertEquals(false, hook.invoke(mixin, false, s));

            // Follow the ordinary survey again once the store has reset. Neither
            // mixed liquid (including glaze) nor clear drying is solid-only travel.
            for (int mode = 0; mode < 3; mode++) {
                water.setDouble(mixin, mode == 0 ? 0 : .4);
                s.rain = mode == 1 ? .01f : 0;
                s.snow = mode == 2 ? 0 : .5f;
                for (int i = 0; i < 100; i++) {
                    s.time++;
                    s.x++;
                    assertEquals(false, hook.invoke(mixin, false, s));
                }
            }
        } finally {
            current.set(null, saved);
        }
    }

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

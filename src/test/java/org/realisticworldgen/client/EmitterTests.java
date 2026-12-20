package org.realisticworldgen.client;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import net.minecraft.util.RandomSource;
import org.realisticworldgen.client.clouds.FunnelGeometryE;
import org.realisticworldgen.fabric.QuicksilverDropFall;

import static org.junit.jupiter.api.Assertions.*;

/** World and camera independent pieces of effects that cannot be fully ticked headlessly. */
class EmitterTests {
    @Test void rainbowsExpireAndDawnFlocksRespectTheirTimer() {
        var s = new Air.State();
        s.random = RandomSource.create(243);
        s.sunY = .10;
        s.skyOpen = true;
        s.season = .625f;
        var sky = new Rainbows();
        var birds = new Skeins();
        assertEquals(0, sky.want(s));
        assertEquals(0, birds.want(s));
        s.time = Skeins.SHORTEST;
        assertTrue(birds.want(s) > 0);
        s.rain = .9f;
        assertEquals(0, sky.want(s));
        s.rain = 0;
        s.time++;
        assertTrue(sky.want(s) > 0);
        s.time += Rainbows.AFTER_RAIN;
        assertEquals(0, sky.want(s));
    }

    @Test @Tag("wg-followup") void clocksResetOnRollbackAndOnLevelChangeWithoutRollback() throws Exception {
        for (boolean rollback : new boolean[]{true, false}) {
            var s = new Air.State();
            s.random = RandomSource.create(243);
            s.sunY = .10;
            s.skyOpen = true;
            s.season = .625f;
            var sky = new Rainbows();
            var birds = new Skeins();
            s.time = 100_000;
            s.rain = .9f;
            sky.want(s);
            s.rain = 0;
            assertTrue(sky.want(s) > 0);
            birds.want(s);
            if (rollback) s.time = 0;
            else {
                s.time += 50;
                Air.State.class.getDeclaredField("levelEpoch").setLong(s, 1);
            }
            assertEquals(0, sky.want(s));
            assertEquals(0, birds.want(s));
            s.time += Skeins.SHORTEST - 1;
            assertEquals(0, birds.want(s));
            s.time++;
            assertEquals(Skeins.BIRDS, birds.want(s));
        }
    }

    @Test @Tag("wg-followup") void skyAndWaterfallRainbowsShareOneBudget() throws Exception {
        var split = Rainbows.class.getDeclaredMethod("skyCount",
                RandomSource.class, int.class, double.class, double.class);
        var rng = RandomSource.create(243);
        for (int n = 0; n <= 12; n++) {
            assertEquals(n, split.invoke(null, rng, n, 1, 0));
            assertEquals(0, split.invoke(null, rng, n, 0, 1));
            int sky = (int) split.invoke(null, rng, n, 1, 1);
            assertTrue(sky >= 0 && sky <= n);
            assertTrue(Math.abs(sky - n * 4.0 / 7) < 1);
        }
    }

    @Test @Tag("wg-followup") void extremeWindKeepsCrestVelocityAndPuffSizeBounded() throws Exception {
        // These two pure helpers are new in the follow-up jar. Leave the original preview compilable.
        var wind = Class.forName(WindAir.class.getName() + "$ParticleWind");
        var convert = wind.getDeclaredMethod("of", boolean.class, double.class, double.class);
        var gust = convert.invoke(null, true, 3, -4);
        double x = (double) wind.getDeclaredMethod("x").invoke(gust);
        double z = (double) wind.getDeclaredMethod("z").invoke(gust);
        assertEquals(.075, Math.hypot(x, z), 1e-8);
        assertEquals(-.75, x / z, 1e-8);
        assertEquals(.04, wind.getDeclaredMethod("x").invoke(convert.invoke(null, false, .04, 0)));

        var puff = Class.forName(GroundParticle.class.getName() + "$Puff");
        var worst = puff.getDeclaredMethod("of", double.class, double.class, double.class, int.class, float.class)
                .invoke(null, 2, 0, 0, 17, 1f);
        int life = (int) puff.getDeclaredMethod("lifetime").invoke(worst);
        float size = (float) puff.getDeclaredMethod("size").invoke(worst);
        float growth = puff.getDeclaredField("GROW").getFloat(null);
        assertTrue(life > 0 && life <= 37);
        assertTrue(size > 0 && size * Math.pow(growth, life) < .8);
    }

    @Test void underwaterLightAndMurkRemainBoundedWithDepth() {
        var previous = new double[]{1, 1, 1};
        for (int depth = 0; depth <= 128; depth++) {
            double[] now = new double[3];
            AirWater.light(depth, false, 15, now);
            for (int channel = 0; channel < 3; channel++) {
                assertTrue(now[channel] <= previous[channel] && now[channel] >= AirWater.FLOOR);
            }
            assertTrue(now[0] <= now[1] && now[1] <= now[2]);
            previous = now;
        }
        var moving = AirWater.turbidity(1, 0, 0, 0, 1);
        assertTrue(moving > AirWater.turbidity(1, 0, 0, 0, 0));
        assertEquals(10, AirWater.end(96, moving));
        assertEquals(6, AirWater.end(6, moving));
        assertEquals(1, AirWater.specks(moving));
        assertTrue(AirWater.specks(0) < 1);
    }

    @Test void quicksilverSplashesOnTheHighestCrossedSurface() {
        var drop = new QuicksilverDropFall(64);
        var result = drop.tick(new QuicksilverDropFall.World() {
            public double solidTop(double from, double to) { return 63.95; }
            public double quicksilverSurface(double from, double to) { return 63.98; }
        });
        assertEquals(QuicksilverDropFall.Kind.POOL, result.kind());
        assertEquals(63.98, result.y());
    }

    @Test void coldGlintsNeedOpenAirAndStopUnderWaterOrInWind() {
        var state = new Air.State();
        state.temperature = -.3f;
        state.skyOpen = true;
        assertTrue(ColdAir.glittering(state));
        state.underwater = true;
        assertFalse(ColdAir.glittering(state));
        state.underwater = false;
        state.wind = .1;
        assertFalse(ColdAir.glittering(state));
    }

    @Test void rainbowAndIceHaloKeepAngleAndOrientationAtZenith() {
        for (double radius : new double[]{RainbowGeometry.RADIUS, Math.toRadians(ColdAir.HALO)}) {
            for (int i = 0; i < 32; i++) {
                var ray = RainbowGeometry.direction(0, 1, 0, i * Math.PI / 16, radius);
                var out = RainbowGeometry.outward(0, 1, 0, ray[0], ray[1], ray[2]);
                assertEquals(Math.cos(radius), ray[1], 1e-9);
                assertEquals(0, out[0] * ray[0] + out[1] * ray[1] + out[2] * ray[2], 1e-9);
                assertTrue(out[1] < 0);
            }
        }
        assertEquals(0, RainbowGeometry.brightness(1));
        assertEquals(0, RainbowGeometry.brightness(0));
        assertTrue(RainbowGeometry.brightness(.1) > 0);
    }

    @Test void precipitationDescendsAndFollowsTheWind() {
        var rain = LocalPrecipitationWind.rain(.4, -.2);
        var hail = LocalPrecipitationWind.hail(.4, -.2, 0);
        var snow = LocalPrecipitationWind.snow(.4, -.2, 0);
        for (var drift : new LocalPrecipitationWind.Drift[]{rain, hail, snow}) {
            assertTrue(drift.x() > 0);
            assertEquals(drift.x(), -2 * drift.z(), 1e-8);
        }
        assertTrue(LocalPrecipitationWind.rainFall(.5) < 0);
        assertTrue(LocalPrecipitationWind.blizzardMotion(.4, -.2, 0, .5).y() < 0);
    }

    @Test void debrisStaysSmallAtTheEyeAndBoundedAtDistance() {
        assertEquals(.04, FunnelGeometryE.particleHalfCap(0));
        assertTrue(FunnelGeometryE.particleHalfCap(2) < .2);
        assertEquals(6, FunnelGeometryE.particleHalfCap(200));
    }
}

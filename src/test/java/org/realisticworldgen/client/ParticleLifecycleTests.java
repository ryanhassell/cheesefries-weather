package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.particle.v1.FabricSpriteSet;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;
import net.minecraft.util.ARGB;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.lang.reflect.Proxy;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

/** Exercise the paired World Generator providers without a world or camera. */
class ParticleLifecycleTests {
    // These ticks only retain or swap sprite references. Fail on unexpected atlas access.
    private static final FabricSpriteSet SPRITES = (FabricSpriteSet) Proxy.newProxyInstance(
            FabricSpriteSet.class.getClassLoader(), new Class<?>[]{FabricSpriteSet.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "first", "get" -> null;
                default -> throw new AssertionError(method);
            });

    @Test @Tag("wg-followup") void auroraTroughCannotWrapToOpaque() throws Exception {
        var particle = AuroraParticle.provider(SPRITES)
                .createParticle(null, null, 0, 100, 0, .3, .8, 0, RandomSource.create(42));
        var alpha = SingleQuadParticle.class.getDeclaredField("alpha");
        alpha.setAccessible(true);
        for (int age = 1; age <= particle.getLifetime(); age++) {
            particle.tick();
            float value = alpha.getFloat(particle);
            int packed = ARGB.colorFromFloat(value, 1, 1, 1) >>> 24;
            assertTrue(value >= 0 && packed <= 87, "age " + age + " alpha " + value + " packed " + packed);
        }
    }

    @Test @Tag("wg-followup") void cliffSprayNeverInflatesLikeBreath() throws Exception {
        var factory = AirPuffParticle.class.getDeclaredMethod("foam", FabricSpriteSet.class);
        var provider = (ParticleProvider<?>) factory.invoke(null, SPRITES);
        var spray = (SingleQuadParticle) provider.createParticle(null, null, 0, 64, 0, 0, 1, 0, RandomSource.create(42));
        assertTrue(spray.getLifetime() <= 36);
        for (int tick = 0; tick < spray.getLifetime(); tick++) {
            spray.tick();
            assertTrue(spray.getQuadSize(.5f) < .8f);
        }
    }

    @TestFactory List<DynamicTest> particleLifetimes() throws ReflectiveOperationException {
        // The three data slots carry velocity or emitter-specific parameters such as strength and layer.
        return List.of(
                sample("breath", AirPuffParticle.provider(SPRITES), .03, .015, -.01),
                sample("sea_foam", foamProvider(), .03, .02, 0),
                sample("ripple", RippleParticle.provider(SPRITES), 0, .5, 0),
                sample("blow", BlowParticle.provider(SPRITES), .03, .09, .01),
                sample("bioluminescent_spark", BioluminescenceParticle.spark(SPRITES), .01, .004, -.01),
                sample("quicksilver_splash", QuicksilverDropParticle.provider(
                        QuicksilverDropParticle.Stage.SPLASH, SPRITES), 0, 0, 0),
                sample("pollen", DriftParticle.pollen(SPRITES), .012, .6, -.01),
                sample("seed_fluff", DriftParticle.fluff(SPRITES), .012, .6, -.01),
                sample("midge (dispersed swarm)", SwarmParticle.midge(SPRITES), 0, .5, 1),
                sample("wisp", WispParticle.provider(SPRITES), .01, .5, 0),
                sample("ember", EmberParticle.provider(SPRITES), .02, .8, -.01),
                sample("shimmer", HazeParticle.shimmer(SPRITES), .01, .8, -.01),
                sample("fog", HazeParticle.fog(SPRITES), .04, .7, -.01),
                sample("sun_haze", SunHazeParticle.provider(SPRITES), .01, .6, 0),
                sample("sunbeam", SunbeamParticle.provider(SPRITES), .1, -.5, .2),
                sample("aurora", AuroraParticle.provider(SPRITES), .3, .8, 0),
                sample("bird", SkeinParticle.provider(SPRITES), .14, .4, -.05),
                sample("storm_cloud", StormCloudParticle.provider(SPRITES),
                        .03, StormCloudAppearance.encode(.5, 1, .8), .01),
                sample("bolt (near)", BoltParticle.provider(SPRITES), 0, 1, 0),
                sample("bolt (distant)", BoltParticle.provider(SPRITES), 2, 1, 0),
                sample("ash", AshParticle.falling(SPRITES), .03, -.03, .01),
                sample("ash_bed", AshParticle.bed(SPRITES), 0, .6, 0),
                sample("ash_billow", AshBillowParticle.cold(SPRITES), .03, 2, .01),
                sample("ash_billow_lit", AshBillowParticle.lit(SPRITES), .03, 2, .01),
                sample("lava_spatter", LavaSpatterParticle.provider(SPRITES), .04, .3, -.05),
                sample("volcanic_haze", VolcanicHazeParticle.provider(SPRITES), 0, .7, 0));
    }

    private static ParticleProvider<?> foamProvider() throws ReflectiveOperationException {
        try {
            return (ParticleProvider<?>) AirPuffParticle.class.getDeclaredMethod("foam", FabricSpriteSet.class)
                    .invoke(null, SPRITES);
        } catch (NoSuchMethodException preview) {
            // PlanetClient in 4e5f54a registers the breath provider for both.
            return AirPuffParticle.provider(SPRITES);
        }
    }

    @TestFactory List<DynamicTest> worldDependentParticleBirths() {
        // The next tick requires a real collision or block/fluid query.
        return List.of(
                birth("glow_worm_drip_hang", GlowWormDripParticle.provider(GlowWormDripParticle.Stage.HANG, SPRITES)),
                birth("glow_worm_drip_fall", GlowWormDripParticle.provider(GlowWormDripParticle.Stage.FALL, SPRITES)),
                birth("glow_worm_drip_land", GlowWormDripParticle.provider(GlowWormDripParticle.Stage.LAND, SPRITES)),
                birth("quicksilver_drop", QuicksilverDropParticle.provider(QuicksilverDropParticle.Stage.FALL, SPRITES)),
                birth("alkali_fly", AlkaliFlyParticle.provider(SPRITES)),
                birth("sulfur_steam", SulfurSteamParticle.provider(SPRITES)),
                birth("spring_steam", SpringSteamParticle.provider(SPRITES)),
                birth("geyser_spray", GeyserSprayParticle.provider(SPRITES)),
                birth("vent_smoke", VentSmokeParticle.provider(SPRITES)),
                birth("vent_shimmer", VentShimmerParticle.provider(SPRITES)),
                birth("bioluminescence", BioluminescenceParticle.provider(SPRITES)),
                birth("wood_chip", ChipParticle.provider(SPRITES)));
    }

    private static DynamicTest birth(String id, ParticleProvider<SimpleParticleType> provider) {
        return dynamicTest(id, () -> {
            var p = assertInstanceOf(SingleQuadParticle.class,
                    provider.createParticle(null, null, .5, 64, .5, 0, .03, 0, RandomSource.create(42)));
            assertTrue(p.isAlive() && p.getLifetime() > 0);
            assertTrue(Float.isFinite(p.getQuadSize(0)) && p.getQuadSize(0) > 0);
        });
    }

    private static DynamicTest sample(String id, ParticleProvider<?> provider,
                                      double dx, double dy, double dz) {
        return dynamicTest(id, () -> {
            var particle = assertInstanceOf(SingleQuadParticle.class,
                    provider.createParticle(null, null, .5, 64, .5, dx, dy, dz, RandomSource.create(42L)));
            assertTrue(particle.isAlive(), "removed at birth");
            int lifetime = particle.getLifetime();
            assertTrue(lifetime > 0 && lifetime < 10_000, "invalid or unbounded lifetime");
            var alpha = SingleQuadParticle.class.getDeclaredField("alpha");
            alpha.setAccessible(true);
            boolean hadSize = false;
            // Expiry runs on the tick after the last live age. A dispersed swarm can retire earlier.
            for (int tick = 0; tick <= lifetime && particle.isAlive(); tick++) {
                float size = particle.getQuadSize(.5f);
                assertTrue(Float.isFinite(size) && size >= 0, "invalid quad size");
                float opacity = alpha.getFloat(particle);
                assertTrue(Float.isFinite(opacity) && opacity <= 1, "invalid opacity");
                // The paired jar regression above checks aurora's known negative trough separately.
                if (!(particle instanceof AuroraParticle)) assertTrue(opacity >= 0, "negative opacity");
                hadSize |= size > 0;
                var box = particle.getBoundingBox();
                assertTrue(Double.isFinite(box.minX) && Double.isFinite(box.minY) && Double.isFinite(box.minZ)
                        && Double.isFinite(box.maxX) && Double.isFinite(box.maxY) && Double.isFinite(box.maxZ),
                        "invalid particle position");
                particle.tick();
            }
            assertTrue(hadSize, "quad stayed at zero size");
            assertFalse(particle.isAlive(), "survived declared lifetime");
        });
    }
}

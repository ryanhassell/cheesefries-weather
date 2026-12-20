package org.realisticworldgen.client;

import net.minecraft.server.level.ParticleStatus;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.VolcanicDepthsAmbience.Cell;
import org.realisticworldgen.client.VolcanicDepthsAmbience.Sampler;
import org.realisticworldgen.fabric.VolcanoStatesPayload;
import org.realisticworldgen.planet.VolcanoClock;
import org.realisticworldgen.planet.Volcanoes;
import org.realisticworldgen.planet.WeatherEventState;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Headless checks at the point where emitters request or spend their share, before vanilla culling. */
class EmitterBudgetTests {
    @Test void fractionalBidsThinWithoutStarvingOrRoundingEveryEmitterUp() {
        var rng = RandomSource.create(243);
        int draws = 16_384;
        for (double share : new double[]{0, .05, .25, .5, 1, 2.4, 8}) {
            int spent = 0;
            for (int i = 0; i < draws; i++) {
                int count = AirBudget.count(rng, share);
                assertTrue(count >= Math.floor(share) && count <= Math.ceil(share));
                spent += count;
            }
            assertEquals(share, spent / (double) draws, .02);
        }
    }

    @Test void blizzardAndHailRespectTheSettingEvenWithNegativeSpawnKeys() {
        int snow = 0, hail = 0;
        for (long key = -150; key < 150; key++) {
            assertTrue(LocalSnow.allowed(ParticleStatus.ALL, key));
            assertTrue(LocalHail.allowed(ParticleStatus.ALL, key));
            assertFalse(LocalSnow.allowed(ParticleStatus.MINIMAL, key));
            assertFalse(LocalHail.allowed(ParticleStatus.MINIMAL, key));
            if (LocalSnow.allowed(ParticleStatus.DECREASED, key)) snow++;
            if (LocalHail.allowed(ParticleStatus.DECREASED, key)) hail++;
        }
        assertEquals(200, snow);
        assertEquals(200, hail);
    }

    @Test void noPrecipitationFromUnloadedColumnsOrBelowRoofs() {
        for (boolean loaded : new boolean[]{false, true}) {
            for (double y : new double[]{63.999, 64, 65, Double.NaN, Double.POSITIVE_INFINITY}) {
                boolean visible = loaded && (y == 64 || y == 65);
                assertEquals(visible, LocalRain.candidateVisible(loaded, 64, y));
                assertEquals(visible, LocalSnow.candidateVisible(loaded, 64, y));
                assertEquals(visible, LocalHail.candidateVisible(loaded, 64, y));
            }
        }
    }

    @Test void submergedCameraSuppressesAboveWaterBidsBeforeTerrainProbes() {
        var state = new Air.State();
        state.underwater = state.skyOpen = state.sunUp = true;
        state.temperature = -.3f;
        state.sunY = .3;
        state.night = .95f;
        state.front = 1;
        state.season = .625f;
        var effects = List.<AirEffect>of(new AfterRain(), new RainCurtain(), new Catchment(),
                new AshFall(), new HeatAir(), new ColdAir(), new Aurora(), new IceHalo(),
                new SunShafts(), new Rainbows(), new Skeins());
        for (float rain : new float[]{.5f, 0}) {
            state.rain = rain;
            for (var effect : effects) assertEquals(0, effect.want(state), effect.name());
            assertFalse(LocalSnow.visible(true, 1, state.underwater));
            state.time++;
        }
    }

    @Test void activeFountainsShareOneCapAndDoNotSurviveCoolingOrADimensionChange() {
        var state = new Air.State();
        state.time = EruptionShow.RAMP;
        var fountains = new LavaFountain();
        var entries = List.of(vent(40), vent(20), vent(30), vent(10));
        var nearest = EruptionShow.shown(entries, 0, 0, state.time);
        assertEquals(List.of(vent(10), vent(20), vent(30)), nearest);
        // The headless emitter has no level, so its initial dimension key is the empty string.
        try {
            VolcanoStates.receive(new VolcanoStatesPayload.States("", entries));
            double bid = fountains.want(state);
            assertTrue(bid > 0 && bid <= fountains.cap());
            VolcanoStates.receive(new VolcanoStatesPayload.States("other", entries));
            assertEquals(0, fountains.want(state));
            var cooling = new VolcanoStatesPayload.Entry(1, 0, 64, 0, 80, Volcanoes.Kind.SHIELD,
                    VolcanoClock.State.COOLING, VolcanoClock.Style.HAWAIIAN, state.time);
            VolcanoStates.receive(new VolcanoStatesPayload.States("", List.of(cooling)));
            assertTrue(fountains.want(state) > 0);
            state.time += EruptionShow.FOUNTAIN_TAIL;
            assertEquals(0, fountains.want(state));
            assertFalse(EruptionShow.plume(cooling, state.time).none(), "ash can outlast the fountain");
        } finally {
            VolcanoStates.forget();
        }
    }

    private static VolcanoStatesPayload.Entry vent(int x) {
        return new VolcanoStatesPayload.Entry(x, x, 64, 0, 320, Volcanoes.Kind.SHIELD,
                VolcanoClock.State.ERUPTING, VolcanoClock.Style.HAWAIIAN, 0);
    }

    /** A volcanic half-space at x >= 0 counts requests before any visual provider gets involved. */
    private static final class Cave implements VolcanicDepthsAmbience.Probe, VolcanicDepthsAmbience.Sink {
        Cell material;
        int cells, embers, spatter, steam, shimmer;
        boolean open;
        public boolean volcanic(int x, int y, int z) { return x >= 0; }
        public Cell cell(int x, int y, int z) {
            assertTrue(x >= 0, "sampled outside the volcanic biome");
            cells++;
            return material;
        }
        public int openFace(int x, int y, int z, int from) { return open ? from : -1; }
        public void ember(double x,double y,double z,double dx,double dy,double dz) { embers++; }
        public void spatter(double x,double y,double z,double dx,double dy,double dz) { spatter++; }
        public void steam(double x,double y,double z,double dx,double dy,double dz) { steam++; }
        public void shimmer(double x,double y,double z,double dx,double dy,double dz) { shimmer++; }

        void sample(Sampler sampler, RandomSource rng, Cell material, int steps) {
            this.material = material;
            for (int i = 0; i < steps; i++) {
                int before = cells;
                int reads = sampler.step(this, rng, 0, -40, 0, this);
                assertEquals(cells - before, reads);
                assertTrue(reads <= VolcanicDepthsAmbience.CELLS);
            }
        }
    }

    @Test void volcanicSamplingRespectsBiomeBoundaryAndEachSourceRate() {
        var sampler = new Sampler();
        var cave = new Cave();
        var rng = RandomSource.create(243);
        cave.sample(sampler, rng, Cell.LAVA_SURFACE, 2048);
        assertEquals(1.0 / 3, (double) cave.embers / cave.cells, .04);
        assertEquals(.1, (double) cave.spatter / cave.cells, .025);
        assertEquals(0, cave.steam);
        int before = cave.cells;
        cave.sample(sampler, rng, Cell.BOILING_SURFACE, 64);
        assertEquals(cave.cells - before, cave.steam);
        cave.sample(sampler, rng, Cell.MAGMA_FACE, 64);
        assertEquals(0, cave.shimmer);
        cave.open = true;
        before = cave.cells;
        cave.sample(sampler, rng, Cell.MAGMA_FACE, 2048);
        assertEquals(1.0 / 6, (double) cave.shimmer / (cave.cells - before), .03);
    }

    @Test void volcanicProbeForgetsBothSurfaceHeightsOnExitTimeoutOrDisconnect() {
        var sampler = new Sampler();
        var cave = new Cave();
        var rng = RandomSource.create(243);
        for (String change : List.of("exit", "timeout", "disconnect")) {
            cave.sample(sampler, rng, Cell.LAVA_SURFACE, 16);
            cave.sample(sampler, rng, Cell.BOILING_SURFACE, 16);
            assertTrue(sampler.remembersLava() && sampler.remembersBoil());
            switch (change) {
                case "exit" -> assertEquals(0, sampler.step(cave, rng, -1, -40, 0, cave));
                case "timeout" -> cave.sample(sampler, rng, Cell.NONE, VolcanicDepthsAmbience.MEMORY);
                case "disconnect" -> sampler.forget();
            }
            assertFalse(sampler.remembersLava(), change);
            assertFalse(sampler.remembersBoil(), change);
        }
    }

    @Test @Tag("wg-followup") void aPortalClearsBothTheEasedDustAndItsEmitterBeforeAnotherSurvey() throws Exception {
        var state = new Air.State();
        var begin = Air.State.class.getDeclaredMethod("beginLevel", Object.class, Object.class);
        var tick = AirSky.class.getDeclaredMethod("tickEventFog",
                WeatherEventState.class, boolean.class, boolean.class, boolean.class);
        Object desert = new Object();
        try {
            SandLook.set(new SandLook.Wall(0, 0, 0, 0, 1, 0, 64, 1, 1, 1, 1), 0);
            tick.invoke(null, null, false, false, true);
            begin.invoke(state, desert, desert);
            assertTrue(AirSky.eventDust() > 0);
            begin.invoke(state, desert, new Object());
            assertNull(SandLook.wall());
            assertEquals(0, AirSky.eventDust());
            tick.invoke(null, null, false, false, true);
            assertEquals(0, AirSky.eventDust());
        } finally {
            AirSky.forget();
        }
    }
}

package org.realisticworldgen.client;

import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.ParticleScene.*;

class ParticleLookupTests {
    private final ParticleScene scene = new ParticleScene();
    @AfterEach void releaseScene() { scene.close(); }

    private SingleQuadParticle silt() throws Exception {
        return scene.spawn(SiltParticle.class, "provider", 64.1, .022, .01, 0);
    }

    private static void assertTint(SingleQuadParticle p, int rgb, float lift) throws Exception {
        for (int channel = 0; channel < 3; channel++) {
            float base = (rgb >> (16 - 8 * channel) & 255) / 255f;
            float expected = base + (1 - base) * lift;
            if (lift == .30f && channel == 0) expected = Math.min(1, expected + .02f);
            if (lift == .30f && channel == 2) expected = base + (1 - base) * .26f;
            assertEquals(expected, value(p, List.of("rCol", "gCol", "bCol").get(channel)), 1e-6);
        }
    }

    @Test void siltReadsTheFirstBedIncludingWaterloggedStone() throws Exception {
        for (int depth = 1; depth <= 5; depth++) {
            int bed = 64 - depth;
            scene.sample = pos -> pos.getY() > bed ? WATER : new Cell(false, true, MapColor.STONE, .875f);
            scene.reads.clear();
            scene.tints.clear();
            var p = silt();
            assertTint(p, MapColor.STONE.col, .30f);
            assertEquals(depth + 1, scene.reads.size());
            assertEquals(List.of(new BlockPos(-1, bed, 2)), scene.tints);
        }
    }

    @Test void siltUsesNeutralFallbackAndChecksImmersionEverySixTicks() throws Exception {
        scene.sample = pos -> pos.getY() == 64 ? WATER : new Cell(false, true, MapColor.NONE, 0);
        var p = silt();
        assertTint(p, 0x9a8e7a, .30f);
        double x = p.getBoundingBox().minX;
        for (int i = 0; i < 6; i++) p.tick();
        assertTrue(p.isAlive() && p.getBoundingBox().minX > x);
        scene.sample = pos -> AIR;
        for (int i = 0; i < 6; i++) p.tick();
        assertFalse(p.isAlive());
    }

    @Test void groundGrainAndPuffRespectSearchDepthAndFallback() throws Exception {
        for (String kind : List.of("grain", "puff")) for (int down : new int[]{0, 1, 26, 27}) {
            int bed = 63 - down;
            scene.reads.clear();
            scene.sample = pos -> pos.getY() == bed ? new Cell(false, true, MapColor.DIRT, 0) : AIR;
            var p = scene.spawn(GroundParticle.class, kind, 64.05, .01, .03, 0);
            assertEquals(new BlockPos(-1, 63, 2), scene.reads.getFirst());
            assertEquals(1 + Math.min(down, 26), scene.reads.size());
            assertTint(p, down < 27 ? MapColor.DIRT.col : 0xa89880, kind.equals("grain") ? .12f : .26f);
            expire(p);
        }
    }

    @Test void registeredFragmentAtTheWaterBoundary() throws Exception {
        scene.sample = pos -> pos.getY() <= 64 ? WATER : AIR;
        var factory = ParticleAssetsTests.provider("FRAGMENT");
        var source = Class.forName(factory.getOwner().replace('/', '.'));
        var grain = scene.spawn(source, factory.getName(), 65.3, .05, .15, 0);
        var color = rgb(grain);
        System.out.printf("Fragment via %s.%s over water %s, tints %s%n",
                source.getSimpleName(), factory.getName(), color, scene.tints);
        expire(grain);
        EffectProbe.check(!scene.tints.contains(new BlockPos(-1, 64, 2)), "shell or comb sampled water as ground");
    }

    @Test void deepColumnHasNoBedWithinSiltRange() throws Exception {
        scene.sample = pos -> WATER;
        var bed = silt();
        System.out.printf("Water RGB %06x, silt over deep water %s, tints %s%n",
                MapColor.WATER.col, rgb(bed), scene.tints);
        assertTrue(scene.reads.size() <= SiltParticle.BED_SEARCH + 1);
        if (scene.tints.isEmpty()) assertTint(bed, 0x9a8e7a, .30f);
        expire(bed);
        EffectProbe.check(scene.tints.isEmpty(), "deep silt sampled water as the streambed");
    }

    private static String rgb(SingleQuadParticle p) throws Exception {
        return String.format("%02x%02x%02x", Math.round(value(p, "rCol") * 255),
                Math.round(value(p, "gCol") * 255), Math.round(value(p, "bCol") * 255));
    }

    static void expire(SingleQuadParticle p) throws Exception {
        int life = p.getLifetime();
        assertTrue(life > 0 && life < 1000);
        for (int tick = 0; tick <= life && p.isAlive(); tick++) {
            float alpha = value(p, "alpha");
            assertTrue(alpha >= 0 && alpha <= 1);
            assertTrue(p.getQuadSize(0) >= 0 && Float.isFinite(p.getQuadSize(0)));
            p.tick();
        }
        assertFalse(p.isAlive());
    }

    @Test void floatingWoodFollowsCalibratedCurrentInSourceWaterOnly() throws Exception {
        scene.river = new Vec3(.1, 0, 0);
        scene.flow = new Vec3(-1, 0, 0);
        for (var cell : List.of(WATER, new Cell(false, false, MapColor.WATER, .5f))) {
            scene.sample = pos -> cell;
            var p = scene.spawn(ChipParticle.class, "provider", 64.4, 0, 0, 0);
            double x = p.getBoundingBox().minX;
            p.tick();
            assertEquals(cell == WATER ? .02 : -.035, p.getBoundingBox().minX - x, 1e-6);
            assertEquals(91, p.getLifetime());
            expire(p);
        }
    }
}

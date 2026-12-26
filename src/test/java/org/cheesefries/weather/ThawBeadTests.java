package org.cheesefries.weather;

import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.level.material.FogType;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.IceSheetPolicy;
import org.realisticworldgen.fabric.IceSheetSavedData;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.IceSheetPolicy.Change.*;

class ThawBeadTests {
    @Test void onlyTheLastLayerReleasesThePlantAfterSustainedWarmth() {
        var two = new IceSheetSavedData.Entry(0, 2, Long.MAX_VALUE, 0, 0);
        var melt = IceSheetPolicy.advance(two, 400, false, 5, 300);
        assertEquals(MELT, melt.change());
        assertEquals(1, melt.layers());
        var last = new IceSheetSavedData.Entry(0, melt.layers(), melt.nextGrowthTick(),
                melt.warmSinceTick(), melt.lastObservedTick());
        assertEquals(NONE, IceSheetPolicy.advance(last, 799, false, 5, 300).change());
        assertEquals(NONE, IceSheetPolicy.advance(last, 800, false, -1, 300).change());
        assertEquals(NONE, IceSheetPolicy.advance(last, 800, true, -1, 300).change());
        assertEquals(THAW_TO_PUDDLE, IceSheetPolicy.advance(last, 800, false, 5, 300).change());
    }

    @Test void rejectsSubmersionDistanceAndMinimalBeforeSurvey() {
        var bead = new ThawBead();
        for (var hidden : new FogType[]{FogType.WATER, FogType.POWDER_SNOW, FogType.LAVA})
            assertFalse(bead.survey(11, 4, ParticleStatus.ALL, hidden));
        assertFalse(bead.survey(11, 4, ParticleStatus.MINIMAL, FogType.NONE));
        assertFalse(bead.survey(11, 64.01, ParticleStatus.ALL, FogType.NONE));
        assertFalse(bead.survey(11, Double.NaN, ParticleStatus.ALL, FogType.NONE));
        assertTrue(bead.survey(11, 64, ParticleStatus.DECREASED, FogType.ATMOSPHERIC));
    }

    @Test void oneSurveyPerTickAndOneDropPerBurstWithoutQueuedEmissions() {
        var bead = new ThawBead();
        assertTrue(bead.survey(50, 4, ParticleStatus.ALL, FogType.NONE));
        for (int i = 0; i < 32; i++) assertFalse(bead.survey(50, 4, ParticleStatus.ALL, FogType.NONE));
        // Sheltered candidates spend the survey, but do not claim the drop.
        assertTrue(bead.survey(51, 4, ParticleStatus.ALL, FogType.NONE));
        bead.emitted();
        for (int i = 51; i < 111; i++) assertFalse(bead.survey(i, 4, ParticleStatus.ALL, FogType.NONE));
        assertTrue(new ThawBead().survey(52, 4, ParticleStatus.ALL, FogType.NONE));
        assertTrue(bead.survey(111, 4, ParticleStatus.ALL, FogType.NONE));
    }
}

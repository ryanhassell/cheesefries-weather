package org.cheesefries.weather;

import net.minecraft.world.level.block.sounds.BlockSoundSets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MetalRoofTests {
    @Test void dryMetalAndCopperOnly() {
        for (var key : java.util.List.of(BlockSoundSets.IRON,
                BlockSoundSets.COPPER, BlockSoundSets.COPPER_GRATE)) {
            assertTrue(MetalRoof.applies(key, false, true));
            assertFalse(MetalRoof.applies(key, false, false));
        }
        for (var key : java.util.List.of(BlockSoundSets.METAL, BlockSoundSets.STONE, BlockSoundSets.ICE, BlockSoundSets.GLASS,
                BlockSoundSets.SNOW, BlockSoundSets.WOOD, BlockSoundSets.GRASS))
            assertFalse(MetalRoof.applies(key, false, true));
        assertFalse(MetalRoof.applies(null, false, true));
        assertTrue(MetalRoof.applies(BlockSoundSets.METAL, true, true));
        assertFalse(MetalRoof.applies(BlockSoundSets.METAL, true, false));
    }

    @Test void changingPanelsCannotRetriggerWhileTheTapIsPlaying() {
        var world = new Object();
        var a = new MetalRoof();
        var b = new MetalRoof();
        assertTrue(a.due(world, 400, -15.01));
        assertTrue(b.due(world, 400, -15.01));
        for (int t = 400; t < 421; t++) assertFalse(a.due(world, t, 0));
        assertTrue(a.due(world, 421, 0));
        assertFalse(a.due(world, 432, 0));
        assertTrue(a.due(world, 433, 0));
        assertTrue(a.due(new Object(), 433, 0));
        assertTrue(b.due(world, 399, 0));
        assertFalse(b.due(world, 399, 0));
    }

    @Test void softAndLowerThanAHelmetHit() {
        assertTrue(MetalRoof.VOLUME > 0 && MetalRoof.VOLUME < .25F);
        for (int i = -500; i < 500; i++) {
            float pitch = MetalRoof.pitch(i / 100.0);
            assertTrue(pitch <= 1.06F && .52 * 20 / pitch < 12);
        }
    }
}

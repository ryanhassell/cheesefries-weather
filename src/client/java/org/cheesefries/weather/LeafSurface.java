package org.cheesefries.weather;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.client.AirBudget;

public final class LeafSurface {
    private LeafSurface() {}

    public static boolean loaded(ClientLevel level, double x, double z) {
        // In 26.3 ClientLevel.hasChunk always returns true. The cache checks the
        // requested coordinates and returns false for a missing or replaced chunk.
        return level.getChunkSource().hasChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
    }

    public static boolean stillLoaded(ClientLevel level, double oldX, double oldZ, double x, double z) {
        if (SectionPos.blockToSectionCoord(oldX) == SectionPos.blockToSectionCoord(x)
                && SectionPos.blockToSectionCoord(oldZ) == SectionPos.blockToSectionCoord(z)) return true;
        return loaded(level, x, z);
    }

    public static float cameraFade(double x, double y, double z, double near, double far) {
        var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        if (camera == null || !camera.isInitialized()) return 1;
        double squared = camera.position().distanceToSqr(x, y, z);
        if (squared <= near * near) return 1;
        if (squared >= far * far) return 0;
        return (float) AirBudget.fade(Math.sqrt(squared), near, far);
    }

    // Layered snow collides one layer below its visible surface. Powder snow lets
    // particles pass through the whole block. Test only the cell containing the leaf.
    public static boolean snow(BlockState state, BlockGetter level, BlockPos pos, double y) {
        return state.is(Blocks.POWDER_SNOW) || state.is(Blocks.SNOW)
                && y <= pos.getY() + state.getShape(level, pos).max(Direction.Axis.Y);
    }
}

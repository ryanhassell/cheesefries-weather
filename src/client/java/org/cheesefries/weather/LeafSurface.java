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
    // particles pass through the whole block.
    public static boolean snow(BlockState state, BlockGetter level, BlockPos pos, double y) {
        return y <= snowHeight(state, level, pos);
    }

    private static double snowHeight(BlockState state, BlockGetter level, BlockPos pos) {
        if (state.is(Blocks.POWDER_SNOW)) return pos.getY() + 1;
        return state.is(Blocks.SNOW) ? pos.getY() + state.getShape(level, pos).max(Direction.Axis.Y)
                : Double.NEGATIVE_INFINITY;
    }

    public static double stopHeight(BlockState state, BlockGetter level, BlockPos pos) {
        if (state.isAir()) return Double.NEGATIVE_INFINITY;
        var fluid = state.getFluidState();
        return fluid.isEmpty() ? snowHeight(state, level, pos) : pos.getY() + fluid.getHeight(level, pos);
    }

    // First crossing of either horizontal face, including negative coordinates.
    public static double exitHeight(double x0, double y0, double z0, double x, double y, double z) {
        double t = Math.min(exitFraction(x0, x), exitFraction(z0, z));
        return y0 + (y - y0) * t;
    }

    // A crown leaf travels less than one block per axis. Crossing both faces in a
    // tick can put one other column between the already checked endpoints.
    public static boolean blockedBetween(ClientLevel level, double x0, double y0, double z0,
                                         double x, double y, double z) {
        double tx = exitFraction(x0, x), tz = exitFraction(z0, z);
        if (Math.abs(tx - tz) <= 1e-9) return false; // Exact corner, no intervening column.
        double mx = tx < tz ? x : x0, mz = tz < tx ? z : z0;
        // Only at a chunk corner can this be a third chunk.
        if (SectionPos.blockToSectionCoord(x0) != SectionPos.blockToSectionCoord(x)
                && SectionPos.blockToSectionCoord(z0) != SectionPos.blockToSectionCoord(z)
                && !loaded(level, mx, mz)) return true;
        // The leaf descends throughout the step. Check its lowest point in this
        // column, including contact exactly at the top of a full snow layer.
        double exit = y0 + (y - y0) * Math.max(tx, tz);
        var pos = BlockPos.containing(mx, Math.nextDown(exit), mz);
        return exit <= stopHeight(level.getBlockState(pos), level, pos);
    }

    private static double exitFraction(double from, double to) {
        double cell = Math.floor(from);
        if (to >= cell + 1) return (cell + 1 - from) / (to - from);
        if (to < cell) return (cell - from) / (to - from);
        return 1;
    }
}

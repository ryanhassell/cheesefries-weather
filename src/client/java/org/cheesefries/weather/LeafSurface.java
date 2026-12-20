package org.cheesefries.weather;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class LeafSurface {
    private LeafSurface() {}

    // Layered snow collides one layer below its visible surface. Powder snow lets
    // particles pass through the whole block. Test only the cell containing the leaf.
    public static boolean snow(BlockState state, BlockGetter level, BlockPos pos, double y) {
        return state.is(Blocks.POWDER_SNOW) || state.is(Blocks.SNOW)
                && y <= pos.getY() + state.getShape(level, pos).max(Direction.Axis.Y);
    }
}

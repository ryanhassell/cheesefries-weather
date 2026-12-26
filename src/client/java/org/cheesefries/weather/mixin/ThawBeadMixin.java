package org.cheesefries.weather.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.cheesefries.weather.ThawBead;
import org.realisticworldgen.fabric.PuddleloggedVegetationBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ThawBeadMixin {
    @Unique private final ThawBead cheesefries$thaw = new ThawBead();

    // Level.setBlock supplies the previous state and the committed replacement.
    // A chunk arriving with already exposed plants has no such transition.
    @Inject(method = "sendBlockUpdated", at = @At("TAIL"), require = 1, allow = 1)
    private void cheesefries$thaw(BlockPos pos, BlockState before, BlockState after, int flags, CallbackInfo ci) {
        // Both server delta handlers use 19 in 26.4.1. A local BlockItem prediction
        // replacing the cover with an identical plant uses 11 and can still be rejected.
        if (flags == (Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE)
                && before.getBlock() instanceof PuddleloggedVegetationBlock) {
            cheesefries$thaw.changed((ClientLevel) (Object) this, pos, before, after);
        }
    }
}

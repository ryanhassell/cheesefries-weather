package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.cheesefries.weather.MetalRoof;
import org.realisticworldgen.client.Air;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Mixin(targets = "org.realisticworldgen.client.LocalHail")
abstract class MetalRoofMixin {
    @Unique private final MetalRoof cheesefries$roof = new MetalRoof();
    @Unique private boolean cheesefries$metal;

    // LocalHail already verified the local shower, loaded column and roof reach.
    // This read dominates every roof impact, even on the first tick after travel.
    @ModifyExpressionValue(method = "roofHits", require = 1, allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState cheesefries$material(BlockState roof) {
        cheesefries$metal = MetalRoof.applies(roof.getSounds().orElse(null), roof.is(Blocks.GOLD_BLOCK),
                roof.getFluidState().isEmpty());
        return roof;
    }

    @WrapWithCondition(method = "roofHits", require = 1, allow = 1, at = @At(value = "INVOKE",
            target = "Lorg/realisticworldgen/client/LocalHail;play(Lorg/realisticworldgen/client/Air$State;Lorg/realisticworldgen/client/HailAudio$Hit;DDD)V"))
    private boolean cheesefries$roofTap(Air.State s, @Coerce Object hit, double x, double y, double z) {
        if (!cheesefries$metal) return true;
        if (cheesefries$roof.due(s.level, s.time, x)) {
            s.level.playLocalSound(x, y, z, MetalRoof.TAP, SoundSource.WEATHER, MetalRoof.VOLUME, MetalRoof.pitch(z), false);
        } else {
            // ClientLevel.playLocalSound normally takes one seed from the same level RNG.
            s.random.nextLong();
        }
        return false;
    }
}

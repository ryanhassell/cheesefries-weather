package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.entity.animal.fish.Salmon;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.cheesefries.weather.SalmonSightings;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.ParticleSettings;
import org.realisticworldgen.fabric.AtmosphereContent;
import org.realisticworldgen.fabric.RiverFlow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

/** Carry the existing salmon re-entry ring with its landing column. */
@Mixin(targets = "org.realisticworldgen.client.SalmonThrows")
abstract class SalmonLandingMixin {
    @Unique private final SalmonSightings cheesefries$sightings = new SalmonSightings();

    // Keep the following was.put so even a rejected transition seeds the next observation.
    @ModifyExpressionValue(method = "want", require = 1, allow = 1, at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/ints/Int2ByteOpenHashMap;containsKey(I)Z"))
    private boolean cheesefries$continuous(boolean known, Air.State state, @Local Salmon fish) {
        return !fish.isRemoved() && cheesefries$sightings.consecutive(fish.getId(), fish, state.time,
                fish.getX(), fish.getY(), fish.getZ(), fish.getBbWidth()) && known;
    }

    @Redirect(method = "emit", require = 1, allow = 1, slice = @Slice(from = @At(value = "FIELD",
            target = "Lorg/realisticworldgen/fabric/AtmosphereContent;RIPPLE:Lnet/minecraft/core/particles/SimpleParticleType;")),
            at = @At(value = "INVOKE", ordinal = 0, target =
                    "Lorg/realisticworldgen/client/Air;draw(Lorg/realisticworldgen/client/Air$State;Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void cheesefries$landing(Air.State state, ParticleOptions type, double x, double y, double z,
                                    double dx, double dy, double dz) {
        if (type == AtmosphereContent.RIPPLE && dx == 0 && dy == 0 && dz == 0
                && !state.underwater && state.particles != ParticleStatus.MINIMAL) {
            var flow = cheesefries$landingFlow(state, x, y, z);
            if (flow != null) {
                dx = flow.x;
                dz = flow.z;
            }
        }
        Air.draw(state, type, x, y, z, dx, dy, dz);
    }

    @Unique
    private static Vec3 cheesefries$landingFlow(Air.State state, double x, double y, double z) {
        var mc = Minecraft.getInstance();
        var level = state.level;
        if (level == null || mc.level != level || mc.isPaused() || !level.tickRateManager().runsNormally()
                || mc.gameRenderer.mainCamera().getFogType() == FogType.WATER
                || !ParticleSettings.enabled(AtmosphereContent.RIPPLE)) return null;
        var pos = BlockPos.containing(x, y, z);
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return null;
        var block = chunk.getBlockState(pos);
        if (block.getBlock() != Blocks.WATER || !chunk.getBlockState(pos.above()).isAir()
                || Math.abs(y - pos.getY() - block.getFluidState().getOwnHeight() - .01) > .001) return null;
        var flow = RiverFlow.velocity(level, pos);
        if (flow == null) return null;
        double speed = Math.hypot(flow.x, flow.z);
        if (!(speed > 0 && Double.isFinite(speed))) return null;

        // The zero-strength ring lasts 12 ticks and expands at .055 blocks/tick.
        // Stay slower than the rim and inside this one verified water column.
        double scale = Math.min(1, .04 / speed);
        scale = Math.min(scale, cheesefries$room(x, pos.getX(), flow.x));
        scale = Math.min(scale, cheesefries$room(z, pos.getZ(), flow.z));
        return new Vec3(flow.x * scale, 0, flow.z * scale);
    }

    @Unique
    private static double cheesefries$room(double start, int column, double step) {
        if (step == 0) return 1;
        double edge = column + (step > 0 ? 1 : 0);
        // The last tick moves even though the ring has faded. Allow for rounding.
        return Math.max(0, Math.abs(edge - start) - 1e-5) / (12 * Math.abs(step));
    }
}

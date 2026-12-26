package org.cheesefries.weather;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import org.realisticworldgen.fabric.PuddleloggedVegetationBlock;

/** A single bead when the final natural glaze lets go of an exposed blade or frond. */
public final class ThawBead {
    private long surveyed = Long.MIN_VALUE;
    private long lastDrop = -1;

    // IceSheetService restores the original plant directly on a dry thaw.
    // A wet thaw returns a puddle. Breaking the cover or losing support leaves air.
    static boolean released(BlockState before, BlockState after) {
        return PuddleloggedVegetationBlock.natural(before)
                && PuddleloggedVegetationBlock.iceLayers(before) == 1
                && (after.is(Blocks.SHORT_GRASS) || after.is(Blocks.FERN))
                && after == PuddleloggedVegetationBlock.restoredState(before);
    }

    boolean survey(long tick, double distanceSquared, ParticleStatus detail, FogType fog) {
        // Limit even a mass thaw to one terrain check per tick and one drop per three seconds.
        if (lastDrop >= 0 && tick >= lastDrop && tick - lastDrop < 60) return false;
        if (tick < 0 || tick == surveyed
                || !(distanceSquared >= 0 && distanceSquared <= 64) || detail == ParticleStatus.MINIMAL
                || fog != FogType.NONE && fog != FogType.ATMOSPHERIC) return false;
        surveyed = tick;
        return true;
    }

    void emitted() {
        lastDrop = surveyed;
    }

    public void changed(ClientLevel level, BlockPos pos, BlockState before, BlockState after) {
        if (!released(before, after)) return;
        var mc = Minecraft.getInstance();
        if (mc.level != level || level.dimension() != Level.OVERWORLD || mc.isPaused()
                || !level.tickRateManager().runsNormally() || mc.player == null || mc.player.level() != level) return;
        var camera = mc.gameRenderer.mainCamera();
        if (!camera.isInitialized() || camera.entity() == null || camera.entity().level() != level
                || !survey(level.getGameTime(), pos.distToCenterSqr(camera.position()),
                        mc.options.particles().get(), camera.getFogType())) return;

        // A real thaw can expose grass even in a shower below the puddle threshold.
        // Worldgen answers this from the existing camera precipitation, not sky tint.
        if (level.isRaining()) return;
        var cache = level.getChunkSource();
        var surface = Heightmap.Types.WORLD_SURFACE;
        var source = cache.getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (source == null || !source.hasPrimedHeightmap(surface)
                || source.getHeight(surface, pos.getX(), pos.getZ()) != pos.getY()
                || source.getBlockState(pos) != after || !source.getBlockState(pos.below()).isSolidRender()) return;
        var eye = camera.blockPosition();
        var observer = cache.getChunkNow(eye.getX() >> 4, eye.getZ() >> 4);
        if (observer == null || !observer.hasPrimedHeightmap(surface)
                || observer.getHeight(surface, eye.getX(), eye.getZ()) >= eye.getY()) return;

        // Follow the plant's randomly offset vanilla cross. Its native drop handles landing.
        var offset = after.getOffset(pos);
        emitted();
        level.addParticle(ParticleTypes.FALLING_WATER, pos.getX() + .625 + offset.x,
                pos.getY() + .625 + offset.y, pos.getZ() + .625 + offset.z, 0, 0, 0);
    }
}

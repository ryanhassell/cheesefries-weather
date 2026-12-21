package org.cheesefries.weather;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.world.level.block.Blocks;

/** One ice chip in the original flake slot. Only sleet skips on landing. */
public final class SleetPellet extends TerrainParticle {
    private boolean skipped;

    public SleetPellet(ClientLevel level, double x, double y, double z, SleetLook.Motion speed) {
        super(level, x, y, z, speed.x(), speed.y(), speed.z(), Blocks.PACKED_ICE.defaultBlockState());
        scale(.11f);
        setLifetime(32);
        setParticleSpeed(speed.x(), speed.y(), speed.z());
    }

    @Override public void tick() {
        super.tick();
        if (!isAlive()) return;
        if (!onGround) {
            if (skipped && yd > 0 && y - yo <= 1e-5) remove(); // no headroom
            return;
        }

        double lift = skipped ? 0 : SleetLook.rebound(yd, yo - y, lifetime - age);
        if (lift == 0) {
            remove();
            return;
        }
        // Native collision already found support, including partial blocks. Only check
        // the contact cell for fluid, once per pellet, without loading a missing column.
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        var chunk = level.getChunkSource().getChunkNow(bx >> 4, bz >> 4);
        if (chunk == null || !chunk.getFluidState(bx, (int) Math.floor(y + 1e-6), bz).isEmpty()) {
            remove();
            return;
        }
        skipped = true;
        lifetime = age + SleetLook.SKIP_TICKS;
        setParticleSpeed(xd * .45, lift, zd * .45);
    }
}

package org.cheesefries.weather;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.lang.ref.WeakReference;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;

/** Share one short upwind check among the puffs of each fire in this particle tick. */
public final class CampfireShelter {
    private static final int LIMIT = 16, CLOSED = Integer.MIN_VALUE;
    private final Long2IntOpenHashMap fires = new Long2IntOpenHashMap(LIMIT);
    private WeakReference<ClientLevel> world = new WeakReference<>(null);
    private WeakReference<AtmosphereNow> sample = new WeakReference<>(null);

    public boolean exposed(ClientLevel level, AtmosphereNow now, BlockPos source) {
        if (sample.get() != now || world.get() != level) {
            fires.clear();
            sample = new WeakReference<>(now);
            if (world.get() != level) world = new WeakReference<>(level);
        }
        long key = BlockPos.asLong(source.getX(), 0, source.getZ());
        int fire = fires.getOrDefault(key, Integer.MAX_VALUE);
        if (fire == Integer.MAX_VALUE) {
            if (fires.size() >= LIMIT) return false;
            fire = survey(level, now, source);
            fires.put(key, fire);
        }
        return fire != CLOSED && (source.getY() == fire || source.getY() == fire + 1);
    }

    private static int survey(ClientLevel level, AtmosphereNow now, BlockPos source) {
        int x = source.getX(), z = source.getZ();
        var cache = level.getChunkSource();
        var chunk = cache.getChunkNow(x >> 4, z >> 4);
        if (chunk == null || !chunk.hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE)) return CLOSED;
        int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        var pos = new BlockPos.MutableBlockPos(x, top, z);
        if (!CampfireBlock.isLitCampfire(chunk.getBlockState(pos))) return CLOSED;
        // At the base of the plume a full block upwind shelters it. Never look through
        // an unsent chunk or borrow a clear path from the other side of a wall.
        boolean open = CampfireGust.open(now.feet().windX(), now.feet().windZ(), (dx, dz) -> {
            pos.set(x + dx, top + 1, z + dz);
            int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
            var other = cx == (x >> 4) && cz == (z >> 4) ? chunk : cache.getChunkNow(cx, cz);
            return other != null && !other.getBlockState(pos).isCollisionShapeFullBlock(other, pos);
        });
        return open ? top : CLOSED;
    }
}

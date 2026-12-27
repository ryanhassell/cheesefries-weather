package org.cheesefries.weather;

import java.lang.ref.WeakReference;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.sounds.BlockSoundSets;

/** One local listener. Never schedule a future sound or hold the previous world alive. */
public final class MetalRoof {
    public static final SoundEvent TAP = SoundEvent.createVariableRangeEvent(
            Identifier.fromNamespaceAndPath("cheesefries_weather", "hail.metal_roof"));
    public static final float VOLUME = .15F;
    private WeakReference<Object> owner;
    private long last;
    private int interval;

    // The generic METAL sound set also includes gems, redstone and eggs.
    public static boolean applies(ResourceKey<BlockSoundSet> sound, boolean goldBlock, boolean dry) {
        return dry && (goldBlock || sound == BlockSoundSets.IRON
                || sound == BlockSoundSets.COPPER || sound == BlockSoundSets.COPPER_GRATE);
    }

    // Reuse the two random sub-block offsets already drawn by the impact.
    // 12-21 game ticks allows even the slowest bundled 0.52 s tap to finish.
    public boolean due(Object level, long tick, double x) {
        if (owner == null || !owner.refersTo(level)) owner = new WeakReference<>(level);
        else if (tick >= last && tick - last < interval) return false;
        last = tick;
        interval = 12 + (int) ((x - Math.floor(x)) * 10);
        return true;
    }

    public static float pitch(double z) {
        return .91F + .15F * (float) (z - Math.floor(z));
    }
}

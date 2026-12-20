package org.cheesefries.weather.mixin;

import org.realisticworldgen.client.AtmosphereSky;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Reuse the paired generator's sky and rain column reset on level changes. */
@Mixin(AtmosphereSky.class)
public interface AtmosphereSkyAccess {
    @Invoker("forget")
    static void cheesefries$forgetSky() { throw new AssertionError(); }
}

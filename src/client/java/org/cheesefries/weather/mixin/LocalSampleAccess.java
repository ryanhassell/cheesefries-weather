package org.cheesefries.weather.mixin;

import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AtmosphereView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AtmosphereView.class)
public interface LocalSampleAccess {
    @Invoker(value = "localPrecipitation", remap = false)
    static boolean cheesefries$local(Air.State state) { throw new AssertionError(); }
}

package org.cheesefries.weather.mixin;

import org.realisticworldgen.client.AirSky;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AirSky.class)
public interface AirSkyAccess {
    @Accessor("murk") static double cheesefries$murk() { throw new AssertionError(); }
    @Accessor("cast") static double cheesefries$cast() { throw new AssertionError(); }
    @Accessor("murk") static void cheesefries$setMurk(double value) { throw new AssertionError(); }
    @Accessor("cast") static void cheesefries$setCast(double value) { throw new AssertionError(); }
}

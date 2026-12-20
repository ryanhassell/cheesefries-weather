package org.cheesefries.weather.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "org.realisticworldgen.client.LeafDrift$State")
public interface LeafDriftAccess {
    @Accessor("vx") void cheesefries$setX(double velocity);
    @Accessor("vz") void cheesefries$setZ(double velocity);
}

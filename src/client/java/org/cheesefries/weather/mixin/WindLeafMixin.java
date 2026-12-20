package org.cheesefries.weather.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.FallingLeavesParticle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.cheesefries.weather.WindLeaf;
import org.realisticworldgen.client.WeatherVisuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leave ordinary vanilla and third-party spawns alone. Only our crown emitter attaches a flight. */
@Mixin(FallingLeavesParticle.class)
abstract class WindLeafMixin extends SingleQuadParticle implements WindLeaf {
    @Unique private WeatherVisuals.Flight cheesefries$flight;

    protected WindLeafMixin(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
    }

    @Override public void cheesefries$release(WeatherVisuals.Flight flight) {
        cheesefries$flight = flight;
        oRoll = roll = flight.roll();
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void cheesefries$drift(CallbackInfo ci) {
        var flight = cheesefries$flight;
        if (flight == null) return;
        ci.cancel();
        if (age++ >= lifetime) { remove(); return; }
        xo = x;
        yo = y;
        zo = z;
        oRoll = roll;
        flight.step();
        roll = flight.roll();
        move(flight.vx(), flight.vy(), flight.vz());
        if (onGround || level.getFluidState(net.minecraft.core.BlockPos.containing(x, y, z)).isSource()) remove();
    }
}

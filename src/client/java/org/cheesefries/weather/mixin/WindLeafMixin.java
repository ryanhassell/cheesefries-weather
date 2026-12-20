package org.cheesefries.weather.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.FallingParticle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import org.cheesefries.weather.WindLeaf;
import org.realisticworldgen.client.WeatherVisuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leave ordinary vanilla and third-party spawns alone. Only our crown emitter attaches a flight. */
@Mixin(FallingParticle.class)
abstract class WindLeafMixin extends SingleQuadParticle implements WindLeaf {
    @Unique private WeatherVisuals.Flight cheesefries$flight;

    protected WindLeafMixin(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
    }

    @Override public void cheesefries$release(WeatherVisuals.Flight flight) {
        cheesefries$flight = flight;
        oRoll = roll = flight.roll();
    }

    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true)
    private void cheesefries$drift(CallbackInfo ci) {
        var flight = cheesefries$flight;
        if (flight == null) return;
        ci.cancel();
        if (removed) return;
        if (lifetime-- <= 0) { remove(); return; }
        xo = x;
        yo = y;
        zo = z;
        oRoll = roll;
        flight.step();
        roll = flight.roll();
        xd = flight.vx();
        yd = flight.vy();
        zd = flight.vz();
        move(xd, yd, zd);
        if (onGround) { remove(); return; }
        // Routed leaves use RiverLeafParticle instead. End fallback flights at the real fluid surface,
        // including shallow flowing cells, without killing them in the air above a source.
        var pos = BlockPos.containing(x, y, z);
        var fluid = level.getFluidState(pos);
        if (!fluid.isEmpty() && y <= pos.getY() + fluid.getHeight(level, pos)) remove();
    }
}

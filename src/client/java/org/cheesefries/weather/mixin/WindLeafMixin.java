package org.cheesefries.weather.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.FallingParticle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import org.cheesefries.weather.LeafSurface;
import org.cheesefries.weather.WindLeaf;
import org.realisticworldgen.client.AirBudget;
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
    @Unique private float cheesefries$fullSize;

    protected WindLeafMixin(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
    }

    @Override public void cheesefries$release(WeatherVisuals.Flight flight) {
        cheesefries$flight = flight;
        cheesefries$fullSize = quadSize;
        oRoll = roll = flight.roll();
    }

    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true)
    private void cheesefries$drift(CallbackInfo ci) {
        var flight = cheesefries$flight;
        if (flight == null) return;
        ci.cancel();
        if (removed) return;
        if (lifetime-- <= 0) { remove(); return; }
        float visible = LeafSurface.cameraFade(x, y, z, 48, 64);
        if (visible <= 0 || !LeafSurface.loaded(level, x, z)) { remove(); return; }
        // The vanilla leaf layer is opaque. Taper only the sprite, keeping the collision
        // box and flight intact. Always start from the original size on camera return.
        if (lifetime < 12) visible *= (float) AirBudget.fade(12 - lifetime, 0, 12);
        quadSize = cheesefries$fullSize * visible;
        xo = x;
        yo = y;
        zo = z;
        oRoll = roll;
        flight.step();
        roll = flight.roll();
        xd = flight.vx();
        yd = flight.vy();
        zd = flight.vz();
        double dx = xd, dz = zd;
        move(dx, yd, dz);
        // Particle.move zeroes a blocked axis. End the flight before the next gust
        // can push the sprite back into the wall. Ignore sub-epsilon shape rounding
        // and components that were already zero in open air.
        if (onGround || Math.abs(dx - xd) > 1e-7 || Math.abs(dz - zd) > 1e-7
                || !LeafSurface.stillLoaded(level, xo, zo, x, z)) {
            remove();
            return;
        }
        var pos = BlockPos.containing(x, y, z);
        var state = level.getBlockState(pos);
        if (LeafSurface.snow(state, level, pos, y)) {
            remove();
            return;
        }
        // Routed leaves use RiverLeafParticle instead. End fallback flights at the real fluid surface,
        // including shallow flowing cells, without killing them in the air above a source.
        var fluid = state.getFluidState();
        if (!fluid.isEmpty() && y <= pos.getY() + fluid.getHeight(level, pos)) remove();
    }
}

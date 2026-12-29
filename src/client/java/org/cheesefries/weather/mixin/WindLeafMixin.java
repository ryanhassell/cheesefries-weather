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
    @Unique private double cheesefries$surface;

    protected WindLeafMixin(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
    }

    @Override public void cheesefries$release(WeatherVisuals.Flight flight) {
        cheesefries$flight = flight;
        cheesefries$fullSize = quadSize;
        // The engine draws newly queued leaves before their first movement tick.
        // Fade that first frame too, without shrinking the collision box.
        quadSize = cheesefries$fullSize * cheesefries$cameraFade();
        cheesefries$surface = Double.NEGATIVE_INFINITY;
        oRoll = roll = flight.roll();
    }

    @Unique private float cheesefries$cameraFade() {
        return LeafSurface.cameraFade(x, y, z, 48, 64);
    }

    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true)
    private void cheesefries$drift(CallbackInfo ci) {
        var flight = cheesefries$flight;
        if (flight == null) return;
        ci.cancel();
        if (removed) return;
        if (lifetime-- <= 0) { remove(); return; }
        float visible = cheesefries$cameraFade();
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
        // A drop can reach the surface before leaving its column in the same tick.
        // Use the previous sample only to choose which block to check first.
        double top = pos.getY() + 1.0;
        if ((y <= cheesefries$surface || yo > top)
                && (Math.floor(xo) != pos.getX() || Math.floor(zo) != pos.getZ())) {
            double exit = LeafSurface.exitHeight(xo, yo, zo, x, y, z);
            if (exit <= cheesefries$surface) {
                var from = BlockPos.containing(xo, yo, zo);
                if (exit <= LeafSurface.stopHeight(level.getBlockState(from), level, from)) {
                    remove();
                    return;
                }
            } else if (yo > top && exit <= top) {
                // The last sample was above the snow. A gust can carry a leaf
                // through a full bank's visible top and out the side before
                // vanilla collides with the lower layers (or misses powder).
                var lip = BlockPos.containing(xo, y, zo);
                if (LeafSurface.snow(level.getBlockState(lip), level, lip, exit)) {
                    remove();
                    return;
                }
            }
        }
        cheesefries$surface = LeafSurface.stopHeight(level.getBlockState(pos), level, pos);
        if (y <= cheesefries$surface || (Math.floor(xo) != pos.getX() && Math.floor(zo) != pos.getZ()
                && LeafSurface.blockedBetween(level, xo, yo, zo, x, y, z))) remove();
    }
}

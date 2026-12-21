package org.cheesefries.weather.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.level.block.Blocks;
import org.cheesefries.weather.SleetLook;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AtmosphereView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "org.realisticworldgen.client.LocalSnow")
abstract class SleetMixin {
    @Unique private double cheesefries$pellets;

    @Inject(method = "emit", at = @At("HEAD"))
    private void cheesefries$phase(Air.State state, double share, CallbackInfo ci) {
        cheesefries$pellets = 0;
        if (!state.localWeather || state.underwater || state.particles == ParticleStatus.MINIMAL) return;
        var now = AtmosphereView.player();
        if (!now.ready() || now.holding() || now.jumpBlend() > 0) return;
        var camera = now.camera();
        if (camera.sleet() > 0 && LocalSampleAccess.cheesefries$local(state)) {
            cheesefries$pellets = SleetLook.fraction(camera.snow(), camera.sleet());
        }
    }

    // Both sites are after the loaded column, roof, sight and cloud ceiling checks.
    @Redirect(method = "emit", at = @At(value = "INVOKE", remap = false,
            target = "Lorg/realisticworldgen/client/Air;draw(Lorg/realisticworldgen/client/Air$State;Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void cheesefries$ordinary(Air.State s, ParticleOptions type, double x, double y, double z,
                                       double dx, double dy, double dz) {
        if (cheesefries$pellets > 0 && SleetLook.draw(s.time, x, z) < cheesefries$pellets) {
            if (s.particles == ParticleStatus.DECREASED && SleetLook.draw(~s.time, x, z) < 1.0 / 3) return;
            cheesefries$ice(Minecraft.getInstance().particleEngine, s, x, y, z);
        } else {
            Air.draw(s, type, x, y, z, dx, dy, dz);
        }
    }

    @Redirect(method = "emit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/particle/ParticleEngine;createParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)Lnet/minecraft/client/particle/Particle;"))
    private Particle cheesefries$blizzard(ParticleEngine engine, ParticleOptions type, double x, double y, double z,
                                          double dx, double dy, double dz, Air.State s, double share) {
        if (cheesefries$pellets > 0 && SleetLook.draw(s.time, x, z) < cheesefries$pellets) {
            // The blizzard branch already checked particle settings. Keep pellets out of its flake tracker.
            cheesefries$ice(engine, s, x, y, z);
            return null;
        }
        return engine.createParticle(type, x, y, z, dx, dy, dz);
    }

    @Unique
    private static void cheesefries$ice(ParticleEngine engine, Air.State s, double x, double y, double z) {
        var speed = SleetLook.motion(s.windX, s.windZ, SleetLook.draw(s.time + 1, x, z));
        var ice = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState());
        var p = engine.createParticle(ice, x, y, z, speed.x(), speed.y(), speed.z());
        if (p != null) {
            p.scale(.11f);
            p.setLifetime(32);
            p.setParticleSpeed(speed.x(), speed.y(), speed.z());
        }
    }
}

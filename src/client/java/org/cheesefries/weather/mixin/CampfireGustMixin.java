package org.cheesefries.weather.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.CampfireSmokeParticle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ParticleStatus;
import org.cheesefries.weather.CampfireGust;
import org.cheesefries.weather.CampfireShelter;
import org.cheesefries.weather.SkyTravel;
import org.realisticworldgen.client.AtmosphereFacade;
import org.realisticworldgen.client.AtmosphereView;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CampfireSmokeParticle.class)
abstract class CampfireGustMixin extends SingleQuadParticle {
    @Unique private static final CampfireShelter cheesefries$shelter = new CampfireShelter();
    @Unique private BlockPos cheesefries$origin;

    protected CampfireGustMixin(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
        super(level, x, y, z, sprite);
    }

    // CampfireBlock.makeParticles emits both normal and signal smoke in the fire cell
    // or the one above it. Exclude directed smoke such as VeldFire's own plumes.
    @Inject(method = "<init>", at = @At("RETURN"))
    private void cheesefries$source(ClientLevel level, double x, double y, double z,
                                   double dx, double dy, double dz, boolean signal,
                                   TextureAtlasSprite sprite, CallbackInfo ci) {
        if (dx == 0 && dz == 0 && dy == .07) cheesefries$origin = BlockPos.containing(x, y, z);
    }

    @Redirect(method = "tick()V", require = 1, allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/particle/CampfireSmokeParticle;move(DDD)V"))
    private void cheesefries$bend(CampfireSmokeParticle smoke, double dx, double dy, double dz) {
        if (cheesefries$origin != null && age < CampfireGust.END) {
            var now = AtmosphereView.player();
            double scale = cheesefries$scale(now);
            if (scale > 0) {
                double sx = dx + scale * now.feet().windX();
                double sz = dz + scale * now.feet().windZ();
                if (cheesefries$loaded(x + sx, z + sz)) {
                    dx = sx;
                    dz = sz;
                }
            }
        }
        smoke.move(dx, dy, dz);
    }

    @Unique
    private double cheesefries$scale(AtmosphereNow now) {
        if (!now.ready()) return 0;
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (mc.level != level || player == null || player.level() != level || mc.isPaused()
                || !level.tickRateManager().runsNormally() || mc.options.particles().get() == ParticleStatus.MINIMAL
                || !AtmosphereFacade.active(level)) return 0;
        double scale = CampfireGust.scale(now, level.getGameTime(), age, player.distanceToSqr(x, y, z), x, z);
        return scale > 0 && SkyTravel.covered(now, player.getX(), player.getZ())
                && cheesefries$shelter.exposed(level, now, cheesefries$origin) ? scale : 0;
    }

    // Vanilla sets a .25-wide collision box. Check its footprint, including diagonal seams.
    @Unique
    private boolean cheesefries$loaded(double nextX, double nextZ) {
        var chunks = level.getChunkSource();
        int west = SectionPos.blockToSectionCoord(nextX - .125), east = SectionPos.blockToSectionCoord(nextX + .125);
        int north = SectionPos.blockToSectionCoord(nextZ - .125), south = SectionPos.blockToSectionCoord(nextZ + .125);
        return chunks.hasChunk(west, north)
                && (west == east || chunks.hasChunk(east, north))
                && (north == south || chunks.hasChunk(west, south))
                && (west == east || north == south || chunks.hasChunk(east, south));
    }
}

package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import org.cheesefries.weather.LeafSurface;
import org.cheesefries.weather.SkyTravel;
import org.objectweb.asm.Opcodes;
import org.realisticworldgen.client.Air;
import org.realisticworldgen.client.AtmosphereView;
import org.realisticworldgen.planet.atmosphere.AtmosphereNow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(targets = "org.realisticworldgen.client.AfterRain")
abstract class AfterRainTravelMixin {
    @Shadow private double landing;
    @Shadow private double canopyWater;
    @Unique private long cheesefries$canopyTick = Long.MIN_VALUE;
    @Unique private int cheesefries$dripLimit;
    @Unique private final SkyTravel cheesefries$canopy = new SkyTravel();
    @Unique private final SkyTravel cheesefries$wetSite = new SkyTravel();
    @Unique private long cheesefries$arrival = Long.MIN_VALUE;

    @Shadow static double landingRain(Air.State state) { throw new AssertionError(); }

    // The wet timer runs before landing is assigned, even underwater. A storm
    // clamped to a missing packet edge must not start another 3 minutes of drips.
    @Redirect(method = "want", at = @At(value = "FIELD", ordinal = 0,
            target = "Lorg/realisticworldgen/client/Air$State;rain:F"))
    private float cheesefries$wetRain(Air.State state) {
        float rain = state.rain == 0 ? 0 : (float) cheesefries$siteRain(state);
        // WG clears the spots and returns before its canopy step while swimming.
        // Let stored water drain on dry ticks without surveying or wetting unseen leaves.
        if (state.underwater && rain == 0 && canopyWater > 0 && state.time != cheesefries$canopyTick) {
            // Exact dry branch of CanopyInterception.step without a per-tick State allocation.
            // WG clears the store when cover is zero. A frozen world may repeat the same tick.
            double w = canopyWater;
            canopyWater = w - Math.min(w, .00035 + .00465 * w * w * w);
        }
        cheesefries$canopyTick = state.time;
        return rain;
    }

    // Air runs before AtmosphereView updates its camera. The first sample
    // after a long move can still be the rain the player just left.
    @Redirect(method = "want", at = @At(value = "INVOKE", target =
            "Lorg/realisticworldgen/client/AfterRain;landingRain(Lorg/realisticworldgen/client/Air$State;)D"))
    private double cheesefries$siteRain(Air.State state) {
        return state.localWeather && state.time == cheesefries$arrival ? 0 : landingRain(state);
    }

    // ClientLevel.hasChunkAt also accepts empty client chunks. Ignore those
    // probes when estimating cover, and check cached spots between surveys.
    @Redirect(method = "survey", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/multiplayer/ClientLevel;hasChunkAt(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean cheesefries$loadedSite(ClientLevel level, BlockPos pos) {
        return LeafSurface.loaded(level, pos.getX(), pos.getZ());
    }

    // Vanilla rain strength is global. Check the climate at the site, not the current
    // rain switch, so real runoff survives clearing skies. Planet storms own their phase.
    // The survey cursor still points one block above the ground after the landing test.
    @ModifyExpressionValue(method = "survey", at = @At(value = "INVOKE", target =
            "Lorg/realisticworldgen/client/AfterRain;hollow(Lorg/realisticworldgen/client/Air$State;III)Z"))
    private boolean cheesefries$runoff(boolean hollow, Air.State state, @Local BlockPos.MutableBlockPos pos) {
        return hollow && (state.localWeather || state.level.getPrecipitationAt(pos) == Biome.Precipitation.RAIN);
    }

    // Each loaded column sets its own limit before the overhead loop visits
    // py + 1 through py + 11. If every candidate is buried, stop before the
    // first block read. Otherwise keep the ordinary leaf-inclusive upper bound.
    @ModifyExpressionValue(method = "survey", require = 1, allow = 1, at = @At(value = "INVOKE", target =
            "Lorg/realisticworldgen/fabric/Heights;top(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
    private int cheesefries$surveyTop(int blockingTop, @Local(name = "py") int py, @Local(name = "top") int top) {
        cheesefries$dripLimit = top > py + 11 ? py : blockingTop + 1;
        return blockingTop;
    }

    @Redirect(method = "survey", require = 1, allow = 1, at = @At(value = "INVOKE", target =
            "Lorg/realisticworldgen/fabric/Heights;free(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
    private int cheesefries$canopyLimit(LevelReader level, Heightmap.Types type, int x, int z) {
        return cheesefries$dripLimit;
    }

    // The second air check is directly below a candidate. A buried ceiling or an
    // interior floor cannot catch rain. The no-leaves height keeps layered canopies.
    @ModifyExpressionValue(method = "survey", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/level/block/state/BlockState;isAir()Z"))
    private boolean cheesefries$exposedDrip(boolean air, Air.State state, @Local BlockPos.MutableBlockPos pos,
            @Local(name = "top") int top) {
        if (!air) return false;
        int x = pos.getX(), y = pos.getY() + 1, z = pos.getZ();
        if (y < top) return false;
        return state.localWeather || state.level.getPrecipitationAt(state.scratch.set(x, y + 1, z))
                == Biome.Precipitation.RAIN;
    }

    // Keep the wet timer and survey for the next drip sound. Minimal discards
    // all three ordinary particles (drip, splash and ripple), so stop before
    // checking every cached spot for the particle budget and emission passes.
    @ModifyExpressionValue(method = "want", require = 1, allow = 1, at = @At(value = "INVOKE",
            target = "Ljava/util/List;isEmpty()Z"))
    private boolean cheesefries$skipParticleBid(boolean empty, Air.State state) {
        return empty || state.particles == ParticleStatus.MINIMAL;
    }

    @Redirect(method = "weight", at = @At(value = "INVOKE",
            target = "Lorg/realisticworldgen/client/Air$State;distance(DDD)D"))
    private double cheesefries$spotDistance(Air.State state, double x, double y, double z) {
        return LeafSurface.loaded(state.level, x, z) ? state.distance(x, y, z) : Double.POSITIVE_INFINITY;
    }

    // Between surveys a water column can drain, freeze or change height. Check only
    // visible impacts at cached heights. Drips and the live POOL ripple precede
    // the first splash and already have their own placement rules.
    @WrapWithCondition(method = "emit", require = 4, expect = 4, allow = 4,
            slice = @Slice(from = @At(value = "FIELD", ordinal = 0, target =
                    "Lnet/minecraft/core/particles/ParticleTypes;SPLASH:Lnet/minecraft/core/particles/SimpleParticleType;")),
            at = @At(value = "INVOKE", target =
                    "Lorg/realisticworldgen/client/Air;draw(Lorg/realisticworldgen/client/Air$State;Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private boolean cheesefries$currentSurface(Air.State state, ParticleOptions particle,
            double x, double y, double z, double dx, double dy, double dz) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        double water = state.waterSurface(bx, bz);
        // Match the survey's dry offset too. A drained pond can have a bed
        // directly below a cached ring without that ring being a dry impact.
        return particle == ParticleTypes.SPLASH
                ? water == Air.DRY && y == state.top(bx, bz) + 1.02
                : y == water;
    }

    // The voice runs before the particle budget and never asks for a spot's weight.
    @WrapOperation(method = "voice", at = @At(value = "INVOKE", target =
            "Lorg/realisticworldgen/client/Air;speakWeather(Lorg/realisticworldgen/client/Air$State;Ljava/lang/String;DDDFF)Z"))
    private boolean cheesefries$drip(Air.State state, String sound, double x, double y, double z,
            float volume, float pitch, Operation<Boolean> play) {
        return LeafSurface.loaded(state.level, x, z) && play.call(state, sound, x, y, z, volume, pitch);
    }

    // WG has already gated landing rain for this tick, including hazard overrides.
    // Gate incoming water and the final survey check. Leave drainage and dawn mist alone.
    @ModifyExpressionValue(method = "want", require = 2, expect = 2, allow = 2, at = {
            @At(value = "FIELD", slice = "water", target = "Lorg/realisticworldgen/client/Air$State;rain:F"),
            @At(value = "FIELD", slice = "survey", target = "Lorg/realisticworldgen/client/Air$State;rain:F")
    }, slice = {
            @Slice(id = "water", from = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
                    target = "Lorg/realisticworldgen/client/AfterRain;landing:D"),
                    to = @At(value = "INVOKE", target =
                            "Lorg/realisticworldgen/planet/CanopyInterception;step(DDD)Lorg/realisticworldgen/planet/CanopyInterception$State;")),
            @Slice(id = "survey", from = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
                    target = "Lorg/realisticworldgen/client/AfterRain;throughfall:D"))
    })
    private float cheesefries$displayedRain(float rain) {
        return landing > 0 ? rain : 0;
    }

    // Reuse WG's reset before it records the new site's rain. Both the sound
    // and particle calls pass through here. Earlier WG builds lack this clock.
    @ModifyExpressionValue(method = "beginTick", require = 0, at = @At(value = "INVOKE",
            target = "Lorg/realisticworldgen/client/Air$SurveyClock;changed(Lorg/realisticworldgen/client/Air$State;)Z"))
    private boolean cheesefries$canopyChanged(boolean changed, Air.State state) {
        if (changed) {
            cheesefries$canopy.clear();
            cheesefries$wetSite.clear();
            cheesefries$arrival = Long.MIN_VALUE;
        }
        var now = state.localWeather ? AtmosphereView.player() : AtmosphereNow.EMPTY;
        boolean leftWetSite = cheesefries$wetSite.leftWetCanopy(now, state, canopyWater > 0);
        if (!cheesefries$canopy.leftRainSite(now, state) && !leftWetSite) return changed;
        cheesefries$arrival = state.time;
        return true;
    }
}

package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import org.cheesefries.weather.LeafSurface;
import org.cheesefries.weather.SkyTravel;
import org.cheesefries.weather.WaterTransition;
import org.realisticworldgen.client.Air;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "org.realisticworldgen.client.WaterLight")
abstract class WaterTravelMixin {
    @Shadow @Final private static int AROUND;
    @Shadow @Final private static int BED_GATE;
    @Shadow @Final private static BlockPos.MutableBlockPos POS;
    @Shadow private static int depthGate;
    @Shadow private static int bedGate;
    @Shadow private static double turbidity;
    @Shadow private static float tintShare;
    @Shadow @Final private static float[] tint;
    @Unique private static final WaterTransition cheesefries$water = new WaterTransition();
    @Unique private static long cheesefries$nextBed = Long.MIN_VALUE;

    @Inject(method = "forget", at = @At("HEAD"))
    private static void cheesefries$clearWater(CallbackInfo ci) {
        cheesefries$water.clear();
        cheesefries$nextBed = Long.MIN_VALUE;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private static void cheesefries$waterline(Air.State state, CallbackInfo ci) {
        boolean arrival = ((SkyTravel.Arrival) (Object) state).cheesefries$waterArrival();
        if (cheesefries$water.tick(state, arrival, AirSkyAccess.cheesefries$murk(), AirSkyAccess.cheesefries$cast(), tint)) {
            AirSkyAccess.cheesefries$setMurk(cheesefries$water.resumeMurk(turbidity));
            AirSkyAccess.cheesefries$setCast(cheesefries$water.resumeCast(tintShare));
        }
    }

    @ModifyReturnValue(method = "tint", at = @At("RETURN"))
    private static float cheesefries$bedColor(float original, int channel) {
        return cheesefries$water.tint(channel, original);
    }

    // WG stops descending at the first non-water cell. At eye height that
    // means it never entered water. Omit the bank from both sediment and
    // total bed counts, while keeping a single layer of water sufficient.
    @ModifyExpressionValue(method = "survey", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;isAir()Z"))
    private static boolean cheesefries$dryBank(boolean air, Air.State state) {
        return air || POS.getY() >= Math.floor(state.y);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private static void cheesefries$refresh(Air.State state, CallbackInfo ci) {
        // Reuse both regular surveys without discarding the current grotto packet.
        if (((SkyTravel.Arrival) (Object) state).cheesefries$waterArrival()) {
            depthGate = bedGate = 0;
        } else if (bedGate > 1 && state.time >= cheesefries$nextBed && cheesefries$water.leftBed(state, AROUND)
                && LeafSurface.loaded(state.level, state.x - AROUND, state.z - AROUND)
                && LeafSurface.loaded(state.level, state.x + AROUND, state.z - AROUND)
                && LeafSurface.loaded(state.level, state.x - AROUND, state.z + AROUND)
                && LeafSurface.loaded(state.level, state.x + AROUND, state.z + AROUND)) {
            // Advance only the ordinary bed survey. Preserve depth timing and optical easing.
            bedGate = 0;
            // Repeated position corrections must not scan nine columns every tick.
            cheesefries$nextBed = state.time + BED_GATE / 2;
        }
    }

    @Inject(method = "tick", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lorg/realisticworldgen/client/WaterLight;survey(Lorg/realisticworldgen/client/Air$State;)V"))
    private static void cheesefries$waterSurvey(Air.State state, CallbackInfo ci) {
        cheesefries$water.surveyedBed(state);
        // Resume WG's easing at the new sediment values on the arrival tick.
        if (((SkyTravel.Arrival) (Object) state).cheesefries$waterArrival()) {
            AirSkyAccess.cheesefries$setMurk(turbidity);
            AirSkyAccess.cheesefries$setCast(tintShare);
        }
    }
}

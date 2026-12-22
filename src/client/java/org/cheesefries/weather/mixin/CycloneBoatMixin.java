package org.cheesefries.weather.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.AbstractBoatRenderer;
import net.minecraft.client.renderer.entity.state.BoatRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.levelgen.Heightmap;
import org.cheesefries.weather.CycloneRoll;
import org.cheesefries.weather.LeafSurface;
import org.realisticworldgen.client.AtmosphereFacade;
import org.realisticworldgen.client.AtmosphereView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractBoatRenderer.class)
abstract class CycloneBoatMixin {
    @Unique private static final RenderStateDataKey<Float> cheesefries$roll = RenderStateDataKey.create();
    @Unique private static final CycloneRoll cheesefries$swell = new CycloneRoll();

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;Lnet/minecraft/client/renderer/entity/state/BoatRenderState;F)V",
            at = @At("RETURN"))
    private void cheesefries$extract(AbstractBoat boat, BoatRenderState state, float partial, CallbackInfo ci) {
        var data = (FabricRenderState) state;
        float angle = cheesefries$angle(boat, state, partial);
        if (angle != 0 || data.getData(cheesefries$roll) != null) data.setData(cheesefries$roll, angle);
    }

    @Unique private static float cheesefries$angle(AbstractBoat boat, BoatRenderState state, float partial) {
        if (state.isUnderWater || state.bubbleAngle != 0 || state.hurtTime > 0 || !boat.isInWater()
                || !(boat.level() instanceof ClientLevel level) || !AtmosphereFacade.active(level)) return 0;
        var player = Minecraft.getInstance().player;
        if (player == null || player.level() != level) return 0;
        double d = boat.distanceToSqr(player);
        if (!(d < 96 * 96)) return 0;
        var now = AtmosphereView.player();
        double strength = cheesefries$swell.strength(now, player.getX(), player.getZ());
        if (!(strength > 0) || !LeafSurface.loaded(level, boat.getX(), boat.getZ())
                || level.getHeight(Heightmap.Types.MOTION_BLOCKING, boat.getBlockX(), boat.getBlockZ()) > boat.getBlockY() + 1)
            return 0;
        return CycloneRoll.degrees(strength, d, now.gameTime() + (double) partial, state.x, state.z, state.yRot);
    }

    // After vanilla yaw, before damage, bubbles, model and water mask. The render thread only reads extracted data.
    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/BoatRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotateDegrees(Lcom/mojang/math/Axis;F)V",
                    ordinal = 0, shift = At.Shift.AFTER))
    private void cheesefries$rock(BoatRenderState state, PoseStack poses, SubmitNodeCollector collector,
                                  CameraRenderState camera, CallbackInfo ci) {
        Float angle = ((FabricRenderState) state).getData(cheesefries$roll);
        if (angle != null && angle != 0) poses.rotateDegrees(Axis.ZP, angle);
    }
}

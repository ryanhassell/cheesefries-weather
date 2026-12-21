package org.cheesefries.weather.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.cheesefries.weather.NightSkyRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
abstract class NightSkyMixin {
    @Unique private final NightSkyRenderer cheesefries$night = new NightSkyRenderer();

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void cheesefries$clock(ClientLevel level, float partial, Camera camera, SkyRenderState state, CallbackInfo ci) {
        NightSkyRenderer.extract(level, partial, state);
    }

    @Inject(method = "prepare", at = @At("HEAD"))
    private void cheesefries$upload(SkyRenderState state, CallbackInfo ci) {
        cheesefries$night.prepare(state);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void cheesefries$frame(SkyRenderState state, RenderPass pass, Vector4f color, CallbackInfo ci) {
        cheesefries$night.begin(state);
    }

    @Inject(method = "renderStars", at = @At("HEAD"), cancellable = true)
    private void cheesefries$stars(RenderPass pass, float brightness, PoseStack poses, CallbackInfo ci) {
        if (cheesefries$night.draw(pass, poses, brightness)) ci.cancel();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void cheesefries$observe(CallbackInfo ci) {
        cheesefries$night.finish();
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void cheesefries$release(CallbackInfo ci) {
        cheesefries$night.close();
    }
}

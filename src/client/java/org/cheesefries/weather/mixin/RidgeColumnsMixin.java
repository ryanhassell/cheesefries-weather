package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import org.cheesefries.weather.CloudRelief;
import org.realisticworldgen.client.clouds.CloudSource;
import org.realisticworldgen.client.clouds.GroundSnapshot;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.SceneSnapshot;
import org.realisticworldgen.client.clouds.source.AtmosphereCloudSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SceneSnapshot.TileColumns.Builder.class)
abstract class RidgeColumnsMixin {
    @Shadow @Final private GroundSnapshot ground;
    @Shadow @Final private LayerStack stack;
    @Shadow @Final private double spacing;
    @Shadow @Final private CloudSource source;
    @Unique private final LayerStack cheesefries$lifted = new LayerStack();

    // The source has already applied the drift to these world coordinates.
    // Adjust only the displayed slabs, before the builder stores this node.
    @Inject(method = "captureRow", at = @At(value = "INVOKE", shift = At.Shift.AFTER, target =
            "Lorg/realisticworldgen/client/clouds/CloudSource;layers(DDDLorg/realisticworldgen/client/clouds/LayerStack;)V"))
    private void cheesefries$ridge(int row, CallbackInfo ci, @Local(ordinal = 0) double x,
                                    @Local(ordinal = 1) double z) {
        // TileColumns uses positive cover for both slab heights and type selection.
        // Ground fog has density, but no airborne slab. Keep its separate fog top
        // and let the neighbouring deck fade to zero at its own altitude.
        if (stack.lowType == LayerStack.FOG && source instanceof AtmosphereCloudSource)
            stack.lowCover = 0;
        if (spacing == SceneSnapshot.NEAR_SPACING)
            CloudRelief.support(ground, x, z, stack, source, cheesefries$lifted);
    }
}

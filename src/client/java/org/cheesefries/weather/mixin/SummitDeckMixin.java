package org.cheesefries.weather.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.cheesefries.weather.SummitClearance;
import org.realisticworldgen.client.clouds.SceneSnapshot;
import org.realisticworldgen.client.clouds.SkyTileGrid;
import org.realisticworldgen.client.clouds.map.CloudMap;
import org.realisticworldgen.client.clouds.style.a.StyleATileMesher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StyleATileMesher.class)
abstract class SummitDeckMixin {
    @Shadow @Final private CloudMap map;
    @Shadow public abstract boolean tileDirty(long tileId);
    @Shadow public abstract void markDirty(long tileId);
    @Unique private volatile SummitClearance cheesefries$summit;

    // Only the cloud worker builds decks. A reset runs between builds and can
    // also be the last call on a retiring renderer. Allocate only on use.
    @Unique
    private SummitClearance cheesefries$survey() {
        var survey = cheesefries$summit;
        if (survey == null) {
            survey = new SummitClearance();
            cheesefries$summit = survey;
        }
        return survey;
    }

    @Inject(method = "mapForget", at = @At("HEAD"))
    private void cheesefries$forget(CallbackInfo ci) {
        cheesefries$summit = null;
    }

    @Inject(method = "runMap", at = @At("RETURN"))
    private void cheesefries$terrain(SceneSnapshot scene, CallbackInfo ci) {
        for (var key : scene.tiles()) {
            long id = SkyTileGrid.id(key);
            if (!tileDirty(id) && cheesefries$survey().changed(scene, key, map)) markDirty(id);
        }
    }

    @Inject(method = "prime", at = @At("RETURN"))
    private void cheesefries$prepare(SceneSnapshot scene, SkyTileGrid.TileKey key, CallbackInfo ci) {
        cheesefries$survey().prepare(scene, key);
    }

    @ModifyExpressionValue(method = "mapDeck", at = @At(value = "INVOKE", target =
            "Lorg/realisticworldgen/client/clouds/map/TileMapView;wordsCopy()[I"), require = 2, allow = 2)
    private int[] cheesefries$clearance(int[] words, @Local(argsOnly = true) SkyTileGrid.TileKey key) {
        return cheesefries$survey().adjust(key, words, map);
    }

    @ModifyExpressionValue(method = "deckCells", at = @At(value = "INVOKE", target =
            "Lorg/realisticworldgen/client/clouds/map/TileMapView;wordsCopy()[I"), require = 1, allow = 1)
    private int[] cheesefries$puffyClearance(int[] words, @Local(argsOnly = true) SkyTileGrid.TileKey key) {
        return cheesefries$survey().adjust(key, words, map, true);
    }
}

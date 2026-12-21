package org.cheesefries.weather.mixin;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.source.AtmosphereCloudSource;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HorizonDeckLinkTests {
    @Test
    void cloudCallbacksMatchTheInstalledWorldgenSampler() throws ReflectiveOperationException {
        check("fillNear", "localCover", double.class, double.class, double.class, LayerStack.class);
        check("fillFar", "farCover", double.class, LayerStack.class);
        check("blend", "overlap", LayerStack.class, LayerStack.class, double.class, LayerStack.class);
    }

    private static void check(String name, String handler, Class<?>... parameters) throws ReflectiveOperationException {
        var target = AtmosphereCloudSource.class.getDeclaredMethod(name, parameters);
        var args = Arrays.copyOf(parameters, parameters.length + 1);
        args[parameters.length] = target.getReturnType() == void.class ? CallbackInfo.class : CallbackInfoReturnable.class;
        var callback = HorizonDeckMixin.class.getDeclaredMethod("cheesefries$" + handler, args);
        assertEquals(void.class, callback.getReturnType());
    }
}

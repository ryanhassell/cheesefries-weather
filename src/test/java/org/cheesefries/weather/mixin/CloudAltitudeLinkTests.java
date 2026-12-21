package org.cheesefries.weather.mixin;

import java.lang.classfile.ClassFile;
import java.lang.classfile.instruction.InvokeInstruction;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.clouds.LayerStack;
import org.realisticworldgen.client.clouds.source.AtmosphereCloudSource;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import static org.junit.jupiter.api.Assertions.*;

class CloudAltitudeLinkTests {
    @Test void bothLayerReadsReachTheSameAltitudeHook() throws Exception {
        var callback = CloudAltitudeMixin.class.getDeclaredMethod("cheesefries$altitude", double.class,
                double.class, double.class, LayerStack.class, boolean.class, CallbackInfoReturnable.class);
        var hook = callback.getAnnotation(Inject.class);
        assertEquals("RETURN", hook.at()[0].value());
        var target = AtmosphereCloudSource.class.getDeclaredMethod(hook.method()[0], double.class,
                double.class, double.class, LayerStack.class, boolean.class);
        assertEquals(float.class, target.getReturnType());

        // Unknown ground takes a direct fast path. A hook on layers alone misses those nodes.
        try (var in = AtmosphereCloudSource.class.getResourceAsStream("AtmosphereCloudSource.class")) {
            var source = ClassFile.of().parse(in.readAllBytes());
            for (String entry : new String[]{"layers", "layersAndRain"}) {
                var code = source.methods().stream().filter(m -> m.methodName().equalsString(entry))
                        .findFirst().orElseThrow().code().orElseThrow();
                assertEquals(1, code.elementStream().filter(e -> e instanceof InvokeInstruction call
                        && call.owner().asInternalName().equals(source.thisClass().asInternalName())
                        && call.name().equalsString(target.getName())).count(), entry);
            }
        }
    }
}

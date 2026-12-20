package org.cheesefries.weather;

import net.minecraft.client.particle.FallingLeavesParticle;
import net.minecraft.client.particle.FallingParticle;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Inject;
import org.realisticworldgen.client.WeatherVisuals;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WindLeafMixinTests {
    @Test void onlyExplicitlyCarriedLeavesReceiveAFlight() {
        // Simulate the marker interface added by the mixin on the common superclass.
        class Other extends FallingParticle implements WindLeaf {
            Other() { super(null, 0, 0, 0, null, 1, 1, false, false, 1, 1); }
            public void cheesefries$release(WeatherVisuals.Flight flight) { fail("non-leaf hijacked"); }
        }
        class Leaf extends FallingLeavesParticle implements WindLeaf {
            WeatherVisuals.Flight attached;
            Leaf() { super(null, 0, 0, 0, null, 1, 1, false, false, 1, 1); }
            public void cheesefries$release(WeatherVisuals.Flight flight) { attached = flight; }
        }
        var client = new WeatherClient();
        var ambient = new Leaf();
        var carried = new Leaf();
        client.carry(new Other(), 1);
        client.carry(carried, 1);
        assertNull(ambient.attached);
        assertNotNull(carried.attached);
    }

    @Test void requiredInjectionTargetsTheActualTickDeclaration() throws Exception {
        // A lookup on the leaf class itself also finds inherited methods. Mixin needs the owner.
        var tick = FallingLeavesParticle.class.getMethod("tick");
        var mixin = new ClassNode();
        try (var bytes = getClass().getResourceAsStream("mixin/WindLeafMixin.class")) {
            assertNotNull(bytes);
            new ClassReader(bytes).accept(mixin, ClassReader.SKIP_CODE);
        }
        assertEquals(List.of(Type.getType(tick.getDeclaringClass())),
                attribute(mixin.invisibleAnnotations, Mixin.class, "value"));
        var handler = mixin.methods.stream().filter(m -> m.name.equals("cheesefries$drift")).findFirst().orElseThrow();
        assertEquals(List.of(tick.getName() + Type.getMethodDescriptor(tick)),
                attribute(handler.visibleAnnotations, Inject.class, "method"));
        assertEquals(true, attribute(handler.visibleAnnotations, Inject.class, "cancellable"));
    }

    private static Object attribute(List<AnnotationNode> annotations, Class<?> type, String key) {
        var values = annotations.stream().filter(a -> a.desc.equals(Type.getDescriptor(type)))
                .findFirst().orElseThrow().values;
        assertTrue(values.contains(key));
        return values.get(values.indexOf(key) + 1);
    }
}

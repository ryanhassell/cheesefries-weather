package org.cheesefries.weather;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import org.realisticworldgen.planet.PlanetConfig;
import org.realisticworldgen.planet.atmosphere.*;

import static org.junit.jupiter.api.Assertions.*;

class CycloneRollTests {
    private static WeatherFrame frame(int step, int count) {
        var grid = new AtmosGrid(1, 1, 65536, 8, 65536, PlanetConfig.Topology.BOUNDED);
        var state = new AtmosState(step, 100, 1);
        if (count < 0) {
            var t = new Tornado();
            t.id = 50; t.v = 65; t.rc = 30; t.life = 1600; t.touchdown = true;
            state.tornadoes.add(t);
        }
        for (int i = 0; i < count; i++) {
            var c = new TropicalCyclone();
            c.id = 70 + i; c.x = 520 + i; c.vmax = 58; c.b = 1.5; c.rmw = 500;
            c.stage = TropicalCyclone.Stage.HURRICANE;
            state.cyclones.add(c);
        }
        return FrameQuantizer.build(state, new AtmosDiagnostics(1), grid, 101, 0, 0, 0);
    }

    private static AtmosphereNow view(int a, int b, float speed, boolean hold, double jump) {
        var feet = new AtmosphereNow.Player(0,0,0,speed / 20,0,0,0,0,0,0,0,0,0,0,0,0,0);
        return new AtmosphereNow(true,101,1,50,50,jump,1,1,hold,frame(0,a),frame(1,b),
                .5,0,feet,feet,List.of(),List.of());
    }

    @Test void requiresBothAnActualCycloneAndLocalGales() {
        var r = new CycloneRoll();
        assertEquals(0, r.strength(AtmosphereNow.EMPTY, 0, 0));
        assertEquals(0, r.strength(view(0,0,45,false,0), 0, 0));
        assertEquals(0, r.strength(view(-1,-1,45,false,0), 0, 0));
        assertEquals(0, r.strength(view(1,1,15,false,0), 0, 0));
        assertEquals(0, r.strength(view(1,1,45,false,0), 20000, 0));
        assertEquals(0, r.strength(view(1,1,45,true,0), 0, 0));
        assertEquals(0, r.strength(view(1,1,45,false,1), 0, 0));
        assertEquals(1, r.strength(view(1,1,45,false,0), 0, 0));
    }

    @Test void neverCarryThePreviousViewThroughATeleport() {
        var r = new CycloneRoll();
        var before = view(1,1,42,false,0);
        assertEquals(1, r.strength(before,0,0));
        assertEquals(1, r.strength(before,0,0));
        assertEquals(0, r.strength(before,20000,0));
        assertEquals(0, r.strength(view(0,0,42,false,0),0,0));
        assertEquals(0, r.strength(view(1,1,Float.NaN,false,0),0,0));
    }

    @Test void appearingAndRetiringTracksFadeWithoutStacking() {
        var r = new CycloneRoll();
        assertEquals(.5, r.strength(view(0,1,42,false,0),0,0), 1e-5);
        assertEquals(.5, r.strength(view(1,0,42,false,0),0,0), 1e-5);
        assertEquals(1, r.strength(view(2,2,42,false,0),0,0));
        assertEquals(.5, r.strength(view(1,1,42,false,.5),0,0), 1e-5);
    }

    @Test void motionIsBoundedContinuousAndSharedAcrossNearbyHulls() {
        double min = 0, max = 0, step = 0;
        for (int i=0; i<2400; i++) {
            double t = i * .25;
            float a = CycloneRoll.degrees(1, 0, t, 200, -9, 0);
            min = Math.min(min,a); max = Math.max(max,a);
            step = Math.max(step, Math.abs(a-CycloneRoll.degrees(1, 0, t+.25, 200, -9, 0)));
            assertEquals(-a, CycloneRoll.degrees(1, 0, t, 200, -9, 180), 1e-5);
            assertEquals(a, CycloneRoll.degrees(1, 4096, t, 200, -9, 0));
            assertEquals(0, CycloneRoll.degrees(1, 9216, t, 200, -9, 0));
        }
        assertTrue(min < -3 && max > 3 && min >= -6 && max <= 6 && step < .25);
        assertEquals(0, CycloneRoll.degrees(1,0,Double.NaN,0,0,0));
        System.out.println("30 s broadside, degrees min="+min+" max="+max+" peak quarter-tick change="+step);
    }

    @Test void hookIsAfterYawBeforeBubbleAndModel() throws Exception {
        var node = new ClassNode();
        try (var in = getClass().getResourceAsStream("/net/minecraft/client/renderer/entity/AbstractBoatRenderer.class")) {
            new ClassReader(in).accept(node, 0);
        }
        var submit = node.methods.stream().filter(m -> m.name.equals("submit") &&
                m.desc.startsWith("(Lnet/minecraft/client/renderer/entity/state/BoatRenderState;")).findFirst().orElseThrow();
        var extract = node.methods.stream().filter(m -> m.name.equals("extractRenderState") &&
                m.desc.startsWith("(Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;")).findFirst().orElseThrow();
        var mixin = new ClassNode();
        try (var in = getClass().getResourceAsStream("mixin/CycloneBoatMixin.class")) {
            new ClassReader(in).accept(mixin, ClassReader.SKIP_CODE);
        }
        for (var target : List.of(extract, submit)) {
            var name = target == extract ? "cheesefries$extract" : "cheesefries$rock";
            var method = mixin.methods.stream().filter(m -> m.name.equals(name)).findFirst().orElseThrow();
            var values = method.visibleAnnotations.stream().filter(a -> a.desc.endsWith("/Inject;"))
                    .findFirst().orElseThrow().values;
            assertEquals(List.of(target.name + target.desc), values.get(values.indexOf("method") + 1));
        }
        int yaw = -1, rotation = -1, bubble = -1, model = -1;
        for (var n : submit.instructions) {
            int i = submit.instructions.indexOf(n);
            if (n instanceof FieldInsnNode f && f.name.equals("yRot")) yaw=i;
            if (n instanceof FieldInsnNode f && f.name.equals("bubbleAngle") && bubble<0) bubble=i;
            if (n instanceof MethodInsnNode m && m.name.equals("rotateDegrees") && rotation<0) rotation=i;
            if (n instanceof MethodInsnNode m && m.name.equals("model") && model<0) model=i;
        }
        assertTrue(yaw>=0 && yaw<rotation && rotation<bubble && bubble<model);
    }
}

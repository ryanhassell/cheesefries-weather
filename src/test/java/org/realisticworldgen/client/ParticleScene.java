package org.realisticworldgen.client;

import net.fabricmc.fabric.api.client.particle.v1.FabricSpriteSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.cheesefries.weather.LeafSurface;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.lang.invoke.MethodHandles;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Function;

/**
 * Run a copy of a WG particle against a small block column, camera and emitter sink.
 * Redirect scene queries in memory without registry bootstrap, a real world or GL.
 * Constructors, lookup loops, color math, tick and removal come from the dependency jar.
 * Particles are in free flight except for the wind leaf's supplied collision shapes.
 */
final class ParticleScene implements AutoCloseable {
    private static final ThreadLocal<ParticleScene> ACTIVE = new ThreadLocal<>();
    private static final String HERE = Type.getInternalName(ParticleScene.class);
    private static final String LEVEL = Type.getInternalName(ClientLevel.class);
    private static final Map<Class<?>, Class<?>> COPIES = new HashMap<>();

    record Cell(boolean isAir, boolean isSolid, MapColor color, float height, int snowLayers) {
        Cell(boolean air, boolean solid, MapColor color, float height) { this(air, solid, color, height, 0); }
        Cell getFluidState() { return this; }
        boolean isEmpty() { return height == 0; }
        boolean is(TagKey<?> water) { return !isEmpty(); }
        boolean isSourceOfType(String fluid) { return is(fluid) && isSource(); }
        boolean is(Object kind) {
            return "WATER".equals(kind) && !isEmpty() || "SNOW".equals(kind) && snowLayers > 0
                    || "POWDER_SNOW".equals(kind) && snowLayers == -1;
        }
        VoxelShape getShape(BlockGetter level, BlockPos pos) {
            return Shapes.box(0, 0, 0, 1, snowLayers / 8., 1);
        }
        boolean isSource() { return height >= .875f; }
        float getHeight(BlockGetter level, BlockPos pos) { return height; }
        Vec3 getFlow(BlockGetter level, BlockPos pos) { return getInstance().flow; }
        MapColor getMapColor(BlockGetter level, BlockPos pos) {
            getInstance().tints.add(pos.immutable());
            return color;
        }
    }

    static final Cell AIR = new Cell(true, false, MapColor.NONE, 0);
    static final Cell WATER = new Cell(false, false, MapColor.WATER, .875f);
    static final TagKey<?> WATER_TAG = null;
    final List<BlockPos> reads = new ArrayList<>(), tints = new ArrayList<>();
    Function<BlockPos, Cell> sample = pos -> AIR;
    BiPredicate<Integer, Integer> loaded = (x, z) -> true;
    int chunkChecks;
    Vec3 river, flow = Vec3.ZERO;
    boolean initialized = true;
    final Vector3f forward = new Vector3f(0, 0, 1);
    final ParticleScene gameRenderer = this, player = this, options = this;
    final List<VortexFeed.Item> vortices = new ArrayList<>();
    final List<String> drops = new ArrayList<>();
    Runnable acceptDebris;
    ParticleStatus detail = ParticleStatus.ALL;
    long tick;

    ParticleScene() { ACTIVE.set(this); }
    public void close() { ACTIVE.remove(); }
    static ParticleScene getInstance() { return ACTIVE.get(); }
    ParticleScene mainCamera() { return this; }
    boolean isInitialized() { return initialized; }
    Vector3fc forwardVector() { return forward; }
    Vec3 camera = Vec3.ZERO;
    List<VoxelShape> walls = List.of();
    static void move(SingleQuadParticle leaf, double dx, double dy, double dz) {
        var scene = getInstance();
        var box = leaf.getBoundingBox();
        leaf.move(Shapes.collide(Direction.Axis.X, box, scene.walls, dx), dy,
                Shapes.collide(Direction.Axis.Z, box, scene.walls, dz));
    }
    Vec3 position() { return camera; }
    double getX() { return 0; }
    double getEyeY() { return 0; }
    double getZ() { return 0; }
    static ParticleScene getChunkSource(ClientLevel level) { return getInstance(); }
    boolean hasChunk(int x, int z) {
        chunkChecks++;
        return loaded.test(x, z);
    }
    static Cell getBlockState(ClientLevel level, BlockPos pos) {
        var scene = getInstance();
        scene.reads.add(pos.immutable());
        return scene.sample.apply(pos);
    }
    static Cell getFluidState(ClientLevel level, BlockPos pos) { return getBlockState(level, pos); }
    static Vec3 velocity(BlockGetter level, BlockPos pos) { return getInstance().river; }
    ParticleScene particles() { return this; }
    Object get() { return detail; }
    static long getGameTime(ClientLevel level) { return getInstance().tick; }
    static int getSkyDarken(ClientLevel level) { return 0; }
    static boolean tornadoFunnelEnabled() { return getInstance().funnel; }
    boolean funnel = true;
    // The scene has no chunk cache. Supply a flat soil surface for the axis and skirt.
    static TornadoSkirt.Surface sample(ClientLevel level, double x, double z) {
        return TornadoSkirt.Surface.SOIL;
    }
    static int tornadoLook() { return 4; }
    static boolean tornadoDebrisEnabled() { return true; }
    static List<VortexFeed.Item> feedItems() { return getInstance().vortices; }
    static void addParticle(ClientLevel level, String id, double x, double y, double z,
                            double dx, double dy, double dz) { getInstance().drops.add(id); }
    static void addParticle(ClientLevel level, String id, boolean override, boolean force,
                            double x, double y, double z, double dx, double dy, double dz) {
        if (!id.equals("TORNADO_DEBRIS")) throw new AssertionError(id);
        getInstance().acceptDebris.run();
    }

    static synchronized Class<?> copy(Class<?> type) throws Exception {
        if (COPIES.containsKey(type)) return COPIES.get(type);
        var node = new ClassNode();
        try (var bytes = type.getResourceAsStream(type.getSimpleName() + ".class")) {
            new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG);
        }
        var replacements = new HashMap<String, String>();
        replacements.put(node.name, node.name + "InScene");
        if (type == LeafSurface.class) replacements.put(node.name, HERE + "LeafSurface");
        String hooks = type == RiverLeafParticle.class ? "RiverLeafMixin"
                : type == AshParticle.class ? "AshBedMixin"
                : type == SpringSteamParticle.class || type == SulfurSteamParticle.class ? "SteamParticleMixin" : null;
        if (hooks != null) {
            // Plain JUnit doesn't weave Mixins. Put the actual handlers on the copy.
            var mixin = new ClassNode();
            try (var bytes = type.getResourceAsStream("/org/cheesefries/weather/mixin/" + hooks + ".class")) {
                new ClassReader(bytes).accept(mixin, ClassReader.SKIP_DEBUG);
            }
            mixin.fields.stream().filter(f -> f.name.startsWith("cheesefries$")).forEach(node.fields::add);
            mixin.methods.stream().filter(m -> m.name.startsWith("cheesefries$")).forEach(node.methods::add);
            replacements.put(mixin.name, replacements.get(node.name));
        }
        // Replace null ClientLevel receiver calls with equivalent static fixture queries.
        for (var method : node.methods) for (var insn : method.instructions.toArray()) {
            if (type == TornadoParticles.class && insn instanceof MethodInsnNode call
                    && call.owner.equals(node.name) && call.name.equals("sample")) {
                call.owner = HERE;
            }
            // The camera expression controls an early return inside the paired tick.
            if (type == RiverLeafParticle.class && method.name.equals("tick")
                    && insn instanceof MethodInsnNode call && call.name.equals("mainCamera")) {
                String camera = "Lnet/minecraft/client/Camera;";
                method.instructions.insert(call, new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name,
                        "cheesefries$activeCamera", "(" + camera + ")" + camera));
                method.instructions.insert(call, new InsnNode(Opcodes.SWAP));
                method.instructions.insert(call, new VarInsnNode(Opcodes.ALOAD, 0));
            }
            if (type == RiverLeafParticle.class && insn instanceof MethodInsnNode call
                    && call.owner.equals(node.name) && call.name.equals("move")) {
                call.setOpcode(Opcodes.INVOKESTATIC);
                call.owner = HERE;
                call.desc = "(Lnet/minecraft/client/particle/SingleQuadParticle;DDD)V";
            }
            // The render-only facing lambda takes a real Camera. Tick tests use a scene
            // camera and never need the billboard rotation.
            if (type == RiverLeafParticle.class && method.name.equals("<clinit>")
                    && insn instanceof InvokeDynamicInsnNode lambda && lambda.name.equals("setRotation"))
                method.instructions.set(lambda, new InsnNode(Opcodes.ACONST_NULL));
            // Record the actual particle ID sent to the world without class-initializing registries.
            if (insn instanceof FieldInsnNode field && field.getOpcode() == Opcodes.GETSTATIC
                    && (field.owner.equals("net/minecraft/world/level/material/Fluids")
                    || field.owner.equals("net/minecraft/world/level/block/Blocks")
                    && (field.name.equals("SNOW") || field.name.equals("POWDER_SNOW"))
                    || field.desc.equals("Lnet/minecraft/core/particles/SimpleParticleType;")))
                method.instructions.set(field, new LdcInsnNode(field.name));
            if (insn instanceof MethodInsnNode call && call.owner.equals(LEVEL)
                    && List.of("getBlockState", "getFluidState", "getChunkSource", "getGameTime", "getSkyDarken", "addParticle").contains(call.name)) {
                call.setOpcode(Opcodes.INVOKESTATIC);
                call.owner = HERE;
                call.desc = "(L" + LEVEL + ";" + call.desc.substring(1)
                        .replace("Lnet/minecraft/core/particles/ParticleOptions;", "Ljava/lang/String;");
            }
        }
        if (hooks != null || node.name.endsWith("/WindLeafMixin") || node.name.endsWith("/WindSurveyMixin"))
            replacements.put(Type.getInternalName(LeafSurface.class), Type.getInternalName(copy(LeafSurface.class)));
        if (node.name.endsWith("/CrownChunkMixin") || node.name.endsWith("/WindSurveyMixin")
                || node.name.endsWith("/RiverSeedMixin")) {
            node.access &= ~Opcodes.ACC_ABSTRACT;
            replacements.put(node.name, HERE + type.getSimpleName());
        }
        if (node.name.equals("org/cheesefries/weather/mixin/WindLeafMixin")) {
            // Give the copied handler a concrete falling leaf with the same constructor.
            node.access &= ~Opcodes.ACC_ABSTRACT;
            replacements.put(node.name, HERE + "WindLeaf");
            replacements.put(node.superName, Type.getInternalName(WindLeafCollisionTests.Leaf.class));
        }
        if (type == VentSmokeParticle.class)
            replacements.put(Type.getInternalName(VentShimmerParticle.class), Type.getInternalName(copy(VentShimmerParticle.class)));
        for (String ref : List.of("net/minecraft/client/Minecraft", "net/minecraft/client/renderer/GameRenderer",
                "net/minecraft/client/multiplayer/ClientChunkCache",
                "net/minecraft/client/Camera", "net/minecraft/client/player/LocalPlayer",
                "net/minecraft/client/Options", "net/minecraft/client/OptionInstance",
                Type.getInternalName(ParticleSettings.class), Type.getInternalName(StormFunnelRenderer.class),
                "net/minecraft/tags/FluidTags", "org/realisticworldgen/fabric/RiverCurrentRuntime",
                "org/realisticworldgen/fabric/RiverFlow"))
            replacements.put(ref, HERE);
        for (String ref : List.of("net/minecraft/world/level/block/state/BlockState",
                "net/minecraft/world/level/material/FluidState"))
            replacements.put(ref, Type.getInternalName(Cell.class));
        // Fluids.WATER above becomes the field name. In 26.4.1 isSourceOfType
        // accepts a concrete Fluid, so the fixture's argument needs the same remap.
        replacements.put("net/minecraft/world/level/material/Fluid", "java/lang/String");
        var writer = new ClassWriter(0);
        node.accept(new ClassRemapper(writer, new Remapper(Opcodes.ASM9) {
            @Override public String map(String name) { return replacements.getOrDefault(name, name); }
            @Override public String mapFieldName(String owner, String name, String descriptor) {
                if (owner.equals("net/minecraft/tags/FluidTags") && name.equals("WATER")) return "WATER_TAG";
                return name;
            }
        }));
        var result = MethodHandles.lookup().defineClass(writer.toByteArray());
        COPIES.put(type, result);
        return result;
    }

    SingleQuadParticle spawn(Class<?> type, String factory, double y, double dx, double dy, double dz) throws Exception {
        var method = copy(type).getDeclaredMethod(factory, FabricSpriteSet.class);
        var provider = (ParticleProvider<?>) method.invoke(null, ParticleLifecycleTests.SPRITES);
        var p = (SingleQuadParticle) provider.createParticle(null, null, -.2, y, 2.5, dx, dy, dz, RandomSource.create(243));
        disableCollisions(p);
        return p;
    }

    static void disableCollisions(Particle p) throws Exception {
        var physics = Particle.class.getDeclaredField("hasPhysics");
        physics.setAccessible(true);
        physics.setBoolean(p, false);
    }

    static float value(SingleQuadParticle p, String name) throws Exception {
        var field = SingleQuadParticle.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.getFloat(p);
    }
}

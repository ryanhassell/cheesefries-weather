package org.cheesefries.weather;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/** Replaces just the vanilla star draw, inside its original subpass and celestial transform. */
public final class NightSkyRenderer implements AutoCloseable {
    private static final NightSkyOptions OPTIONS = NightSkyOptions.load(
            FabricLoader.getInstance().getConfigDir().resolve("cheesefries-weather.properties"));
    private static final RenderStateDataKey<Double> TIME = RenderStateDataKey.create();

    private static final RenderStateDataKey<Boolean> SCOPED = RenderStateDataKey.create();
    private static final RenderStateDataKey<Float> LENS = RenderStateDataKey.create();
    private static final Identifier TELESCOPE = Identifier.fromNamespaceAndPath("realistic_worldgen", "telescope");

    private static final class Pipeline {
        static final RenderPipeline STARS = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath("cheesefries_weather", "pipeline/night_sky"))
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withVertexShader("core/position_color").withFragmentShader("core/position_color")
                .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                .withColorTargetState(new ColorTargetState(java.util.Optional.of(BlendFunction.OVERLAY),
                        ColorTargetState.WRITE_COLOR))
                .withCull(false).build();
    }

    static boolean enabled() { return OPTIONS.enabled(); }

    private GpuBuffer mesh;
    private boolean failed;
    private double tick;
    private float lens, clear, starAngle, observedAngle;
    private boolean scoped;
    private int observed = -1;

    // Keep the clock with the extracted frame. A render thread never reads a live level.
    public static void extract(ClientLevel level, float partial, SkyRenderState state) {
        if (OPTIONS.enabled()) {
            state.setData(TIME, level.dimension() == Level.OVERWORLD
                    ? level.getGameTime() + (double) partial : Double.NaN);
            var client = Minecraft.getInstance();
            var player = client.player;
            boolean looking = player != null && player.level() == level && player.isScoping()
                    && client.options.getCameraType().isFirstPerson()
                    && (player.getUseItem().isEmpty() && player.getMainHandItem().isEmpty()
                        || TELESCOPE.equals(BuiltInRegistries.ITEM.getKey(player.getUseItem().getItem())));
            state.setData(SCOPED, looking);
            if (looking && OPTIONS.shootingStars()) {
                var window = client.getWindow();
                state.setData(LENS, client.gui.hud.isHidden() ? 0f : MeteorWatch.radius(
                        client.gameRenderer.mainCamera().getFov(), window.getWidth(), window.getHeight()));
            }
        }
    }

    public void prepare(SkyRenderState state) {
        if (mesh != null || failed || !OPTIONS.enabled() || !Double.isFinite(state.getDataOrDefault(TIME, Double.NaN))) return;
        var data = MemoryUtil.memAlloc(NightSky.BYTES);
        try {
            NightSky.build(data);
            mesh = RenderSystem.getDevice().createBuffer(() -> "Weather night sky", GpuBuffer.USAGE_VERTEX, data.flip());
        } catch (RuntimeException e) {
            fallback(e);
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    public void begin(SkyRenderState state) {
        tick = mesh == null ? Double.NaN : state.getDataOrDefault(TIME, Double.NaN);
        clear = state.rainBrightness;
        scoped = mesh != null && state.getDataOrDefault(SCOPED, false);
        lens = scoped && OPTIONS.shootingStars() ? state.getDataOrDefault(LENS, 0f) : 0;
        observed = -1;
        starAngle = state.starAngle;
        observedAngle = Float.NaN;
    }

    // Also clear the lock on daylight frames, when vanilla skips renderStars entirely.
    public void finish() {
        ConstellationJournal.observe(observed, observedAngle);
    }

    public boolean draw(RenderPass pass, PoseStack poses, float stars) {
        if (failed || !Double.isFinite(tick)) return false;
        float light = NightSky.light(stars, clear);
        if (light <= 0) return true;
        try {
            var pipeline = RenderSystem.getCompiledPipelineNullable(Pipeline.STARS, pass.activeSubpass());
            if (pipeline == null) return false;
            pass.setPipeline(pipeline);
        } catch (RuntimeException e) {
            fallback(e);
            return false;
        }
        RenderSystem.bindDefaultUniforms(pass);
        pass.setVertexBuffer(0, mesh.slice());
        Matrix4f sky = RenderSystem.getModelViewMatrixCopy().mul(poses.last().pose());
        drawRange(pass, sky, light, 0, NightSky.SKY);
        if (scoped && light >= .25f) {
            observedAngle = starAngle;
            observed = NightSky.target(sky);
            if (observed >= 0) {
                drawRange(pass, sky, light * NightSky.lineLight(sky, observed),
                        NightSky.firstLine(observed), NightSky.lineCount(observed));
            }
        }
        var streak = OPTIONS.shootingStars() ? NightSky.meteor(tick) : null;
        if (streak != null) {
            // The local horizon, unlike the star pattern, doesn't travel with sidereal time.
            Matrix4f transform = streak.orient(RenderSystem.getModelViewMatrixCopy());
            drawRange(pass, transform, light * streak.intensity(), NightSky.SKY, NightSky.METEOR);
            if (lens > 0 && observed < 0)
                ConstellationJournal.meteors.offer(MeteorWatch.project(tick, streak, transform, lens, light, clear));
        }
        return true;
    }

    private static void drawRange(RenderPass pass, Matrix4f transform, float light, int first, int count) {
        pass.setUniform("DynamicTransforms", RenderSystem.getDynamicUniforms()
                .writeTransform(transform, new Vector4f(light, light, light, 1)));
        pass.draw(count, 1, first, 0);
    }

    private void fallback(RuntimeException cause) {
        failed = true;
        System.getLogger("cheesefries_weather").log(System.Logger.Level.WARNING, "Using vanilla stars", cause);
    }

    @Override public void close() {
        if (mesh != null) mesh.close();
        mesh = null;
    }
}

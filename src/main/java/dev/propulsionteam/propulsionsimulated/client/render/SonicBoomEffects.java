package dev.propulsionteam.propulsionsimulated.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.createpropulsionsimulated.client.sound.ThrusterLoopSoundController;
import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.PropulsionConfig;
import dev.propulsionteam.propulsionsimulated.network.ShockConePacket;
import dev.propulsionteam.propulsionsimulated.network.SonicBoomPacket;
import dev.propulsionteam.propulsionsimulated.registries.PropulsionSoundEvents;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@EventBusSubscriber(modid = CreatePropulsion.ID, value = Dist.CLIENT)
public final class SonicBoomEffects {
    private static final Map<UUID, SonicBoomEffects> ACTIVE = new HashMap<>();
    private static ShaderInstance shader;
    private ShockConePacket cone;
    private ShockConePacket pulse;
    private long updated;
    private long crossed;

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(CreatePropulsion.ID, "shock_cone"),
                DefaultVertexFormat.POSITION_TEX_COLOR), instance -> shader = instance);
    }

    public static void play(SonicBoomPacket packet) {
        var mc = Minecraft.getInstance();
        float volume = packet.volume() * PropulsionConfig.SONIC_BOOM_VOLUME.get().floatValue();
        if (mc.level == null || volume <= 0) return;
        boolean onboard = packet.origin() == null;
        Vec3 pos = onboard ? Vec3.ZERO : packet.origin();
        mc.getSoundManager().play(new SimpleSoundInstance(PropulsionSoundEvents.SONIC_BOOM.get().getLocation(),
                SoundSource.BLOCKS, volume, packet.pitch(), SoundInstance.createUnseededRandom(), false, 0,
                SoundInstance.Attenuation.NONE, pos.x, pos.y, pos.z, onboard));
        ThrusterLoopSoundController.duckForBoom(mc.level.getGameTime(), volume);
    }

    public static void show(ShockConePacket packet) {
        var level = Minecraft.getInstance().level;
        if (level == null || !PropulsionConfig.SONIC_BOOM_VISUALS.get()) return;
        var effect = ACTIVE.computeIfAbsent(packet.ship(), ignored -> new SonicBoomEffects());
        effect.cone = packet;
        effect.updated = level.getGameTime();
        if (packet.crossing() != null) {
            effect.pulse = packet;
            effect.crossed = effect.updated;
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) ACTIVE.clear();
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (ACTIVE.isEmpty()) return;
        var level = Minecraft.getInstance().level;
        if (level == null || !PropulsionConfig.SONIC_BOOM_VISUALS.get()) {
            ACTIVE.clear();
            return;
        }
        long now = level.getGameTime();
        ACTIVE.values().removeIf(effect -> {
            if (now - effect.crossed >= 16) effect.pulse = null;
            return now < effect.updated || (effect.pulse == null && now - effect.updated >= 8);
        });
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || ACTIVE.isEmpty()
                || shader == null || IrisRendering.isShadowPass()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var container = SubLevelContainer.getContainer(mc.level);
        if (container == null) return;
        Vec3 camera = event.getCamera().getPosition();
        double now = (double) mc.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var vertices = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (var effect : ACTIVE.values()) {
            var ship = container.getSubLevel(effect.cone.ship());
            if (ship instanceof ClientSubLevel client && !ship.isRemoved()) {
                var center = client.renderPose().position();
                effect.drawCone(vertices, new Vec3(center.x(), center.y(), center.z()).subtract(camera), now);
            }
            if (effect.pulse != null) effect.drawRing(vertices, camera, now);
        }
        var mesh = vertices.build();
        if (mesh == null) return;
        shader.safeGetUniform("ModelViewMat").set(event.getModelViewMatrix());
        shader.safeGetUniform("ProjMat").set(event.getProjectionMatrix());
        shader.safeGetUniform("Time").set((float) (now % 1200) / 20);
        try (var pass = new WorldEffectPass(mc.getMainRenderTarget())) {
            pass.draw(shader, mesh);
        }
    }

    private void drawCone(VertexConsumer vertices, Vec3 center, double now) {
        float age = pulse == null ? 1 : Math.clamp((float) (now - crossed) / 16, 0, 1);
        float burst = (1 - age) * (1 - age);
        float steady = PropulsionConfig.PERSISTENT_SHOCK_CONE.get() ? Math.clamp((float) (updated + 8 - now) / 4, 0, 1) : 0;
        float alpha = cone.strength() * (0.11f * steady + 0.65f * burst);
        if (alpha < 0.004f) return;
        float radius = cone.radius();
        float slope = (float) Math.sqrt(Math.max(0, cone.mach() * cone.mach() - 1));
        float spread = radius * (2.4f + burst) / Math.max(1, slope / 5);
        float length = spread * slope + radius * (0.15f + 3 * age) * burst;
        var transform = orient(center, cone.direction()).translate(0, 0, radius * 0.65f);
        band(vertices, transform, radius * 0.55f, radius * 0.55f + spread, length, alpha, false);
    }

    private void drawRing(VertexConsumer vertices, Vec3 camera, double now) {
        float age = Math.clamp((float) (now - crossed) / 16, 0, 1);
        float radius = pulse.radius() + age * 0.8f * pulse.soundSpeed();
        float width = Math.min(radius, pulse.radius() * 0.7f + radius * 0.025f);
        float alpha = pulse.strength() * (1 - age) * (1 - age) * 0.55f;
        if (alpha < 0.004f) return;
        var transform = orient(pulse.crossing().subtract(camera), pulse.direction());
        band(vertices, transform, radius - width, radius + width, width, alpha, true);
    }

    private static Matrix4f orient(Vec3 center, Vec3 axis) {
        return new Matrix4f().translation((float) center.x, (float) center.y, (float) center.z)
                .rotate(new Quaternionf().rotationTo(0, 0, 1, (float) axis.x, (float) axis.y, (float) axis.z));
    }

    private static void band(VertexConsumer vertices, Matrix4f pose, float inner, float outer, float length, float alpha, boolean ring) {
        int count = ring ? 96 : 48;
        float x = 1, y = 0;
        for (int i = 0; i < count; i++) {
            float u = (float) i / count, next = (float) (i + 1) / count;
            float nx = (float) Math.cos(next * Math.TAU), ny = (float) Math.sin(next * Math.TAU);
            float kind = ring ? 1 : 0;
            vertices.addVertex(pose, x * inner, y * inner, 0).setUv(u, 0).setColor(kind, 1, 1, alpha);
            vertices.addVertex(pose, nx * inner, ny * inner, 0).setUv(next, 0).setColor(kind, 1, 1, alpha);
            vertices.addVertex(pose, nx * outer, ny * outer, -length).setUv(next, 1).setColor(kind, 1, 1, alpha);
            vertices.addVertex(pose, x * outer, y * outer, -length).setUv(u, 1).setColor(kind, 1, 1, alpha);
            x = nx;
            y = ny;
        }
    }
}

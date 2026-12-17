package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.PropulsionConfig;
import dev.propulsionteam.propulsionsimulated.client.render.IrisRendering;
import dev.propulsionteam.propulsionsimulated.client.render.WorldEffectPass;
import dev.propulsionteam.propulsionsimulated.debug.PropulsionDebug;
import dev.propulsionteam.propulsionsimulated.debug.routes.MainDebugRoute;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.block.BlockSubLevelLiftProvider;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.mixinterface.clip_overwrite.ClipContextExtension;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3d;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = CreatePropulsion.ID, value = Dist.CLIENT)
public final class AerodynamicsDebugRenderer {
    private static final int RANGE = 32;
    private static final int MAX_FANS = 128;
    private static final int MAX_HULLS = 8;
    private static final Map<LevelPlot, HullView> HULLS = new WeakHashMap<>();
    private static final Map<EncasedFanBlockEntity, Motion[]> FANS = new WeakHashMap<>();
    private static final List<Trace> TRACES = new ArrayList<>();
    private static ShaderInstance shader;
    private static ClientLevel level;
    private static final Preview TUNNEL = new Preview();
    private static final WaveProfile FAN_SAMPLE = new WaveProfile();
    private static Component readout;
    private static Component breakdown;

    private static final class Preview {
        final WaveProfile profile = new WaveProfile();
        AtmosphericEnvironment air;
        double pressure, friction, wave;

        void reset() {
            air = null;
            pressure = friction = wave = 0;
        }
    }

    private static final class HullView {
        final HullCache hull = new HullCache();
        final Motion[] motion = Motion.lanes(HullStreamlines.MAX_PATHS);
        final Map<Vec3, HullStreamlines> fanFlows = new HashMap<>();
        Vec3 up = new Vec3(0, 1, 0);
        long updated = Long.MIN_VALUE;
    }

    private static HullView hullView(ClientSubLevel ship) {
        var view = HULLS.computeIfAbsent(ship.getPlot(), ignored -> new HullView());
        long tick = level.getGameTime();
        if (view.updated != tick) {
            view.updated = tick;
            view.fanFlows.clear();
            view.hull.update(ship.getPlot(), tick);
        }
        return view;
    }

    private record FanHit(ClientSubLevel ship, HullBuilder.Panel panel, Vec3 start, Vec3 end, Vec3 axis,
                          double speed, Motion motion, double rate) {}

    private static final class Motion {
        Vec3[] previous;
        double phase, rate;
        long tick = Long.MIN_VALUE;

        static Motion[] lanes(int count) {
            Motion[] lanes = new Motion[count];
            for (int i = 0; i < count; i++) {
                lanes[i] = new Motion();
                lanes[i].phase = i * 0.381966;
            }
            return lanes;
        }

        Trace trace(ClientSubLevel ship, Vec3[] points, double speed) {
            Vec3[] before = tick == level.getGameTime() - 1 ? previous : null;
            tick = level.getGameTime();
            phase = (phase + rate) % 1;
            rate = speed / 20;
            previous = points;
            if (before != null && (before.length != points.length || before[0].distanceToSqr(points[0]) > 4
                    || before[before.length - 1].distanceToSqr(points[points.length - 1]) > 4)) before = null;
            return new Trace(ship, points, before, phase, rate);
        }
    }

    private record Trace(ClientSubLevel ship, Vec3[] points, Vec3[] before, double phase, double rate) {
        Vec3 point(int i, float partial) {
            Vec3 point = points[i];
            return before == null ? point : before[i].lerp(point, partial);
        }
    }

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(CreatePropulsion.ID, "airflow"),
                DefaultVertexFormat.POSITION_TEX_COLOR), instance -> shader = instance);
    }

    public static void invalidate(LevelPlot plot) {
        HullView view = HULLS.get(plot);
        if (view != null) view.hull.dirty = true;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    private static void clear() {
        level = null;
        readout = null;
        breakdown = null;
        HULLS.clear();
        FANS.clear();
        TRACES.clear();
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        boolean enabled = PropulsionDebug.isDebug(MainDebugRoute.AERODYNAMICS);
        if (level != null && (mc.level != level || !enabled)) clear();
        if (!enabled || mc.level == null || mc.isPaused()) return;
        level = mc.level;
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        boolean allArrows = PropulsionConfig.DEBUG_ALL_AIRFLOW_ARROWS.get();
        TRACES.clear();
        readout = null;
        TUNNEL.reset();
        var hits = new FanScan(camera, allArrows).collect();
        if (allArrows) collectFlight(camera);
        if (hits.isEmpty()) return;
        var focused = focusedShip(mc);
        ClientSubLevel target = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (var hit : hits) {
            if (hit.ship == focused) {
                target = focused;
                break;
            }
            double distance = hit.ship.boundingBox().toMojang().distanceToSqr(camera);
            if (distance < nearest) {
                nearest = distance;
                target = hit.ship;
            }
        }
        for (var hit : hits) {
            if (hit.ship != target && !allArrows) continue;
            var view = HULLS.get(hit.ship.getPlot());
            if (hit.ship == focused) sampleFan(hit, view.hull);
            var pose = hit.ship.logicalPose();
            var lines = view.fanFlows.computeIfAbsent(hit.axis, key ->
                    new HullStreamlines(view.hull.panels, pose.transformNormalInverse(key), new Vec3(0, 1, 0)));
            TRACES.add(hit.motion.trace(hit.ship, lines.fan(pose.transformPositionInverse(hit.start)), hit.rate));
        }
        if (TUNNEL.air == null) return;
        double units = PropulsionConfig.getThrustUnitsPerPnOrDefault();
        var air = TUNNEL.air;
        readout = Component.translatable("createpropulsion.debug.mach",
                air.speedOfSound() > 0 ? String.format(Locale.ROOT, "%.2f", air.mach()) : "--",
                Component.translatable("createpropulsion.debug.regime." + air.flightRegime()),
                format((TUNNEL.pressure + TUNNEL.friction + TUNNEL.wave) / units));
        breakdown = Component.translatable("createpropulsion.debug.drag",
                format(TUNNEL.pressure / units), format(TUNNEL.friction / units), format(TUNNEL.wave / units));
    }

    private static ClientSubLevel focusedShip(Minecraft mc) {
        var camera = mc.gameRenderer.getMainCamera();
        Vec3 start = camera.getPosition();
        Vec3 end = start.add(new Vec3(camera.getLookVector()).scale(RANGE));
        var hit = level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, CollisionContext.empty()));
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        return Sable.HELPER.getContaining(level, hit.getBlockPos()) instanceof ClientSubLevel ship ? ship : null;
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }

    private static void collectFlight(Vec3 camera) {
        var container = SubLevelContainer.getContainer(level);
        if (container == null) return;
        int count = 0;
        for (ClientSubLevel ship : container.getAllSubLevels()) {
            if (ship.isRemoved() || ship.boundingBox().toMojang().distanceToSqr(camera) > RANGE * RANGE) continue;
            var pose = ship.logicalPose();
            Vector3d flow = AtmosphericEnvironment.relativeVelocity(level, pose.rotationPoint(), new Vector3d());
            var air = AtmosphericEnvironment.at(level, pose.position(), flow.length());
            if (!(air.airspeed() >= 0.1 && air.pressure() > 0)) continue;
            if (++count > MAX_HULLS) break;
            var view = hullView(ship);
            if (view.hull.panels == null || view.hull.panels.isEmpty()) continue;
            pose.transformNormalInverse(flow);
            var lines = new HullStreamlines(view.hull.panels, new Vec3(-flow.x, -flow.y, -flow.z), view.up);
            view.up = lines.up;
            double speed = Math.min(3.5, 0.6 + 0.5 * Math.log1p(air.airspeed()));
            var paths = lines.flight();
            for (int i = 0; i < paths.length; i++) {
                if (paths[i] != null) TRACES.add(view.motion[i].trace(ship, paths[i], speed));
            }
        }
    }

    private static final class FanScan {
        final Vec3 camera;
        final boolean allArrows;
        final List<FanHit> hits = new ArrayList<>();
        int fans;

        FanScan(Vec3 camera, boolean allArrows) {
            this.camera = camera;
            this.allArrows = allArrows;
        }

        List<FanHit> collect() {
            BlockPos center = BlockPos.containing(camera);
            for (int x = (center.getX() - RANGE) >> 4; x <= (center.getX() + RANGE) >> 4; x++) {
                for (int z = (center.getZ() - RANGE) >> 4; z <= (center.getZ() + RANGE) >> 4; z++) {
                    scan(level.getChunkSource().getChunkNow(x, z), null);
                    if (fans >= MAX_FANS) return hits;
                }
            }
            var container = SubLevelContainer.getContainer(level);
            if (container == null) return hits;
            for (ClientSubLevel source : container.getAllSubLevels()) {
                if (source.isRemoved() || source.boundingBox().toMojang().distanceToSqr(camera) > RANGE * RANGE) continue;
                for (var holder : source.getPlot().getLoadedChunks()) {
                    scan(holder.getChunk(), source);
                    if (fans >= MAX_FANS) return hits;
                }
            }
            return hits;
        }

        private void scan(LevelChunk chunk, ClientSubLevel source) {
            if (chunk == null) return;
            var pose = source == null ? null : source.logicalPose();
            for (var block : chunk.getBlockEntities().values()) {
                if (!(block instanceof EncasedFanBlockEntity fan) || fan.isRemoved() || fan.getSpeed() == 0) continue;
                var current = fan.getAirCurrent();
                if (current == null || (!allArrows && !current.pushing) || current.direction == null
                        || !(current.maxDistance > 0) || !Float.isFinite(current.maxDistance)) continue;
                var outlet = FanOutlet.at(Vec3.atCenterOf(fan.getBlockPos()), Vec3.atLowerCornerOf(current.direction.getNormal()), pose);
                if (outlet.center.distanceToSqr(camera) > RANGE * RANGE) continue;
                traceFan(fan, source, outlet, this);
                if (++fans >= MAX_FANS) return;
            }
        }
    }

    record FanOutlet(Vec3 center, Vec3 facing, Vec3 u, Vec3 v) {
        static FanOutlet at(Vec3 center, Vec3 facing, Pose3dc pose) {
            Vec3 u = facing.y == 0 ? new Vec3(0, 0.25, 0) : new Vec3(0.25, 0, 0);
            Vec3 v = facing.cross(u);
            if (pose != null) {
                center = pose.transformPosition(center);
                facing = pose.transformNormal(facing);
                u = pose.transformNormal(u);
                v = pose.transformNormal(v);
            }
            return new FanOutlet(center, facing, u, v);
        }

        Vec3 start(int lane) {
            return center.add(facing.scale(0.5)).add(u.scale((lane & 1) == 0 ? -1 : 1)).add(v.scale(lane < 2 ? -1 : 1));
        }
    }

    private static void traceFan(EncasedFanBlockEntity fan, ClientSubLevel source, FanOutlet outlet, FanScan scan) {
        var current = fan.getAirCurrent();
        Vec3 axis = outlet.facing.normalize();
        double range = current.maxDistance * outlet.facing.length();
        var motion = FANS.computeIfAbsent(fan, ignored -> Motion.lanes(4));
        double rpm = Math.abs(fan.getSpeed());
        double rate = Math.clamp(rpm / 96, 0.45, 3.5);
        Vec3 delta = axis.scale(Math.min(range, RANGE * 2));
        Vec3 offset = source == null ? Vec3.ZERO : axis.scale(Math.min(0.0001, range * 0.5));
        for (int i = 0; i < motion.length; i++) {
            Vec3 start = outlet.start(i);
            Vec3 end = start.add(delta);
            var clip = new ClipContext(start.add(offset), end.add(offset), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty());
            ((ClipContextExtension) clip).sable$setIgnoreMainLevel(source == null);
            var hit = level.clip(clip);
            if (hit.getType() == HitResult.Type.BLOCK) {
                end = Sable.HELPER.projectOutOfSubLevel(level, hit.getLocation());
                if (current.pushing && Sable.HELPER.getContaining(level, hit.getBlockPos()) instanceof ClientSubLevel ship
                        && !ship.isRemoved() && ship.boundingBox().toMojang().distanceToSqr(scan.camera) <= RANGE * RANGE) {
                    var panel = hitPanel(ship, hit);
                    if (panel != null) {
                        double speed = rpm * 20 / 512 * range / (0.5 + start.distanceTo(end));
                        scan.hits.add(new FanHit(ship, panel, start, end, axis, speed, motion[i], rate));
                        continue;
                    }
                }
            }
            if (scan.allArrows) {
                if (source != null) {
                    start = source.logicalPose().transformPositionInverse(start);
                    end = source.logicalPose().transformPositionInverse(end);
                }
                TRACES.add(motion[i].trace(source, current.pushing ? new Vec3[]{start, end} : new Vec3[]{end, start}, rate));
            }
        }
    }

    private static HullBuilder.Panel hitPanel(ClientSubLevel ship, BlockHitResult hit) {
        if (level.getBlockState(hit.getBlockPos()).getBlock() instanceof BlockSubLevelLiftProvider) return null;
        var hull = hullView(ship).hull;
        if (hull.panels == null) return null;
        Vec3 local = hit.getLocation();
        var face = hit.getDirection();
        int index = face.getAxis().ordinal();
        HullBuilder.Panel closest = null;
        double best = Double.POSITIVE_INFINITY;
        for (var panel : hull.panels) {
            if (panel.axis() != index || panel.normal().get(index) * face.getAxisDirection().getStep() <= 0) continue;
            double distance = panel.position().distanceSquared(local.x, local.y, local.z);
            if (distance < best) {
                closest = panel;
                best = distance;
            }
        }
        return closest;
    }

    private static void sampleFan(FanHit hit, HullCache hull) {
        Vec3 end = hit.end;
        Vec3 axis = hit.axis;
        double speed = hit.speed;
        Vector3d point = new Vector3d(end.x, end.y, end.z);
        Vector3d velocity = new Vector3d(axis.x, axis.y, axis.z).mul(-speed);
        hit.ship.logicalPose().transformNormalInverse(velocity);
        var air = AtmosphericEnvironment.at(level, point, speed);
        var drag = MachDrag.configured(air);
        var profile = FAN_SAMPLE;
        if (TUNNEL.air == null || speed > TUNNEL.air.airspeed()) {
            TUNNEL.air = air;
            profile = TUNNEL.profile;
        }
        if (profile == TUNNEL.profile || drag.wavePressure() > 0) {
            profile.update(hull.panels, velocity);
            if (profile.peak > 0) TUNNEL.wave += 0.25 * drag.wavePressure() * profile.waveArea / profile.peak;
        }
        var panel = hit.panel;
        Vector3d load = new Vector3d();
        double magnitude = AerodynamicForces.panelLoad(panel, velocity, drag, load);
        double strength = load.length() / panel.area();
        if (!(strength > 0.001) || !Double.isFinite(strength)) return;
        double scale = 0.25 / (velocity.length() * panel.area());
        double pressure = magnitude * panel.normal().dot(velocity) * scale;
        TUNNEL.pressure += pressure;
        TUNNEL.friction += Math.max(0, -load.dot(velocity) * scale - pressure);
    }

    @SubscribeEvent
    public static void renderHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (readout == null || mc.options.hideGui || mc.level != level || !PropulsionDebug.isDebug(MainDebugRoute.AERODYNAMICS)) return;
        var graphics = event.getGuiGraphics();
        graphics.drawString(mc.font, readout, 8, 8, 0xffffcf66, true);
        graphics.drawString(mc.font, breakdown, 8, 19, 0xffffffff, true);
        var profile = TUNNEL.profile;
        if (profile.peak <= 0) return;
        graphics.fill(8, 31, 8 + profile.areas.length * 4, 57, 0x99000000);
        for (int i = 0; i < profile.areas.length; i++) {
            int height = (int) Math.round(24 * profile.areas[i] / profile.peak);
            int x = 8 + i * 4;
            graphics.fill(x, 56 - height, x + 3, 56, 0xff38eaff);
        }
        graphics.drawString(mc.font, Component.translatable("createpropulsion.debug.profile",
                String.format(Locale.ROOT, "%.2f", profile.peak)), 8, 59, 0xff80efff, true);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || TRACES.isEmpty() || shader == null
                || level != Minecraft.getInstance().level || !PropulsionDebug.isDebug(MainDebugRoute.AERODYNAMICS)
                || IrisRendering.isShadowPass()) return;
        Vec3 camera = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var vertices = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Trace trace : TRACES) {
            if (trace.ship != null && trace.ship.isRemoved()) continue;
            ribbon(vertices, trace, camera, partial);
        }
        var mesh = vertices.build();
        if (mesh == null) return;
        shader.safeGetUniform("ModelViewMat").set(event.getModelViewMatrix());
        shader.safeGetUniform("ProjMat").set(event.getProjectionMatrix());
        try (var pass = new WorldEffectPass(Minecraft.getInstance().getMainRenderTarget())) {
            RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
            pass.draw(shader, mesh);
        }
    }

    private static void ribbon(VertexConsumer vertices, Trace trace, Vec3 camera, float partial) {
        var pose = trace.ship == null ? null : trace.ship.renderPose();
        Vec3[] points = trace.points;
        Vec3 start = trace.point(0, partial);
        Vec3 p = (pose == null ? start : pose.transformPosition(start)).subtract(camera);
        Vec3 previous = p, side = Vec3.ZERO;
        float u = (float) (-trace.phase - trace.rate * partial);
        int previousColor = 0;
        double spacing = points.length == 2 ? Math.clamp(points[0].distanceTo(points[1]), 0.5, 2) : 2.4;
        for (int i = 0; i < points.length; i++) {
            Vec3 next = p;
            if (i + 1 < points.length) {
                Vec3 point = trace.point(i + 1, partial);
                next = (pose == null ? point : pose.transformPosition(point)).subtract(camera);
            }
            Vec3 across = next.subtract(previous).cross(p).normalize();
            if (across.dot(side) < 0) across = across.reverse();
            across = across.scale(Math.clamp(0.095 + p.length() * 0.004, 0.095, 0.22));
            int alpha = points.length == 2 ? 255 : Math.min(255, 85 * Math.min(i, points.length - 1 - i));
            int color = (alpha << 24) | 0x80efff;
            if (i > 0) {
                float v = u + (float) (p.distanceTo(previous) / spacing);
                vertex(vertices, previous.subtract(side), u, -1, previousColor);
                vertex(vertices, previous.add(side), u, 1, previousColor);
                vertex(vertices, p.add(across), v, 1, color);
                vertex(vertices, p.subtract(across), v, -1, color);
                u = v;
            }
            previousColor = color;
            previous = p;
            p = next;
            side = across;
        }
    }

    private static void vertex(VertexConsumer vertices, Vec3 p, float u, float side, int color) {
        vertices.addVertex((float) p.x, (float) p.y, (float) p.z).setUv(u, side).setColor(color);
    }
}

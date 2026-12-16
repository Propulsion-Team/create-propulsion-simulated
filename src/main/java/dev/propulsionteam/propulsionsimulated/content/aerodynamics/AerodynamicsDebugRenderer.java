package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.PropulsionConfig;
import dev.propulsionteam.propulsionsimulated.debug.PropulsionDebug;
import dev.propulsionteam.propulsionsimulated.debug.routes.MainDebugRoute;
import dev.propulsionteam.propulsionsimulated.registries.PropulsionRenderTypes;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.block.BlockSubLevelLiftProvider;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinterface.clip_overwrite.ClipContextExtension;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = CreatePropulsion.ID, value = Dist.CLIENT)
public final class AerodynamicsDebugRenderer {
    private static final int RANGE = 32;
    private static final int MAX_FANS = 128;
    private static final int MAX_HULLS = 8;
    private static final Map<LevelPlot, HullCache> HULLS = new WeakHashMap<>();
    private static final List<Trace> TRACES = new ArrayList<>();
    private static ClientLevel level;
    private static final Preview FLIGHT = new Preview();
    private static final Preview TUNNEL = new Preview();
    private static final WaveProfile FAN_SAMPLE = new WaveProfile();
    private static Component readout;
    private static Component breakdown;

    private static final class Preview {
        final WaveProfile profile = new WaveProfile();
        AtmosphericEnvironment air;
        int samples;
        double pressure, friction, wave;

        void reset() {
            air = null;
            samples = 0;
            pressure = friction = wave = 0;
        }
    }

    private record Trace(Vec3 start, Vec3 end, int color, double speed) {}

    public static void invalidate(LevelPlot plot) {
        HullCache hull = HULLS.get(plot);
        if (hull != null) hull.dirty = true;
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
        TRACES.clear();
        FLIGHT.reset();
        TUNNEL.reset();
        double nearest = Double.POSITIVE_INFINITY;
        var container = SubLevelContainer.getContainer(level);
        if (container != null) {
            int count = 0;
            for (ClientSubLevel ship : container.getAllSubLevels()) {
                if (ship.isRemoved() || ship.boundingBox().toMojang().distanceToSqr(camera) > RANGE * RANGE) continue;
                if (++count > MAX_HULLS) break;
                var hull = HULLS.computeIfAbsent(ship.getPlot(), ignored -> new HullCache());
                hull.update(ship.getPlot(), level.getGameTime());
                if (hull.panels == null) continue;
                var pose = ship.logicalPose();
                Vector3d flow = AtmosphericEnvironment.relativeVelocity(level, pose.rotationPoint(), new Vector3d());
                var air = AtmosphericEnvironment.at(level, pose.position(), flow.length());
                var drag = MachDrag.configured(air);
                double distance = ship.boundingBox().toMojang().distanceToSqr(camera);
                Preview preview = null;
                if (distance < nearest && !hull.panels.isEmpty()) {
                    nearest = distance;
                    preview = FLIGHT;
                    preview.reset();
                    preview.air = air;
                    pose.transformNormalInverse(flow);
                    if (flow.lengthSquared() < 0.01) flow.set(0, 0, -1);
                    preview.profile.update(hull.panels, flow);
                    preview.wave = preview.profile.waveArea * drag.wavePressure();
                }
                for (var panel : hull.panels) {
                    Vector3d velocity = AtmosphericEnvironment.relativeVelocity(level, panel.position(), new Vector3d());
                    if (velocity.lengthSquared() < 0.01) continue;
                    Vector3d point = pose.transformPosition(panel.position(), new Vector3d());
                    showLoad(ship, panel, point, velocity, drag, preview, panel.area());
                }
            }
        }
        collectFans(camera);
        Preview preview = TUNNEL.samples > 0 ? TUNNEL : FLIGHT;
        if (preview.air == null) {
            readout = null;
            return;
        }
        double units = PropulsionConfig.getThrustUnitsPerPnOrDefault();
        var air = preview.air;
        Component source = preview == TUNNEL ? Component.translatable("createpropulsion.debug.wind_tunnel", preview.samples)
                : Component.translatable("createpropulsion.debug.flight");
        readout = Component.translatable("createpropulsion.debug.mach", source,
                air.speedOfSound() > 0 ? String.format(Locale.ROOT, "%.2f", air.mach()) : "--",
                Component.translatable("createpropulsion.debug.regime." + air.flightRegime()),
                format((preview.pressure + preview.friction + preview.wave) / units));
        breakdown = Component.translatable("createpropulsion.debug.drag",
                format(preview.pressure / units), format(preview.friction / units), format(preview.wave / units));
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }

    private static void collectFans(Vec3 camera) {
        BlockPos center = BlockPos.containing(camera);
        int fans = 0;
        for (int x = (center.getX() - RANGE) >> 4; x <= (center.getX() + RANGE) >> 4; x++) {
            for (int z = (center.getZ() - RANGE) >> 4; z <= (center.getZ() + RANGE) >> 4; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (var block : chunk.getBlockEntities().values()) {
                    if (!(block instanceof EncasedFanBlockEntity fan) || fan.isRemoved() || fan.getSpeed() == 0
                            || !fan.getBlockPos().closerToCenterThan(camera, RANGE)) continue;
                    var current = fan.getAirCurrent();
                    if (current == null || current.direction == null || !(current.maxDistance > 0)
                            || !Float.isFinite(current.maxDistance)) continue;
                    Vec3 axis = Vec3.atLowerCornerOf(current.direction.getNormal());
                    Vec3 face = Vec3.atCenterOf(fan.getBlockPos()).add(axis.scale(0.5));
                    Vec3 u = axis.y == 0 ? new Vec3(0, 0.25, 0) : new Vec3(0.25, 0, 0);
                    Vec3 v = axis.cross(u);
                    for (int i = 0; i < 4; i++) {
                        Vec3 start = face.add(u.scale((i & 1) == 0 ? -1 : 1)).add(v.scale(i < 2 ? -1 : 1));
                        trace(start, axis, current.maxDistance, current.pushing, Math.abs(fan.getSpeed()));
                    }
                    if (++fans >= MAX_FANS) return;
                }
            }
        }
    }

    private static void trace(Vec3 start, Vec3 axis, double range, boolean pushing, double rpm) {
        Vec3 end = start.add(axis.scale(Math.min(range, RANGE * 2)));
        var clip = new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty());
        ((ClipContextExtension) clip).sable$setIgnoreMainLevel(true);
        var hit = level.clip(clip);
        if (hit.getType() == HitResult.Type.BLOCK) {
            end = Sable.HELPER.projectOutOfSubLevel(level, hit.getLocation());
            if (pushing) {
                double speed = rpm * 20 / 512 * range / (0.5 + start.distanceTo(end));
                sampleFan(hit, end, axis, speed);
            }
        }
        TRACES.add(new Trace(pushing ? start : end, pushing ? end : start, pushing ? 0xff38eaff : 0xffbf84ff,
                Math.clamp(rpm / 64, 0.25, 4)));
    }

    private static void sampleFan(BlockHitResult hit, Vec3 end, Vec3 axis, double speed) {
        if (!(Sable.HELPER.getContaining(level, hit.getBlockPos()) instanceof ClientSubLevel ship)) return;
        var hull = HULLS.get(ship.getPlot());
        if (hull == null || hull.panels == null
                || level.getBlockState(hit.getBlockPos()).getBlock() instanceof BlockSubLevelLiftProvider) return;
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
        if (closest == null) return;
        Vector3d point = new Vector3d(end.x, end.y, end.z);
        Vector3d velocity = new Vector3d(axis.x, axis.y, axis.z).mul(-speed);
        var air = AtmosphericEnvironment.at(level, point, speed);
        var drag = MachDrag.configured(air);
        TUNNEL.samples++;
        var profile = FAN_SAMPLE;
        if (TUNNEL.air == null || speed > TUNNEL.air.airspeed()) {
            TUNNEL.air = air;
            profile = TUNNEL.profile;
        }
        if (profile == TUNNEL.profile || drag.wavePressure() > 0) {
            profile.update(hull.panels, ship.logicalPose().transformNormalInverse(new Vector3d(velocity)));
            if (profile.peak > 0) TUNNEL.wave += 0.25 * drag.wavePressure() * profile.waveArea / profile.peak;
        }
        showLoad(ship, closest, point, velocity, drag, TUNNEL, 0.25);
    }

    private static void showLoad(ClientSubLevel ship, HullBuilder.Panel panel, Vector3d point, Vector3d air,
                                 MachDrag model, Preview preview, double area) {
        var pose = ship.logicalPose();
        pose.transformNormalInverse(air);
        Vector3d load = new Vector3d();
        double magnitude = AerodynamicForces.panelLoad(panel, air, model, load);
        double strength = load.length() / panel.area();
        if (!(strength > 0.001) || !Double.isFinite(strength)) return;
        if (preview != null) {
            double scale = area / (air.length() * panel.area());
            double pressure = magnitude * panel.normal().dot(air) * scale;
            preview.pressure += pressure;
            preview.friction += Math.max(0, -load.dot(air) * scale - pressure);
        }
        double intensity = strength / (strength + 25);
        pose.transformNormal(load).normalize(0.15 + intensity * 1.35);
        var normal = pose.transformNormal(panel.normal(), new Vector3d());
        Vec3 tip = new Vec3(point.x, point.y, point.z).add(normal.x * 0.04, normal.y * 0.04, normal.z * 0.04);
        int color = 0xffff0000 | ((int) (235 - intensity * 210) << 8) | 0x20;
        TRACES.add(new Trace(tip.subtract(load.x, load.y, load.z), tip, color, 0));
    }

    @SubscribeEvent
    public static void renderHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (readout == null || mc.options.hideGui || mc.level != level || !PropulsionDebug.isDebug(MainDebugRoute.AERODYNAMICS)) return;
        var graphics = event.getGuiGraphics();
        graphics.drawString(mc.font, readout, 8, 8, 0xffffcf66, true);
        graphics.drawString(mc.font, breakdown, 8, 19, 0xffffffff, true);
        var profile = (TUNNEL.samples > 0 ? TUNNEL : FLIGHT).profile;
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
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || TRACES.isEmpty()
                || level != Minecraft.getInstance().level || !PropulsionDebug.isDebug(MainDebugRoute.AERODYNAMICS)) return;
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f matrix = event.getPoseStack().last().pose();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var lines = buffers.getBuffer(PropulsionRenderTypes.DEBUG_LINE);
        double time = (level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(true)) / 20;
        for (Trace trace : TRACES) {
            Vec3 start = trace.start.subtract(camera), end = trace.end.subtract(camera);
            Vec3 delta = end.subtract(start);
            double length = delta.length();
            if (length < 0.01) continue;
            Vec3 dir = delta.scale(1 / length);
            Vec3 side = dir.cross(Math.abs(dir.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).normalize();
            if (trace.speed == 0) {
                line(lines, matrix, start, end, trace.color);
                arrow(lines, matrix, end, dir, side, trace.color);
            } else {
                for (double d = time * trace.speed % 1.5; d < length; d += 1.5) {
                    Vec3 tip = start.add(dir.scale(d));
                    line(lines, matrix, start.add(dir.scale(Math.max(0, d - 0.65))), tip, trace.color);
                    if (d > 0.15) arrow(lines, matrix, tip, dir, side, trace.color);
                }
            }
        }
        buffers.endBatch(PropulsionRenderTypes.DEBUG_LINE);
    }

    private static void arrow(VertexConsumer lines, Matrix4f matrix, Vec3 tip, Vec3 dir, Vec3 side, int color) {
        Vec3 base = tip.subtract(dir.scale(0.13));
        line(lines, matrix, base.add(side.scale(0.065)), tip, color);
        line(lines, matrix, base.subtract(side.scale(0.065)), tip, color);
    }

    private static void line(VertexConsumer lines, Matrix4f matrix, Vec3 a, Vec3 b, int color) {
        lines.addVertex(matrix, (float) a.x, (float) a.y, (float) a.z).setColor(color);
        lines.addVertex(matrix, (float) b.x, (float) b.y, (float) b.z).setColor(color);
    }
}

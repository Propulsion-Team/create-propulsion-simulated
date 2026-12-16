package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.PropulsionConfig;
import dev.propulsionteam.propulsionsimulated.network.PropulsionPackets;
import dev.propulsionteam.propulsionsimulated.network.ShockConePacket;
import dev.propulsionteam.propulsionsimulated.network.SonicBoomPacket;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@EventBusSubscriber(modid = CreatePropulsion.ID)
public final class SonicBoomHandler {
    private static final Map<ServerLevel, Map<UUID, SonicBoomHandler>> LEVELS = new HashMap<>();
    private final SonicBoom.Transition transition = new SonicBoom.Transition();
    private final Map<UUID, SonicBoom.Flyby> listeners = new HashMap<>();
    private long lastTick = -1;
    private Vec3 previous;
    private double lastMach;

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) LEVELS.remove(level);
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!PropulsionConfig.AERODYNAMICS.get() || !PropulsionConfig.SONIC_BOOM.get() || level.players().isEmpty()) {
            LEVELS.remove(level);
            return;
        }
        var container = SubLevelContainer.getContainer(level);
        if (container == null) return;
        long now = level.getGameTime();
        var flights = LEVELS.computeIfAbsent(level, ignored -> new HashMap<>());
        for (ServerSubLevel ship : container.getAllSubLevels()) {
            if (ship.isRemoved()) continue;
            var body = container.physicsSystem().getPhysicsHandle(ship);
            if (body == null || !body.isValid()) continue;
            flights.computeIfAbsent(ship.getUniqueId(), ignored -> new SonicBoomHandler()).sample(ship, now);
        }
        flights.values().removeIf(flight -> {
            flight.deliver(level, now);
            return flight.lastTick != now && flight.listeners.isEmpty();
        });
    }

    private void sample(ServerSubLevel ship, long now) {
        var pose = ship.logicalPose();
        var level = ship.getLevel();
        var velocity = AtmosphericEnvironment.relativeVelocity(level, pose.rotationPoint(), new Vector3d());
        var air = AtmosphericEnvironment.at(level, pose.position(), velocity.length());
        Vec3 center = new Vec3(pose.position().x(), pose.position().y(), pose.position().z());
        double mach = air.mach();
        boolean continuous = previous != null && lastTick == now - 1 &&
                center.distanceTo(previous) <= Math.max(16, air.airspeed() * 0.15);
        boolean crossing = transition.update(mach) && continuous;
        if (mach >= 1) {
            Vector3d axis = velocity.normalize();
            double area = AerodynamicsHandler.peakArea(ship, axis);
            var boom = SonicBoom.of(air, area);
            Vec3 direction = new Vec3(axis.x, axis.y, axis.z);
            double from = lastMach < 1 ? Math.clamp((1 - lastMach) / (mach - lastMach), 0, 1) : 0;
            if (crossing || !(lastMach >= 1) || now % 4 == 0) {
                var packet = new ShockConePacket(ship.getUniqueId(), direction, (float) mach, (float) boom.radius(),
                        (float) boom.strength(), (float) air.speedOfSound(), crossing ? previous.lerp(center, from) : null);
                for (UUID id : ship.getTrackingPlayers()) {
                    ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
                    if (player != null && player.level() == level) PropulsionPackets.sendToPlayer(packet, player);
                }
            }
            for (ServerPlayer player : level.players()) {
                Vec3 ear = player.getEyePosition();
                if (Sable.HELPER.getTrackingSubLevel(player) == ship || Sable.HELPER.getVehicleSubLevel(player) == ship) {
                    listeners.remove(player.getUUID());
                    if (crossing) play(player, null, boom.volume(), boom.pitch() * 0.9);
                    continue;
                }
                if (!continuous || !Double.isFinite(lastMach)) continue;
                var wave = boom.earliest(previous, center, ear, now, from);
                if (wave != null) {
                    var flyby = listeners.computeIfAbsent(player.getUUID(), ignored -> new SonicBoom.Flyby());
                    flyby.observe(wave, ear, ear.subtract(center).dot(direction) > 0, now);
                }
            }
        }
        previous = center;
        lastMach = mach;
        lastTick = now;
    }

    private void deliver(ServerLevel level, long now) {
        listeners.entrySet().removeIf(entry -> {
            var player = level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player == null || player.level() != level) return true;
            var ear = player.getEyePosition();
            var wave = entry.getValue().poll(ear, now);
            if (wave != null) play(player, wave.origin(), wave.volume(ear), wave.boom().pitch());
            return entry.getValue().expired(now);
        });
    }

    private static void play(ServerPlayer player, Vec3 origin, double volume, double pitch) {
        if (volume > 0) PropulsionPackets.sendToPlayer(new SonicBoomPacket(origin, (float) volume, (float) pitch), player);
    }
}

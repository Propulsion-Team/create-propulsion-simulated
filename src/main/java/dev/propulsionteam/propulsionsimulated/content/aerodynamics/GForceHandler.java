package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.PropulsionConfig;
import dev.propulsionteam.propulsionsimulated.network.GForceStatePacket;
import dev.propulsionteam.propulsionsimulated.network.PropulsionPackets;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysics;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.joml.Vector3d;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = CreatePropulsion.ID)
public final class GForceHandler {
    private static final Map<ServerPlayer, GForceHandler> RIDERS = new WeakHashMap<>();
    private final GForcePhysiology state = new GForcePhysiology();
    private final UUID shipId;
    private long tick;
    private GForceStatePacket last;

    private GForceHandler(ServerSubLevel ship) {
        shipId = ship.getUniqueId();
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        RIDERS.clear();
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        boolean enabled = PropulsionConfig.G_FORCES.get();
        if (!enabled && RIDERS.isEmpty()) return;
        long now = level.getGameTime();
        for (ServerPlayer player : level.players()) {
            if (enabled && player.isAlive() && !player.isSpectator()
                    && Sable.HELPER.getTrackingOrVehicleSubLevel(player) instanceof ServerSubLevel ship
                    && !ship.isRemoved() && ship.getLevel() == level) {
                GForceHandler rider = RIDERS.get(player);
                if (rider == null || rider.tick != now - 1 || !rider.shipId.equals(ship.getUniqueId())) {
                    rider = new GForceHandler(ship);
                    RIDERS.put(player, rider);
                }
                if (rider.sample(player, ship, now)) continue;
            }
            if (RIDERS.remove(player) != null) PropulsionPackets.sendToPlayer(GForceStatePacket.CLEAR, player);
        }
    }

    private boolean sample(ServerPlayer player, ServerSubLevel ship, long now) {
        var level = player.serverLevel();
        var container = SubLevelContainer.getContainer(level);
        if (container == null) return false;
        var body = container.physicsSystem().getPhysicsHandle(ship);
        if (body == null || !body.isValid()) return false;
        var pose = ship.logicalPose();
        var position = Sable.HELPER.projectOutOfSubLevel(level, player.position());
        var point = new Vector3d(position.x, position.y, position.z);
        var gravity = DimensionPhysicsData.getGravity(level, point, new Vector3d());
        var arm = point.sub(pose.position());
        var up = pose.orientation().transform(new Vector3d(0, 1, 0));
        double g = state.measure(body.getLinearVelocity(new Vector3d()), body.getAngularVelocity(new Vector3d()),
                arm, up, gravity, DimensionPhysics.DEFAULT_GRAVITY.length());
        if (!Double.isFinite(g)) return false;
        state.update(g, PropulsionConfig.POSITIVE_G_TOLERANCE.get(), PropulsionConfig.NEGATIVE_G_TOLERANCE.get(),
                PropulsionConfig.G_RECOVERY.get(), PropulsionConfig.G_LOSS_OF_CONSCIOUSNESS.get());
        tick = now;
        var packet = new GForceStatePacket(true, (float) state.load, (float) state.strain, (float) state.positive,
                (float) state.negative, (float) state.blackout, PropulsionConfig.G_INPUT_RESISTANCE.get() ? (float) state.resistance() : 0);
        if (!packet.equals(last) || now % 5 == 0) PropulsionPackets.sendToPlayer(packet, player);
        last = packet;
        return true;
    }
}

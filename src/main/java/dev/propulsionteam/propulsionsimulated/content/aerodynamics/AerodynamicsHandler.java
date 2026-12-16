package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import dev.propulsionteam.propulsionsimulated.CreatePropulsion;
import dev.propulsionteam.propulsionsimulated.PropulsionConfig;
import dev.ryanhcode.sable.api.physics.force.ForceGroups;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.joml.Vector3d;

import java.util.Map;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = CreatePropulsion.ID)
public final class AerodynamicsHandler {
    private static final Map<ServerSubLevel, AerodynamicsHandler> SHIPS = new WeakHashMap<>();
    private final HullCache hull = new HullCache();
    private final AerodynamicForces loads = new AerodynamicForces();
    private final Vector3d velocity = new Vector3d();
    private final Vector3d spin = new Vector3d();
    private final Vector3d worldCenter = new Vector3d();

    public record Reading(boolean enabled, boolean hullEnabled, boolean ready, int panels,
                          Vector3d force, Vector3d torque, double waveDrag) {}

    static double peakArea(ServerSubLevel ship, Vector3d direction) {
        AerodynamicsHandler state = SHIPS.get(ship);
        if (state != null && state.hull.panels != null) {
            var profile = state.loads.profile;
            profile.update(state.hull.panels, ship.logicalPose().transformNormalInverse(new Vector3d(direction)));
            if (profile.peak > 0) return profile.peak * Math.pow(ship.logicalPose().scale().x(), 2);
        }
        var box = ship.boundingBox().toMojang();
        double x = box.getXsize(), y = box.getYsize(), z = box.getZsize();
        return Math.abs(direction.x) * y * z + Math.abs(direction.y) * x * z + Math.abs(direction.z) * x * y;
    }

    public static Reading reading(ServerSubLevel ship) {
        boolean enabled = PropulsionConfig.AERODYNAMICS.get();
        boolean hullEnabled = enabled && !externalSolver();
        AerodynamicsHandler state = hullEnabled ? SHIPS.get(ship) : null;
        if (state == null || state.hull.panels == null) {
            return new Reading(enabled, hullEnabled, false, 0, new Vector3d(), new Vector3d(), 0);
        }
        return new Reading(true, true, true, state.hull.panels.size(),
                new Vector3d(state.loads.force), new Vector3d(state.loads.torque), state.loads.waveDrag);
    }

    private static boolean externalSolver() {
        return active("realistic_aerodynamics") || active("sableatmosphericeffects");
    }

    private static boolean active(String modId) {
        if (!ModList.get().isLoaded(modId)) return false;
        for (ModConfig config : ModConfigs.getModConfigs(modId)) {
            var loaded = config.getLoadedConfig();
            if (config.getType() != ModConfig.Type.SERVER || loaded == null) continue;
            Object enabled = loaded.config().get("aerodynamics.enabled");
            if (enabled instanceof Boolean value) return value;
        }
        return true;
    }

    public static void invalidate(ServerSubLevel ship) {
        AerodynamicsHandler state = SHIPS.get(ship);
        if (state != null) state.hull.dirty = true;
    }

    public static void remove(ServerSubLevel ship) {
        SHIPS.remove(ship);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        SHIPS.clear();
    }

    @SubscribeEvent
    public static void onPrePhysicsTick(ForgeSablePrePhysicsTickEvent event) {
        if (!PropulsionConfig.AERODYNAMICS.get() || externalSolver()) {
            if (!SHIPS.isEmpty()) SHIPS.clear();
            return;
        }
        var physics = event.getPhysicsSystem();
        var container = SubLevelContainer.getContainer(physics.getLevel());
        if (container == null || !(event.getTimeStep() > 0)) return;
        for (ServerSubLevel ship : container.getAllSubLevels()) {
            if (!ship.isRemoved()) {
                SHIPS.computeIfAbsent(ship, ignored -> new AerodynamicsHandler())
                        .apply(ship, physics, event.getTimeStep());
            }
        }
    }

    private void apply(ServerSubLevel ship, SubLevelPhysicsSystem physics, double dt) {
        loads.reset();
        var mass = ship.getMassTracker();
        if (mass == null || mass.isInvalid() || mass.getCenterOfMass() == null) return;
        var center = mass.getCenterOfMass();
        var pose = ship.logicalPose();
        pose.transformPosition(center, worldCenter);
        double pressure = AtmosphericEnvironment.pressureAt(ship.getLevel(), worldCenter);
        if (pressure == 0) return;
        var body = physics.getPhysicsHandle(ship);
        if (body == null || !body.isValid()) return;
        AtmosphericEnvironment.relativeVelocity(ship.getLevel(), center, velocity);
        body.getAngularVelocity(spin);
        if (!velocity.isFinite() || !spin.isFinite()) return;
        if (velocity.lengthSquared() < 1e-8 && spin.lengthSquared() < 1e-12) return;
        pose.transformNormalInverse(velocity);
        pose.transformNormalInverse(spin);
        hull.update(ship.getPlot(), ship.getLevel().getGameTime());
        if (hull.panels == null || hull.panels.isEmpty()) return;
        var group = ship.getOrCreateQueuedForceGroup(ForceGroups.DRAG.get());
        var air = new AtmosphericEnvironment(pressure, velocity.length(), PropulsionConfig.SPEED_OF_SOUND.get());
        loads.solve(hull.panels, center, velocity, spin, MachDrag.configured(air), dt,
                mass.getInverseMass(), mass.getInverseInertiaTensor(),
                ship.isTrackingIndividualQueuedForces() ? group::recordPointForce : null);
        group.getForceTotal().applyLinearAndAngularImpulse(loads.force.mul(dt, velocity), loads.torque.mul(dt, spin));
    }
}

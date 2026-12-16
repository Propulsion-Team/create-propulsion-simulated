package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import org.joml.Matrix3dc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.List;
import java.util.function.BiConsumer;

final class AerodynamicForces {
    private static final double PRESSURE_DRAG = 0.35;
    private static final double SKIN_FRICTION = 0.007;
    final Vector3d force = new Vector3d();
    final Vector3d torque = new Vector3d();
    final WaveProfile profile = new WaveProfile();
    double waveDrag;
    private final Vector3d offset = new Vector3d();
    private final Vector3d velocity = new Vector3d();
    private final Vector3d load = new Vector3d();
    private final Vector3d scratch = new Vector3d();

    void reset() {
        force.zero();
        torque.zero();
        waveDrag = 0;
    }

    static double panelLoad(HullBuilder.Panel panel, Vector3dc velocity, MachDrag drag, Vector3d load) {
        Vector3dc normal = panel.normal();
        double incidence = velocity.dot(normal);
        double incoming = Math.copySign(1, normal.get(panel.axis())) * velocity.get(panel.axis());
        double area = drag.pressure() * panel.area();
        load.set(velocity).fma(-incidence, normal);
        load.mul(-SKIN_FRICTION * area * load.length());
        if (incidence <= 0 || incoming <= 0) return 0;
        double magnitude = PRESSURE_DRAG * drag.multiplier() * area * incoming * incidence;
        load.fma(-magnitude, normal);
        return magnitude;
    }

    void solve(List<HullBuilder.Panel> panels, Vector3dc center, Vector3dc airVelocity, Vector3dc spin,
               MachDrag drag, double dt, double inverseMass, Matrix3dc inverseInertia,
               BiConsumer<Vector3dc, Vector3dc> recordImpulse) {
        reset();
        if (!(drag.pressure() > 0) || !(dt > 0) || !Double.isFinite(dt)) return;
        Vector3d[] samples = recordImpulse == null ? null : new Vector3d[panels.size()];
        for (int i = 0; i < panels.size(); i++) {
            HullBuilder.Panel panel = panels.get(i);
            offset.set(panel.position()).sub(center);
            spin.cross(offset, velocity).add(airVelocity);
            panelLoad(panel, velocity, drag, load);
            force.add(load);
            torque.add(offset.cross(load, scratch));
            if (samples != null) samples[i] = new Vector3d(load);
        }
        if (drag.wavePressure() > 0 && airVelocity.lengthSquared() > 0) {
            profile.update(panels, airVelocity);
            waveDrag = profile.waveArea * drag.wavePressure();
            force.fma(-waveDrag / airVelocity.length(), airVelocity);
        }
        double dissipation = -force.dot(airVelocity) - torque.dot(spin);
        inverseInertia.transform(torque, scratch);
        double response = force.lengthSquared() * inverseMass + torque.dot(scratch);
        if (!(dissipation > 0) || !(response > 0) || !Double.isFinite(dissipation) || !Double.isFinite(response)) {
            reset();
            return;
        }
        double scale = Math.min(1, 0.25 * dissipation / (dt * response));
        double spinChange = dt * scratch.length();
        if (spinChange > 0) scale = Math.min(scale, (0.15 + 0.25 * spin.length()) / spinChange);
        force.mul(scale);
        torque.mul(scale);
        waveDrag *= scale;
        if (samples != null) {
            for (int i = 0; i < samples.length; i++) {
                recordImpulse.accept(panels.get(i).position(), samples[i].mul(dt * scale));
            }
            if (waveDrag > 0) recordImpulse.accept(center, new Vector3d(airVelocity).normalize(-waveDrag * dt));
        }
    }
}

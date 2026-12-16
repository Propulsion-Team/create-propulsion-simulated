package dev.propulsionteam.propulsionsimulated.content.aerodynamics;

import net.minecraft.world.phys.Vec3;

record SonicBoom(double mach, double speedOfSound, double radius, double range, double strength, double volume, double pitch) {
    private static final double[] RANGE = {96, 160, 256, 384, 512};
    private static final double[] SIZE_GAIN = {0.4, 0.65, 1, 1.5, 2};
    private static final double[] MACH = {1, 1.2, 1.5, 2, 2.5, 3};
    private static final double[] GAIN = {0.65, 0.75, 0.85, 1, 1.15, 1.3};
    private static final double[] PITCH = {1.15, 1.12, 1.06, 1, 0.95, 0.9};

    static SonicBoom of(AtmosphericEnvironment air, double area) {
        double size = Math.clamp(Math.log(Math.max(1, area)) / Math.log(4), 0, 4);
        double mach = air.mach();
        double strength = Math.sqrt(Math.min(1, air.pressure()));
        double gain = 1.2 * strength * Math.sqrt(interpolate(SIZE_GAIN, size) * atMach(GAIN, mach) / GAIN[0]);
        return new SonicBoom(mach, air.speedOfSound(), Math.clamp(Math.sqrt(area / Math.PI), 0.6, 48),
                interpolate(RANGE, size), strength, gain, atMach(PITCH, mach));
    }

    private static double interpolate(double[] values, double index) {
        int i = Math.min((int) index, values.length - 2);
        return values[i] + (values[i + 1] - values[i]) * (index - i);
    }

    private static double atMach(double[] values, double mach) {
        for (int i = 1; i < MACH.length; i++) {
            if (mach <= MACH[i]) return interpolate(values, i - 1 + (mach - MACH[i - 1]) / (MACH[i] - MACH[i - 1]));
        }
        return values[values.length - 1];
    }

    record Wave(Vec3 origin, double emitted, SonicBoom boom) {
        double arrival(Vec3 listener) {
            return emitted + origin.distanceTo(listener) * 20 / boom.speedOfSound;
        }

        double volume(Vec3 listener) {
            double fraction = origin.distanceTo(listener) / boom.range;
            return fraction > 1.000001 ? 0 : boom.volume / (1 + 2 * fraction + 4 * fraction * fraction);
        }
    }

    Wave earliest(Vec3 start, Vec3 end, Vec3 listener, long tick, double supersonicFrom) {
        Vec3 motion = end.subtract(start);
        double length = motion.length();
        if (length < 1e-7) return null;
        Vec3 offset = listener.subtract(start);
        double along = offset.dot(motion) / length;
        if (along < -range || along > length + range) return null;
        double lateralSq = Math.max(0, offset.lengthSqr() - along * along);
        if (lateralSq >= range * range) return null;
        double reach = Math.sqrt(range * range - lateralSq);
        double first = Math.max(length * supersonicFrom, along - reach);
        double last = Math.min(length, along + reach);
        if (first > last) return null;
        double ratio = length * 20 / speedOfSound;
        double tangent = ratio > 1 ? along - Math.sqrt(lateralSq / (ratio * ratio - 1)) : first;
        double fraction = Math.clamp(tangent, first, last) / length;
        return new Wave(start.lerp(end, fraction), tick - 1 + fraction, this);
    }

    static final class Transition {
        private boolean armed;

        boolean update(double mach) {
            if (!Double.isFinite(mach)) armed = false;
            else if (mach < 0.95) armed = true;
            else if (armed && mach >= 1) {
                armed = false;
                return true;
            }
            return false;
        }
    }

    static final class Flyby {
        private Wave pending;
        private boolean heard;
        private boolean receding;
        private long lastContact;

        void observe(Wave wave, Vec3 listener, boolean approaching, long tick) {
            if (heard && (tick - lastContact > 3 || (receding && approaching))) heard = false;
            lastContact = tick;
            receding = !approaching;
            if (!heard && (pending == null || wave.arrival(listener) < pending.arrival(listener))) pending = wave;
        }

        Wave poll(Vec3 listener, long tick) {
            if (pending == null) return null;
            if (tick - pending.emitted > 1 + pending.boom.range * 20 / pending.boom.speedOfSound) {
                pending = null;
                return null;
            }
            if (pending.arrival(listener) > tick) return null;
            Wave result = pending;
            pending = null;
            heard = true;
            return result;
        }

        boolean expired(long tick) {
            return pending == null && tick - lastContact > 3;
        }
    }
}

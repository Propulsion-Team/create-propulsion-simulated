package dev.propulsionteam.propulsionsimulated.utility;

import javax.annotation.Nullable;

import com.simibubi.create.foundation.fluid.FluidHelper;

import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

public final class SafeFluidConversion {
    private SafeFluidConversion() {
    }

    public static Fluid toStill(@Nullable Fluid fluid) {
        if (fluid == null || fluid == Fluids.EMPTY) {
            return Fluids.EMPTY;
        }
        try {
            return FluidHelper.convertToStill(fluid);
        } catch (NullPointerException ignored) {
            return Fluids.EMPTY;
        }
    }
}

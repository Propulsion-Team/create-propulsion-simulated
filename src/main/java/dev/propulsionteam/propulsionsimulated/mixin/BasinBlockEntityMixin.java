package dev.propulsionteam.propulsionsimulated.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;

import dev.propulsionteam.propulsionsimulated.PropulsionConfig;
import dev.propulsionteam.propulsionsimulated.content.heat.burners.AbstractBurnerBlock;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(BasinBlockEntity.class)
public class BasinBlockEntityMixin {
    @Inject(method = "getHeatLevelOf", at = @At("RETURN"), cancellable = true)
    private static void createpropulsion$checkCustomBurners(BlockState state, CallbackInfoReturnable<BlazeBurnerBlock.HeatLevel> cir) {
        if (!(state.getBlock() instanceof AbstractBurnerBlock)) return;
        if (!PropulsionConfig.BURNERS_POWER_HEATED_MIXERS.get()) {
            cir.setReturnValue(BlazeBurnerBlock.HeatLevel.NONE);
        } else if (cir.getReturnValue() == BlazeBurnerBlock.HeatLevel.SEETHING
                && !PropulsionConfig.BURNERS_SUPERHEAT_STEAM_ENGINES.get()) {
            cir.setReturnValue(BlazeBurnerBlock.HeatLevel.KINDLED);
        }
    }
}


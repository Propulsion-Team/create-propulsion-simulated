package dev.propulsionteam.propulsionsimulated.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.contraptions.AssemblyException;
import dev.eriksonn.aeronautics.content.blocks.propeller.bearing.gyroscopic_propeller_bearing.GyroscopicPropellerBearingBlock;
import dev.eriksonn.aeronautics.content.blocks.propeller.bearing.propeller_bearing.PropellerBearingBlock;
import dev.propulsionteam.propulsionsimulated.events.ModSetupEvents;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import dev.propulsionteam.propulsionsimulated.content.wing.CopycatWingBlock;
import dev.propulsionteam.propulsionsimulated.content.wing.SymCopycatWingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BearingContraption.class)
public class BearingContraptionMixin {
    @WrapMethod(method = "assemble")
    private boolean createpropulsion$flagPropellerAssembly(Level level, BlockPos pos, Operation<Boolean> original) throws AssemblyException {
        Block bearing = level.getBlockState(pos).getBlock();
        boolean propeller = bearing instanceof PropellerBearingBlock || bearing instanceof GyroscopicPropellerBearingBlock;
        boolean previous = ModSetupEvents.PROPELLER_ASSEMBLY.get();
        ModSetupEvents.PROPELLER_ASSEMBLY.set(propeller);
        try {
            return original.call(level, pos);
        } finally {
            ModSetupEvents.PROPELLER_ASSEMBLY.set(previous);
        }
    }

    @ModifyExpressionValue(
        method = "addBlock",
        at = @At(
            value = "INVOKE",
            target = "Lcom/simibubi/create/AllTags$AllBlockTags;matches(Lnet/minecraft/world/level/block/state/BlockState;)Z"
        )
    )
    private boolean createpropulsion$recognizeCopycatWingsAsSails(
        boolean original,
        Level level,
        BlockPos pos,
        Pair<StructureBlockInfo, BlockEntity> capture
    ) {
        BlockState capturedState = capture.getLeft().state();
        return original || capturedState.getBlock() instanceof CopycatWingBlock
            || capturedState.getBlock() instanceof SymCopycatWingBlock;
    }
}

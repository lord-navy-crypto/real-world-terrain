package org.realscale.neoforge;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;

/** Explicit marker of the fixed two-fluid contract used by the sky aquifer proof. */
public final class ExtendedFluidPicker implements Aquifer.FluidPicker {
    private final Aquifer.FluidStatus lava=new Aquifer.FluidStatus(ExtendedVerticalMath.LAVA_LEVEL,Blocks.LAVA.defaultBlockState());
    private final Aquifer.FluidStatus ocean;
    public ExtendedFluidPicker(BlockState water) {
        ocean=new Aquifer.FluidStatus(ExtendedVerticalMath.SEA_LEVEL,water);
    }
    @Override public Aquifer.FluidStatus computeFluid(int x,int y,int z) {
        return y<ExtendedVerticalMath.LAVA_LEVEL?lava:ocean;
    }
}

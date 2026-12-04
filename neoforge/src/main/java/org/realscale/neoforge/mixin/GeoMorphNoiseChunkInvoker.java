package org.realscale.neoforge.mixin;

import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value=NoiseChunk.class,remap=false)
public interface GeoMorphNoiseChunkInvoker {
    @Invoker(value="getInterpolatedState",remap=false)
    BlockState realscale$originalMaterial();
}

package org.realscale.neoforge.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Access the actual native final-density cache (including Beardifier). */
@Mixin(targets="net.minecraft.world.level.levelgen.NoiseChunk$CacheAllInCell")
public interface ExtendedCellDensityAccessor {
    @Accessor("values") double[] realscale$cellValues();
}

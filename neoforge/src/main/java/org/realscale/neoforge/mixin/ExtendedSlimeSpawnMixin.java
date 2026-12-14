package org.realscale.neoforge.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.level.LevelAccessor;
import org.realscale.neoforge.VerticalEcology;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Slime.class)
public abstract class ExtendedSlimeSpawnMixin {
    /** Exactly the three altitude reads in the vanilla rule. Keep all light, biome, moon,
     * spawner, seed and random checks identical; never move the actual spawn position. */
    @Redirect(method="checkSlimeSpawnRules",at=@At(value="INVOKE",target="Lnet/minecraft/core/BlockPos;getY()I"),require=3,expect=3)
    private static int realscale$altitude(BlockPos pos,EntityType<Slime> type,LevelAccessor level,
            MobSpawnType spawn,BlockPos physical,RandomSource random) {
        return VerticalEcology.legacyY(level,pos.getY());
    }
}

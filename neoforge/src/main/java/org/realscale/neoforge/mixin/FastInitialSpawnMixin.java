package org.realscale.neoforge.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import org.realscale.neoforge.RealScaleSpawnConfig;
import org.realscale.neoforge.RealScaleSpawnSearch;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.storage.ServerLevelData;
import org.realscale.neoforge.SkyOceanBiomeSource;
import org.realscale.neoforge.CompatibilityBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces Minecraft's 11x11 FULL-chunk spawn-safety spiral for RealScale
 * worlds. Vanilla's scan can generate up to 121 complete tall chunks before
 * the normal "Preparing start region" phase begins.
 *
 * Keep vanilla behavior for debug worlds, bonus-chest worlds, and every
 * non-RealScale biome source. For RealScale, preserve the climate-selected
 * spawn chunk and sample a small fixed set of columns directly from the
 * generator; getBaseHeight does not request or generate chunks.
 */
@Mixin(value = MinecraftServer.class, remap = false)
public abstract class FastInitialSpawnMixin {
    @Unique private static final int[][] REALSCALE$SPAWN_OFFSETS = {
            {8, 8}, {4, 4}, {12, 4}, {4, 12}, {12, 12},
            {8, 4}, {8, 12}, {4, 8}, {12, 8}
    };

    @Inject(method = "setInitialSpawn", at = @At("HEAD"),
            cancellable = true, remap = false)
    private static void realscale$fastInitialSpawn(ServerLevel level,
            ServerLevelData levelData, boolean bonusChest, boolean debugWorld,
            CallbackInfo ci) {
        if (debugWorld || bonusChest || !level.dimension().equals(Level.OVERWORLD)) {
            return;
        }

        ServerChunkCache chunks = level.getChunkSource();
        ChunkGenerator generator = chunks.getGenerator();
        if (!(generator.getBiomeSource() instanceof SkyOceanBiomeSource)
                && !(generator.getBiomeSource() instanceof CompatibilityBiomeSource)) {
            return;
        }

        RandomState randomState = chunks.randomState();
        long climateStart = System.nanoTime();
        BlockPos climateTarget = randomState.sampler().findSpawnPosition();
        long climateNanos = System.nanoTime() - climateStart;
        ChunkPos spawnChunk = new ChunkPos(climateTarget);
        RealScaleSpawnConfig preference=RealScaleSpawnConfig.read();
        if(preference.targeted()){
            BlockPos chosen=realscale$altitudeSpawn(level,generator,randomState,climateTarget,preference.altitude());
            if(chosen!=null){
                levelData.setSpawn(chosen,0.0F);
                // The selected safe point, rather than a random nearby column.
                level.getGameRules().getRule(GameRules.RULE_SPAWN_RADIUS).set(0,level.getServer());
                ci.cancel();return;
            }
            System.err.println("REALSCALE_ALTITUDE_SPAWN_FALLBACK requested="+preference.altitude()+" sea="+level.getSeaLevel()+" no safe finalist; keeping default initial spawn");
        }
        long heightStart = System.nanoTime();
        BlockPos spawn = realscale$sampleSpawnColumn(
                level, generator, randomState, spawnChunk);
        long heightNanos = System.nanoTime() - heightStart;

        levelData.setSpawn(spawn, 0.0F);
        System.err.println("REALSCALE_FAST_INITIAL_SPAWN x=" + spawn.getX()
                + " y=" + spawn.getY() + " z=" + spawn.getZ()
                + " climateChunk=" + spawnChunk.x + "," + spawnChunk.z
                + " sampledColumns=" + REALSCALE$SPAWN_OFFSETS.length
                + " climate_ms=" + (climateNanos / 1_000_000.0)
                + " height_ms=" + (heightNanos / 1_000_000.0)
                + " total_ms=" + ((climateNanos + heightNanos) / 1_000_000.0));
        ci.cancel();
    }

    @Unique
    private static BlockPos realscale$altitudeSpawn(ServerLevel level,ChunkGenerator generator,
            RandomState state,BlockPos origin,int requested){
        long start=System.nanoTime();int sea=level.getSeaLevel();
        int target=RealScaleSpawnSearch.presetTarget(requested,sea,level.getMaxBuildHeight());
        if(target!=requested)System.err.println("REALSCALE_ALTITUDE_CLAMP requested="+requested+" target="+target+" sea="+sea);
        int[] probes={0},preliminary={0};
        RealScaleSpawnSearch.Probe exact=(x,z)->{
            if(!level.getWorldBorder().isWithinBounds(new BlockPos(x,sea,z)))return null;
            probes[0]++;
            int floor=generator.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR,level,state);
            if(floor<=sea||floor>=level.getMaxBuildHeight()-1)return null;
            int surface=generator.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE,level,state);
            return surface==floor?floor:null;
        };
        // These exact graph IDs share the contract preliminary(sea) =
        // sea-relative mapped altitude /128 + 0.390625. Never assume this
        // relationship for other packs or world generators.
        boolean adaptive=generator instanceof NoiseBasedChunkGenerator noise
                &&noise.generatorSettings().unwrapKey().map(k->{
                    String id=k.location().toString();
                    return id.equals("realscale:geomorph_100_adaptive_three_realms")
                        ||id.equals("realscale:geomorph_100_adaptive_extended")
                        ||id.equals("realscale:geomorph_120_extreme_three_realms")
                        ||id.equals("realscale:geomorph_120_extreme_extended")
                        ||id.equals("realscale:geomorph_120_hydrology_three_realms")
                        ||id.equals("realscale:geomorph_120_hydrology_extended")
                        ||id.equals("realscale:geomorph_120_hydrology_v2_three_realms")
                        ||id.equals("realscale:geomorph_120_hydrology_v2_extended")
                        ||id.equals("realscale:geomorph_120_hydrology_v3_three_realms")
                        ||id.equals("realscale:geomorph_120_hydrology_v3_extended")
                        ||id.equals("realscale:geomorph_120_hydrology_v4_three_realms")
                        ||id.equals("realscale:geomorph_120_hydrology_v4_extended")
                        ||id.equals("realscale:geomorph_120_hydrology_v5_three_realms")
                        ||id.equals("realscale:geomorph_120_hydrology_v5_extended");
                }).orElse(false);
        var candidates=adaptive?RealScaleSpawnSearch.searchWide(origin.getX(),origin.getZ(),sea,target,(x,z)->{
            if(!level.getWorldBorder().isWithinBounds(new BlockPos(x,sea,z)))return null;
            preliminary[0]++;
            double h=128*(state.router().initialDensityWithoutJaggedness().compute(
                    new DensityFunction.SinglePointContext(x,sea,z))-.390625);
            return Double.isFinite(h)&&h>0?sea+(int)Math.round(h):null;
        },exact):RealScaleSpawnSearch.search(origin.getX(),origin.getZ(),sea,target,exact);
        BlockPos best=null;int error=Integer.MAX_VALUE,checked=0;
        for(var candidate:candidates){
            // At most three FULL chunks, never one per coarse probe. Verify the
            // generated surface (including trees/features), not noise alone.
            level.getChunk(candidate.x()>>4,candidate.z()>>4);checked++;
            for(int dz=-2;dz<=2;dz+=2)for(int dx=-2;dx<=2;dx+=2){
                int x=candidate.x()+dx,z=candidate.z()+dz;
                int y=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
                if(y<=sea||y>=level.getMaxBuildHeight()-1)continue;
                BlockPos pos=new BlockPos(x,y,z);
                if(!level.getWorldBorder().isWithinBounds(pos))continue;
                var foot=level.getBlockState(pos);var head=level.getBlockState(pos.above());
                var floor=level.getBlockState(pos.below());
                if(!foot.getFluidState().isEmpty()||!head.getFluidState().isEmpty()||!floor.getFluidState().isEmpty()
                   ||!foot.getCollisionShape(level,pos).isEmpty()||!head.getCollisionShape(level,pos.above()).isEmpty()
                   ||!floor.isFaceSturdy(level,pos.below(),Direction.UP)
                   ||floor.is(Blocks.MAGMA_BLOCK)||floor.is(Blocks.POWDER_SNOW)
                   ||floor.is(Blocks.CACTUS)||floor.is(Blocks.CAMPFIRE)||floor.is(Blocks.SOUL_CAMPFIRE)
                   ||foot.is(Blocks.POWDER_SNOW)||head.is(Blocks.POWDER_SNOW))continue;
                int e=RealScaleSpawnSearch.error(y-sea,target);
                if(e<error){best=pos;error=e;}
            }
            if(error<=RealScaleSpawnSearch.TOLERANCE)break;
        }
        if(best!=null)System.err.println("REALSCALE_ALTITUDE_SPAWN requested="+requested+" target="+target
                +" actual="+(best.getY()-sea)+" error="+error+" x="+best.getX()+" y="+best.getY()+" z="+best.getZ()
                +" probes="+probes[0]+" fullChunks="+checked+" safe=true preliminary="+preliminary[0]+" elapsed_ms="+((System.nanoTime()-start)/1_000_000.0));
        return best;
    }

    @Unique
    private static BlockPos realscale$sampleSpawnColumn(ServerLevel level,
            ChunkGenerator generator, RandomState randomState,
            ChunkPos chunk) {
        BlockPos bestDry = null;
        int bestDryFloor = Integer.MIN_VALUE;
        BlockPos bestFallback = null;
        int bestFallbackFloor = Integer.MIN_VALUE;
        int minY = level.getMinBuildHeight();
        int maxY = level.getMaxBuildHeight();

        for (int[] offset : REALSCALE$SPAWN_OFFSETS) {
            int x = chunk.getMinBlockX() + offset[0];
            int z = chunk.getMinBlockZ() + offset[1];
            int motion = generator.getBaseHeight(x, z,
                    Heightmap.Types.MOTION_BLOCKING, level, randomState);
            if (motion <= minY + 1 || motion >= maxY - 1) {
                continue;
            }

            int floor = generator.getBaseHeight(x, z,
                    Heightmap.Types.OCEAN_FLOOR, level, randomState);
            BlockPos candidate = new BlockPos(x, motion, z);
            if (floor > bestFallbackFloor) {
                bestFallbackFloor = floor;
                bestFallback = candidate;
            }

            // Match the vanilla rejection for a water-covered/obstructed
            // surface without loading a FULL chunk to inspect block states.
            if (motion > floor) {
                int surface = generator.getBaseHeight(x, z,
                        Heightmap.Types.WORLD_SURFACE, level, randomState);
                if (surface <= motion && surface > floor) {
                    continue;
                }
            }

            if (floor > bestDryFloor) {
                bestDryFloor = floor;
                bestDry = candidate;
            }
        }

        if (bestDry != null) {
            return bestDry;
        }
        if (bestFallback != null) {
            // The climate sampler normally selects land. If all nine sampled
            // columns are water/foliage, retain the best local terrain column
            // rather than generating up to 120 additional chunks.
            return bestFallback;
        }

        int x = chunk.getMinBlockX() + 8;
        int z = chunk.getMinBlockZ() + 8;
        int y = Math.max(minY + 1, Math.min(maxY - 2, level.getSeaLevel() + 1));
        return new BlockPos(x, y, z);
    }
}



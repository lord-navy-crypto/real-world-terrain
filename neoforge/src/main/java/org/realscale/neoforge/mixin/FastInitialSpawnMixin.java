package org.realscale.neoforge.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.MiscOverworldFeatures;
import net.minecraft.world.level.GameRules;
import org.realscale.neoforge.RealScaleSpawnAnchor;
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
 * Keep vanilla behavior for debug worlds, random bonus-chest worlds, and every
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
        if (debugWorld || !level.dimension().equals(Level.OVERWORLD)) {
            return;
        }

        ServerChunkCache chunks = level.getChunkSource();
        ChunkGenerator generator = chunks.getGenerator();
        if (!(generator.getBiomeSource() instanceof SkyOceanBiomeSource)
                && !(generator.getBiomeSource() instanceof CompatibilityBiomeSource)) {
            return;
        }

        RealScaleSpawnConfig preference=RealScaleSpawnConfig.read();
        if(bonusChest&&!preference.targeted())return;
        RandomState randomState = chunks.randomState();
        long climateStart = System.nanoTime();
        BlockPos climateTarget = randomState.sampler().findSpawnPosition();
        long climateNanos = System.nanoTime() - climateStart;
        ChunkPos spawnChunk = new ChunkPos(climateTarget);
        if(preference.targeted()){
            System.err.println("REALSCALE_ALTITUDE_REQUEST requested="+preference.altitude()+" sea="+level.getSeaLevel()+" bonusChest="+bonusChest);
            BlockPos chosen=realscale$altitudeSpawn(level,generator,randomState,climateTarget,preference.altitude());
            if(chosen!=null){
                int target=RealScaleSpawnSearch.presetTarget(preference.altitude(),level.getSeaLevel(),level.getMaxBuildHeight());
                if(bonusChest){
                    var chest=level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getHolder(MiscOverworldFeatures.BONUS_CHEST);
                    if(chest.isPresent())chest.get().value().place(level,generator,level.getRandom(),chosen);
                    if(!RealScaleSpawnAnchor.safe(level,chosen)){
                        var alternative=realscale$bestInChunk(level,chosen.getX()>>4,chosen.getZ()>>4,target);
                        if(alternative!=null)chosen=alternative;
                    }
                }
                levelData.setSpawn(chosen,0.0F);
                // The selected safe point, rather than a random nearby column.
                level.getGameRules().getRule(GameRules.RULE_SPAWN_RADIUS).set(0,level.getServer());
                if(RealScaleSpawnAnchor.safe(level,chosen)){
                    RealScaleSpawnAnchor.record(level,chosen,preference.altitude(),target);
                    System.err.println("REALSCALE_ALTITUDE_ANCHOR requested="+preference.altitude()+" actual="+(chosen.getY()-level.getSeaLevel())+" x="+chosen.getX()+" y="+chosen.getY()+" z="+chosen.getZ());
                }
                ci.cancel();return;
            }
            System.err.println("REALSCALE_ALTITUDE_SPAWN_FALLBACK requested="+preference.altitude()+" sea="+level.getSeaLevel()+" no safe finalist; keeping default initial spawn");
        }
        if(bonusChest)return; // vanilla fallback still places the chest if no safe target was found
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
        RealScaleSpawnSearch.Probe exactRaw=(x,z)->{
            if(!level.getWorldBorder().isWithinBounds(new BlockPos(x,sea,z)))return null;
            probes[0]++;
            int floor=generator.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR,level,state);
            if(floor<=sea||floor>=level.getMaxBuildHeight()-1)return null;
            int surface=generator.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE,level,state);
            return surface==floor?floor:null;
        };
        RealScaleSpawnSearch.Probe exact=RealScaleSpawnSearch.memoize(exactRaw);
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
                        ||id.equals("realscale:geomorph_120_hydrology_v5_extended")
                        ||id.equals("realscale:geomorph_120_hydrology_v6_three_realms")
                        ||id.equals("realscale:geomorph_120_hydrology_v6_extended")
                        ||id.equals("realscale:geomorph_120_hydrology_v7_three_realms")
                        ||id.equals("realscale:geomorph_120_hydrology_v7_extended")
                        ||id.equals("realscale:geomorph_120_hydrology_v8_three_realms")
                        ||id.equals("realscale:geomorph_120_hydrology_v8_extended")
                        ||id.equals("realscale:geomorph_120_hydrology_v9_three_realms")
                        ||id.equals("realscale:geomorph_120_hydrology_v9_extended")
                        ||id.equals("realscale:geomorph_120_hydrology_v10_three_realms")
                        ||id.equals("realscale:geomorph_120_hydrology_v10_extended");
                }).orElse(false);
        RealScaleSpawnSearch.Probe estimate=(x,z)->{
            if(!level.getWorldBorder().isWithinBounds(new BlockPos(x,sea,z)))return null;
            preliminary[0]++;
            double h=128*(state.router().initialDensityWithoutJaggedness().compute(
                    new DensityFunction.SinglePointContext(x,sea,z))-.390625);
            return Double.isFinite(h)&&h>0?sea+(int)Math.round(h):null;
        };
        // Version 6: cheap uncarved shortlist first, with the original
        // hydrology-aware search as a fallback if no exact safe point is found.
        DensityFunction source=org.realscale.neoforge.GeoMorphPreliminaryDensity.unwrap(state.router().initialDensityWithoutJaggedness());
        if(source instanceof org.realscale.neoforge.ExtendedPreliminaryDensity p)source=p.heightSignal();
        else if(source instanceof org.realscale.neoforge.GeoMorphPreliminaryDensity p)source=p.heightSignal();
        source=org.realscale.neoforge.GeoMorphPreliminaryDensity.unwrap(source);
        org.realscale.neoforge.GeoMorphMetricDensity metric=source instanceof org.realscale.neoforge.GeoMorphMetricDensity m&&m.geologyEnabled()?m:null;
        RealScaleSpawnSearch.Probe fast=(x,z)->{
            if(!level.getWorldBorder().isWithinBounds(new BlockPos(x,sea,z)))return null;
            preliminary[0]++;
            double h=metric.rawAltitude37(x,z);
            return Double.isFinite(h)&&h>0?sea+(int)Math.round(h):null;
        };
        BlockPos best=null;int error=Integer.MAX_VALUE,checked=0;
        java.util.HashSet<Long> loaded=new java.util.HashSet<>();
        for(int pass=0;pass<(adaptive&&metric!=null?2:1);pass++){
            java.util.List<RealScaleSpawnSearch.Sample> candidates;
            if(adaptive&&metric!=null&&metric.rechargeEnabled38()){
                var ranked=RealScaleSpawnSearch.rankWide(origin.getX(),origin.getZ(),sea,target,pass==0?fast:estimate);
                var first=RealScaleSpawnSearch.firstExactWide(ranked,sea,target,exact);
                if(first!=null){
                    int chunkX=first.x()>>4,chunkZ=first.z()>>4;
                    long key=((long)chunkX<<32)|(chunkZ&0xffffffffL);
                    if(loaded.add(key)){
                        level.getChunk(chunkX,chunkZ);checked++;
                        BlockPos pos=realscale$bestInChunk(level,chunkX,chunkZ,target);
                        if(pos!=null){
                            int e=RealScaleSpawnSearch.error(pos.getY()-sea,target);
                            if(e<error){best=pos;error=e;}
                        }
                        if(error==0)break;
                    }
                }
                candidates=RealScaleSpawnSearch.verifyWide(ranked,origin.getX(),origin.getZ(),sea,target,exact);
            }else{
                candidates=adaptive?RealScaleSpawnSearch.searchWide(origin.getX(),origin.getZ(),sea,target,
                    metric!=null&&pass==0?fast:estimate,exact):RealScaleSpawnSearch.search(origin.getX(),origin.getZ(),sea,target,exact);
            }
            for(var candidate:candidates){
                int chunkX=candidate.x()>>4,chunkZ=candidate.z()>>4;
                long key=((long)chunkX<<32)|(chunkZ&0xffffffffL);
                if(!loaded.add(key))continue;
                level.getChunk(chunkX,chunkZ);checked++;
                BlockPos pos=realscale$bestInChunk(level,chunkX,chunkZ,target);
                if(pos!=null){
                    int e=RealScaleSpawnSearch.error(pos.getY()-sea,target);
                    if(e<error){best=pos;error=e;}
                }
                if(error==0)break;
            }
            if(error==0)break;
        }
        if(best!=null)System.err.println("REALSCALE_ALTITUDE_SPAWN requested="+requested+" target="+target
                +" actual="+(best.getY()-sea)+" error="+error+" x="+best.getX()+" y="+best.getY()+" z="+best.getZ()
                +" probes="+probes[0]+" fullChunks="+checked+" safe=true preliminary="+preliminary[0]+" elapsed_ms="+((System.nanoTime()-start)/1_000_000.0));
        return best;
    }

    @Unique
    private static BlockPos realscale$bestInChunk(ServerLevel level,int chunkX,int chunkZ,int target){
        BlockPos best=null;int closest=Integer.MAX_VALUE;
        // Center-out Chebyshev rings: stable tie-break, never loads adjacent columns.
        for(int ring=0;ring<=8;ring++)for(int dz=-ring;dz<=ring;dz++)for(int dx=-ring;dx<=ring;dx++){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=ring||dx==8||dz==8)continue;
            int x=(chunkX<<4)+8+dx,z=(chunkZ<<4)+8+dz;
            int y=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
            int error=RealScaleSpawnSearch.error(y-level.getSeaLevel(),target);
            if(error>=closest)continue;
            BlockPos pos=new BlockPos(x,y,z);
            if(!RealScaleSpawnAnchor.safe(level,pos))continue;
            best=pos;closest=error;if(error==0)return best;
        }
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



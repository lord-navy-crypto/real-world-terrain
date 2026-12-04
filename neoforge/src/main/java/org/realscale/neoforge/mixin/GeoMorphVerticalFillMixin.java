package org.realscale.neoforge.mixin;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.realscale.neoforge.GeoMorphMetric;
import org.realscale.neoforge.GeoMorphMetricDensity;
import org.realscale.neoforge.GeoMorphPreliminaryDensity;
import org.realscale.neoforge.GeoMorphVerticalBand;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Opt-in, preview-only. Shortens the actual vanilla doFill vertical loop.
 * Original section locks, NoiseChunk extent, biome generation, carvers,
 * surface rules, structures, heightmaps and lighting remain vanilla.
 */
@Mixin(value=NoiseBasedChunkGenerator.class,remap=false)
public abstract class GeoMorphVerticalFillMixin {
    @Shadow @Final private Holder<NoiseGeneratorSettings> settings;
    @Unique private static final ResourceKey<NoiseGeneratorSettings> REALSCALE$PREVIEW=
            ResourceKey.create(Registries.NOISE_SETTINGS,ResourceLocation.fromNamespaceAndPath("realscale","georeal_ultimate_geomorph_preview"));
    @Unique private static final AtomicInteger REALSCALE$REPORTS=new AtomicInteger();

    @Unique private static DensityFunction realscale$unwrap(DensityFunction f){
        for(int i=0;i<8&&f instanceof DensityFunctions.HolderHolder h;i++)f=h.function().value();
        return f;
    }

    @ModifyVariable(method="doFill",at=@At("HEAD"),argsOnly=true,ordinal=1,remap=false)
    private int realscale$trimProvenSky(int count,Blender blender,
            StructureManager structures,RandomState random,ChunkAccess chunk,int minCellY,int originalCount){
        if(!settings.is(REALSCALE$PREVIEW)||count!=originalCount||blender!=Blender.empty())
            return count;
        var config=settings.value();
        var noise=config.noiseSettings();
        int step=noise.getCellHeight();
        int minY=minCellY*step;
        if(minY!=GeoMorphMetric.MIN_Y||noise.minY()!=minY
                ||(long)minY+(long)count*step!=GeoMorphMetric.MAX_Y+1L
                ||config.seaLevel()!=GeoMorphMetric.SEA_Y||config.oreVeinsEnabled()
                ||!chunk.getAllReferences().isEmpty())return count;

        // Reject modified router graphs, including custom datapack cave/sky
        // densities. Equality is structural for the vanilla records.
        var registry=structures.registryAccess().registryOrThrow(Registries.DENSITY_FUNCTION);
        var heightKey=ResourceKey.create(Registries.DENSITY_FUNCTION,
                ResourceLocation.fromNamespaceAndPath("realscale","georeal_ultimate_geomorph_preview/height_signal"));
        var terrainKey=ResourceKey.create(Registries.DENSITY_FUNCTION,
                ResourceLocation.fromNamespaceAndPath("realscale","georeal_ultimate_geomorph_preview/terrain_density"));
        var height=registry.getHolder(heightKey);
        var terrain=registry.getHolder(terrainKey);
        if(height.isEmpty()||terrain.isEmpty()
                ||!(realscale$unwrap(height.get().value()) instanceof GeoMorphMetricDensity))return count;
        var expected=DensityFunctions.add(new DensityFunctions.HolderHolder(height.get()),
                DensityFunctions.yClampedGradient(minY,GeoMorphMetric.MAX_Y+1,
                        (config.seaLevel()-minY)/128.0,
                        (config.seaLevel()-(GeoMorphMetric.MAX_Y+1))/128.0));
        var raw=config.noiseRouter();
        if(!expected.equals(realscale$unwrap(raw.finalDensity()))
                ||!expected.equals(realscale$unwrap(terrain.get().value())))return count;
        if(!(realscale$unwrap(raw.initialDensityWithoutJaggedness()) instanceof GeoMorphPreliminaryDensity preliminary)
                ||!preliminary.usesHeight(height.get().value()))return count;

        // Beardifier uses the chunk's structure-reference list. If there are
        // any terrain-adapting starts (including custom structures), fall back.
        if(!structures.startsForStructure(chunk.getPos(),s->true).isEmpty())return count;
        var density=random.router().finalDensity();
        int x=chunk.getPos().getMinBlockX(),z=chunk.getPos().getMinBlockZ();
        double top=GeoMorphVerticalBand.upperSurface(x,z,minY,GeoMorphMetric.MAX_Y,
                (px,pz)->config.seaLevel()+128.0*density.compute(
                        new DensityFunction.SinglePointContext((int)px,config.seaLevel(),(int)pz)));
        int retained=GeoMorphVerticalBand.retainedCells(minY,step,count,config.seaLevel(),top);
        if(retained>=count)return count;
        // Never skip a section containing existing blocks. The top partial
        // section is included here as a conservative fallback.
        int cutoff=minY+retained*step;
        for(int y=cutoff;y<=GeoMorphMetric.MAX_Y;y=(Math.floorDiv(y,16)+1)*16){
            if(!chunk.getSection(chunk.getSectionIndex(y)).hasOnlyAir())return count;
        }
        if(REALSCALE$REPORTS.getAndIncrement()<32)
            System.err.println("REALSCALE_GEOMORPH_VERTICAL_SKIP chunk="+chunk.getPos()
                    +" retained_cells="+retained+" full_cells="+count
                    +" skipped_block_positions="+((long)(count-retained)*step*256L)
                    +" cutoff_y="+cutoff+" max_surface_y="+top);
        return retained;
    }
}

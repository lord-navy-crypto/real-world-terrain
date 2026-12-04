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
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.block.state.BlockState;
import org.realscale.neoforge.GeoMorphSolidCells;
import org.realscale.neoforge.GeoMorphAirCells;
import net.minecraft.world.level.block.Blocks;
import org.realscale.neoforge.GeoMorphFillWork;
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
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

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
    @Unique private static final boolean REALSCALE$SOLID=Boolean.getBoolean("realscale.experimental.geomorph.solidCells");
    @Unique private static final boolean REALSCALE$AIR=Boolean.getBoolean("realscale.experimental.geomorph.airCells");
    @Unique private static final boolean REALSCALE$TRACE=Boolean.getBoolean("realscale.experimental.geomorph.trace");
    @Unique private static final AtomicInteger REALSCALE$TRACE_REPORTS=new AtomicInteger();
    @Unique private static final ThreadLocal<GeoMorphFillWork> REALSCALE$WORK=ThreadLocal.withInitial(GeoMorphFillWork::new);
    @Unique private static final AtomicInteger REALSCALE$SOLID_REPORTS=new AtomicInteger();


    @Unique private static DensityFunction realscale$unwrap(DensityFunction f){
        for(int i=0;i<8&&f instanceof DensityFunctions.HolderHolder h;i++)f=h.function().value();
        return f;
    }

    @Unique private static void realscale$trace(ChunkAccess chunk,String outcome,String reason){
        if(REALSCALE$TRACE&&REALSCALE$TRACE_REPORTS.getAndIncrement()<96)
            System.err.println("REALSCALE_GEOMORPH_VERTICAL_TRACE chunk="+chunk.getPos()
                    +" outcome="+outcome+" reason="+reason);
    }
    @Unique private static int realscale$reject(int count,ChunkAccess chunk,String reason){
        realscale$trace(chunk,"fallback",reason);
        return count;
    }

    @ModifyVariable(method="doFill",at=@At("HEAD"),argsOnly=true,ordinal=1,remap=false)
    private int realscale$trimProvenSky(int count,Blender blender,
            StructureManager structures,RandomState random,ChunkAccess chunk,int minCellY,int originalCount){
        if(REALSCALE$SOLID)REALSCALE$WORK.get().reset();
        realscale$trace(chunk,"entered","minCellY="+minCellY+" count="+count+" originalCount="+originalCount);
        if(!settings.is(REALSCALE$PREVIEW))return realscale$reject(count,chunk,"wrong_noise_settings");
        if(count!=originalCount)return realscale$reject(count,chunk,"count_already_modified");
        if(blender!=Blender.empty())return realscale$reject(count,chunk,"non_empty_blender");
        var config=settings.value();
        var noise=config.noiseSettings();
        int step=noise.getCellHeight();
        int minY=minCellY*step;
        if(minY!=GeoMorphMetric.MIN_Y)return realscale$reject(count,chunk,"min_y_mismatch actual="+minY);
        if(noise.minY()!=minY)return realscale$reject(count,chunk,"noise_min_y_mismatch actual="+noise.minY());
        if((long)minY+(long)count*step!=GeoMorphMetric.MAX_Y+1L)
            return realscale$reject(count,chunk,"vertical_extent_mismatch step="+step+" count="+count);
        if(config.seaLevel()!=GeoMorphMetric.SEA_Y)
            return realscale$reject(count,chunk,"sea_level_mismatch actual="+config.seaLevel());
        if(config.oreVeinsEnabled())return realscale$reject(count,chunk,"ore_veins_enabled");
        if(!chunk.getAllReferences().isEmpty())
            return realscale$reject(count,chunk,"structure_references="+chunk.getAllReferences().size());

        // Reject modified router graphs, including custom datapack cave/sky
        // densities. Equality is structural for the vanilla records.
        var registry=structures.registryAccess().registryOrThrow(Registries.DENSITY_FUNCTION);
        var heightKey=ResourceKey.create(Registries.DENSITY_FUNCTION,
                ResourceLocation.fromNamespaceAndPath("realscale","georeal_ultimate_geomorph_preview/height_signal"));
        var terrainKey=ResourceKey.create(Registries.DENSITY_FUNCTION,
                ResourceLocation.fromNamespaceAndPath("realscale","georeal_ultimate_geomorph_preview/terrain_density"));
        var height=registry.getHolder(heightKey);
        var terrain=registry.getHolder(terrainKey);
        if(height.isEmpty())return realscale$reject(count,chunk,"height_density_key_missing");
        if(terrain.isEmpty())return realscale$reject(count,chunk,"terrain_density_key_missing");
        if(!(realscale$unwrap(height.get().value()) instanceof GeoMorphMetricDensity))
            return realscale$reject(count,chunk,"height_density_not_geomorph_metric");
        // HOLDER_HELPER_CODEC wraps both referenced and inline density
        // arguments in HolderHolder. Mirror that exact runtime graph: the
        // inline gradient is represented by Holder.direct(...), not bare.
        var expected=DensityFunctions.add(new DensityFunctions.HolderHolder(height.get()),
                new DensityFunctions.HolderHolder(Holder.direct(
                        DensityFunctions.yClampedGradient(minY,GeoMorphMetric.MAX_Y+1,
                                (config.seaLevel()-minY)/128.0,
                                (config.seaLevel()-(GeoMorphMetric.MAX_Y+1))/128.0))));
        var raw=config.noiseRouter();
        DensityFunction rawFinal=raw.finalDensity();
        DensityFunction actualFinal=realscale$unwrap(rawFinal);
        if(!expected.equals(actualFinal))
            return realscale$reject(count,chunk,"router_final_density_mismatch rawClass="
                    +rawFinal.getClass().getName()+" raw="+rawFinal
                    +" actualClass="+actualFinal.getClass().getName()+" actual="+actualFinal
                    +" expectedClass="+expected.getClass().getName()+" expected="+expected
                    +" registryTerrain="+realscale$unwrap(terrain.get().value()));
        if(!expected.equals(realscale$unwrap(terrain.get().value())))
            return realscale$reject(count,chunk,"registry_terrain_density_mismatch");
        if(!(realscale$unwrap(raw.initialDensityWithoutJaggedness()) instanceof GeoMorphPreliminaryDensity preliminary))
            return realscale$reject(count,chunk,"preliminary_density_not_geomorph");
        if(!preliminary.usesHeight(height.get().value()))
            return realscale$reject(count,chunk,"preliminary_height_signal_mismatch");

        // Beardifier uses the chunk's structure-reference list. If there are
        // any terrain-adapting starts (including custom structures), fall back.
        if(!structures.startsForStructure(chunk.getPos(),s->true).isEmpty())
            return realscale$reject(count,chunk,"structure_starts_present");
        var density=random.router().finalDensity();
        int x=chunk.getPos().getMinBlockX(),z=chunk.getPos().getMinBlockZ();
        GeoMorphSolidCells solid=REALSCALE$SOLID&&noise.getCellWidth()==4&&step==4
                &&config.defaultBlock().getFluidState().isEmpty()
                &&!config.defaultBlock().isAir()
                ?new GeoMorphSolidCells(noise.getCellWidth(),minY,step):null;
        GeoMorphAirCells air=solid!=null&&REALSCALE$AIR?new GeoMorphAirCells():null;
        double top=GeoMorphVerticalBand.upperSurface(x,z,minY,GeoMorphMetric.MAX_Y,(px,pz)->{
            double h=config.seaLevel()+128.0*density.compute(
                    new DensityFunction.SinglePointContext((int)px,config.seaLevel(),(int)pz));
            if(solid!=null&&px>=x&&px<x+16&&pz>=z&&pz<z+16)
                solid.observe((int)px-x,(int)pz-z,h);
            if(air!=null)air.observe((int)px-x,(int)pz-z,h);
            return h;
        });
        if(!Double.isFinite(top))return realscale$reject(count,chunk,"upper_surface_not_finite");
        if(solid!=null){
            if(air!=null)air.seal(config.seaLevel());
            REALSCALE$WORK.get().setPlan(solid,air,minY);
        }
        int retained=GeoMorphVerticalBand.retainedCells(minY,step,count,config.seaLevel(),top);
        if(retained>=count)
            return realscale$reject(count,chunk,"no_vertical_cutoff top="+top+" retained="+retained+" count="+count);
        // Never skip a section containing existing blocks. The top partial
        // section is included here as a conservative fallback.
        int cutoff=minY+retained*step;
        for(int y=cutoff;y<=GeoMorphMetric.MAX_Y;y=(Math.floorDiv(y,16)+1)*16){
            if(!chunk.getSection(chunk.getSectionIndex(y)).hasOnlyAir())
                return realscale$reject(count,chunk,"upper_section_not_air y="+y);
        }
        if(REALSCALE$REPORTS.getAndIncrement()<32)
            System.err.println("REALSCALE_GEOMORPH_VERTICAL_SKIP chunk="+chunk.getPos()
                    +" retained_cells="+retained+" full_cells="+count
                    +" skipped_block_positions="+((long)(count-retained)*step*256L)
                    +" cutoff_y="+cutoff+" max_surface_y="+top);
        realscale$trace(chunk,"accepted","retained_cells="+retained+" full_cells="+count+" max_surface_y="+top);
        return retained;
    }
    // Keep cell selection synchronized with NoiseChunk's aquifer/interpolator
    // state. Proven solid cells omit only per-block interpolation updates and
    // material evaluation; vanilla still writes blocks and heightmaps.
    @Redirect(method="doFill",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/levelgen/NoiseChunk;advanceCellX(I)V"),remap=false)
    private void realscale$advance(NoiseChunk noise,int cellX){
        if(REALSCALE$SOLID)REALSCALE$WORK.get().advance(cellX);
        noise.advanceCellX(cellX);
    }
    @Redirect(method="doFill",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/levelgen/NoiseChunk;selectCellYZ(II)V"),remap=false)
    private void realscale$select(NoiseChunk noise,int cellY,int cellZ){
        // Keep NoiseChunk's aquifer/interpolator cursor synchronized even
        // when the material fast path proves this cell solid.
        if(REALSCALE$SOLID)REALSCALE$WORK.get().select(cellY,cellZ);
        noise.selectCellYZ(cellY,cellZ);
    }
    @Redirect(method="doFill",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/levelgen/NoiseChunk;updateForY(ID)V"),remap=false)
    private void realscale$y(NoiseChunk noise,int y,double delta){
        if(!REALSCALE$SOLID||!REALSCALE$WORK.get().isFast())noise.updateForY(y,delta);
    }
    @Redirect(method="doFill",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/levelgen/NoiseChunk;updateForX(ID)V"),remap=false)
    private void realscale$x(NoiseChunk noise,int x,double delta){
        if(!REALSCALE$SOLID||!REALSCALE$WORK.get().isFast())noise.updateForX(x,delta);
    }
    @Redirect(method="doFill",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/levelgen/NoiseChunk;updateForZ(ID)V"),remap=false)
    private void realscale$z(NoiseChunk noise,int z,double delta){
        if(!REALSCALE$SOLID||!REALSCALE$WORK.get().isFast())noise.updateForZ(z,delta);
    }
    @Redirect(method="doFill",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/levelgen/NoiseChunk;getInterpolatedState()Lnet/minecraft/world/level/block/state/BlockState;"),remap=false)
    private BlockState realscale$material(NoiseChunk noise){
        // Vanilla uses its configured default block when this method returns null.
        if(REALSCALE$SOLID){
            GeoMorphFillWork work=REALSCALE$WORK.get();
            if(work.isSolid())return null;
            if(work.isAir())return Blocks.AIR.defaultBlockState();
        }
        return ((GeoMorphNoiseChunkInvoker)(Object)noise).realscale$originalMaterial();
    }
    @Inject(method="doFill",at=@At("RETURN"),remap=false)
    private void realscale$clear(Blender blender,StructureManager structures,RandomState random,
            ChunkAccess chunk,int minCellY,int count,CallbackInfoReturnable<ChunkAccess> cir){
        if(REALSCALE$SOLID){
            GeoMorphFillWork work=REALSCALE$WORK.get();
            int skipped=work.skippedCells();
            int airSkipped=work.airSkippedCells();
            if((skipped>0||airSkipped>0)&&REALSCALE$SOLID_REPORTS.get()<16
                    &&REALSCALE$SOLID_REPORTS.getAndIncrement()<16)
                System.err.println("REALSCALE_GEOMORPH_SOLID_CELL_SKIP chunk="+chunk.getPos()
                        +" cells="+skipped+" local_air_cells="+airSkipped
                        +" avoided_density_positions="+(64L*(skipped+airSkipped)));
            work.reset();
        }
    }
}

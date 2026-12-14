package org.realscale.neoforge;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.LongAdder;
import org.realscale.research.cubic.*;

/**
 * JDK-only bridge to the actual pure-Java RealScale morphology, height and
 * giant cave kernels. This returns DENSITY signs, not Minecraft blocks.
 * The caller supplies immutable, thread-safe horizontal input fields; the
 * seeded Minecraft NoiseRouter, interpolation, aquifers and features are absent.
 */
public final class RealScaleCubeDensityProbe implements CubeBackend {
    public static final byte VOID=0,SOLID=1;
    public record Signals(double original,double continent,double erosion,double region,double temperature,double humidity) {
        public Signals {
            if(!Double.isFinite(original)||!Double.isFinite(continent)||!Double.isFinite(erosion)
                    ||!Double.isFinite(region)||!Double.isFinite(temperature)||!Double.isFinite(humidity))
                throw new IllegalArgumentException("nonfinite horizontal input");
        }
    }
    @FunctionalInterface public interface HorizontalFields { Signals sample(int x,int z); }
    private record ColumnKey(int x,int z) {}
    public record Metrics(long columnsBuilt,long columnHits,long uniformVoid,long visitedVoxels) {}
    private final HorizontalFields fields;
    // Natural Automate height_signal.json coefficients at the research parent.
    private final TerrainArchetypeMath morphology=new TerrainArchetypeMath("natural_automate",
            0.92,0.38,0.07,0.72,0.36,0.3,0.5,0.5,1.05,0.25,12000);
    private final ThreadLocal<LinkedHashMap<ColumnKey,double[]>> columns=
            ThreadLocal.withInitial(()->new LinkedHashMap<>(16,0.75f,true));
    private final LongAdder built=new LongAdder(),hits=new LongAdder(),skipped=new LongAdder(),visited=new LongAdder();
    private final int columnsPerWorker;
    public RealScaleCubeDensityProbe(HorizontalFields fields,int columnsPerWorker) {
        this.fields=Objects.requireNonNull(fields);
        if(columnsPerWorker<0||columnsPerWorker>128)throw new IllegalArgumentException("column cache limit");
        this.columnsPerWorker=columnsPerWorker;
    }
    public Metrics metrics(){return new Metrics(built.sum(),hits.sum(),skipped.sum(),visited.sum());}
    public double normalizedAltitude(int x,int z) {
        Signals s=Objects.requireNonNull(fields.sample(x,z));
        double h=morphology.compute(s.original,s.continent,s.erosion,s.region,s.temperature,s.humidity,x,z);
        double a=ExtendedSkyMath.normalizedHeight(h);
        if(!Double.isFinite(a))throw new IllegalArgumentException("nonfinite morphology result");
        return a;
    }
    /** Exact evaluation order of terrain_density.json's gradient plus altitude. */
    public static double base(double altitude,int y) {
        double t=Math.max(0.0,Math.min(1.0,(y-(double)ExtendedVerticalMath.MIN_Y)/ExtendedVerticalMath.HEIGHT));
        return altitude+(0.9921875+t*(-30.7578125-0.9921875));
    }
    public static int uncarvedSurface(double altitude) {
        int low=ExtendedVerticalMath.MIN_Y,high=ExtendedVerticalMath.MAX_Y_EXCLUSIVE-1,found=low-1;
        while(low<=high){int mid=low+(high-low)/2;
            if(base(altitude,mid)>0){found=mid;low=mid+1;}else high=mid-1;}
        return found;
    }
    // Restricted density-only subset of ExtendedTerrainCaverns: warp=0,
    // small caves disabled. Direct production geometry kernels are used.
    // The brute mode deliberately bypasses the production column masks.
    static double density(double original,int x,int y,int z,boolean indexed) {
        if(y<ExtendedVerticalMath.MIN_Y+ExtendedVerticalMath.CAVE_BOTTOM_MARGIN||original<=0)return original;
        double canonical=ExtendedVerticalMath.canonicalCaveY(y);
        int cy=(int)Math.floor(canonical);
        if(cy<GrandOverworldCaveNetwork.MIN_Y)return original;
        double entrance=cy>=110&&cy<=GrandOverworldCaveNetwork.MAX_Y
                ?GrandOverworldCaveNetwork.entranceStrength(x,cy,z):0;
        if(!ExtendedVerticalMath.buried(original))
            return entrance>0?Math.min(original,-2.0*entrance):original;
        double existing,addition;
        if(indexed) {
            long m=cy>GrandOverworldCaveNetwork.MAX_GEOMETRY_Y+2?0L:GrandOverworldCaveNetwork.componentMaskForColumn(x,z);
            int extra=cy<GrandOverworldCaveDesignV2.MIN_EXTRA_Y-2||cy>GrandOverworldCaveDesignV2.MAX_EXTRA_Y+2
                    ?0:GrandOverworldCaveDesignV2.componentMaskForColumn(x,z);
            existing=m==0?0:GrandOverworldCaveNetwork.strengthFromColumnWithMask(x,z,x,canonical,z,m);
            addition=GrandOverworldCaveDesignV2.mayTouchColumn(x,cy,z,extra)
                    ?GrandOverworldCaveDesignV2.strengthFromColumn(x,z,x,canonical,z,extra):0;
        } else {
            existing=GrandOverworldCaveNetwork.strength(x,canonical,z);
            addition=GrandOverworldCaveDesignV2.strength(x,canonical,z);
        }
        double result=RealScaleDomainComposition.compose(original,1.0,Math.max(existing,addition));
        return Math.min(result,entrance>0?-2.0*entrance:original);
    }
    private double[] column(CubeKey key,boolean cached) {
        var id=new ColumnKey(key.x(),key.z());
        var map=columns.get();
        if(cached&&columnsPerWorker>0) {
            double[] old=map.get(id);if(old!=null){hits.increment();return old;}
        }
        double[] a=new double[256];
        for(int z=0;z<16;z++)for(int x=0;x<16;x++)a[z*16+x]=normalizedAltitude(key.blockX(x),key.blockZ(z));
        if(cached) {
            built.increment();
            if(columnsPerWorker>0){map.put(id,a);while(map.size()>columnsPerWorker)map.pollFirstEntry();}
        }
        return a;
    }
    public CubeData terrain(CubeKey key,boolean optimized) {
        if(!CubeBounds.EXTENDED.contains(key))throw new IllegalArgumentException("expected Extended Overworld");
        double[] a=column(key,optimized);
        if(optimized) {
            // Base is monotonic in Y. These cave kernels can only subtract.
            boolean empty=true;
            for(double h:a)if(base(h,key.blockY(0))>0){empty=false;break;}
            if(empty){skipped.increment();return CubeData.uniform(VOID);}
            visited.add(CubeKey.VOLUME);
        }
        byte[] p=new byte[CubeKey.VOLUME];
        for(int y=0;y<16;y++)for(int z=0;z<16;z++)for(int x=0;x<16;x++) {
            int gy=key.blockY(y);
            double v=density(base(a[z*16+x],gy),key.blockX(x),gy,key.blockZ(z),optimized);
            p[CubeKey.index(x,y,z)]=v>0?SOLID:VOID;
        }
        return CubeData.from(p);
    }
    @Override public CubeData execute(CubeTask task,Map<CubeTask,CubeData> inputs) {
        if(!CubeBounds.EXTENDED.contains(task.cube())||!inputs.keySet().equals(Set.copyOf(task.dependencies(CubeBounds.EXTENDED))))
            throw new IllegalArgumentException("wrong dependency inputs");
        // Deliberately density-only: no claim to actual FEATURES/LIGHT/FULL.
        return switch(task.stage()) {
            case TERRAIN -> terrain(task.cube(),true);
            case FEATURES -> inputs.get(new CubeTask(task.cube(),CubeTask.Stage.TERRAIN));
            case LIGHT -> inputs.get(new CubeTask(task.cube(),CubeTask.Stage.FEATURES));
            case READY -> inputs.get(new CubeTask(task.cube(),CubeTask.Stage.LIGHT));
        };
    }
}

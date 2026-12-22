package org.realscale.neoforge;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import java.util.concurrent.atomic.AtomicReference;

/** Opt-in codec: explicitly metre-native height signal. Wired only into the
 * dedicated GeoMorph opt-in presets, never legacy presets. All input functions must be Y invariant and callable
 * with SinglePointContext, as enforced by the experimental exporter. */
public final class GeoMorphMetricDensity implements DensityFunction.SimpleFunction {
    private final DensityFunction continent,erosion,temperature,humidity,regionalSelector;
    private final boolean smoothTransitions,expandedCatalog,calibratedCatalog,spatialAuditCatalog;
    private final int elevationMode;
    private final boolean extremeCatalog;
    private final int hydrologyVersion;
    private final AtomicReference<GeoMorphHydrology29.Engine> hydro=new AtomicReference<>();
    private final AtomicReference<GeoMorphExtreme21.Engine> extreme=new AtomicReference<>();
    private final AtomicReference<GeoMorphMetric.Engine> engine=new AtomicReference<>();
    private final ThreadLocal<GeoMorphColumnMemo> memo=ThreadLocal.withInitial(GeoMorphColumnMemo::new);
    public GeoMorphMetricDensity(DensityFunction continent,DensityFunction erosion,DensityFunction temperature,DensityFunction humidity,DensityFunction regionalSelector){
        this(continent,erosion,temperature,humidity,regionalSelector,false);
    }
    public GeoMorphMetricDensity(DensityFunction continent,DensityFunction erosion,DensityFunction temperature,DensityFunction humidity,DensityFunction regionalSelector,boolean smoothTransitions){
        this(continent,erosion,temperature,humidity,regionalSelector,smoothTransitions,false);
    }
    public GeoMorphMetricDensity(DensityFunction continent,DensityFunction erosion,DensityFunction temperature,DensityFunction humidity,DensityFunction regionalSelector,boolean smoothTransitions,boolean expandedCatalog){
        this(continent,erosion,temperature,humidity,regionalSelector,smoothTransitions,expandedCatalog,false);
    }
    public GeoMorphMetricDensity(DensityFunction continent,DensityFunction erosion,DensityFunction temperature,DensityFunction humidity,DensityFunction regionalSelector,boolean smoothTransitions,boolean expandedCatalog,boolean calibratedCatalog){
        this(continent,erosion,temperature,humidity,regionalSelector,smoothTransitions,expandedCatalog,calibratedCatalog,false);
    }
    public GeoMorphMetricDensity(DensityFunction continent,DensityFunction erosion,DensityFunction temperature,DensityFunction humidity,DensityFunction regionalSelector,boolean smoothTransitions,boolean expandedCatalog,boolean calibratedCatalog,boolean spatialAuditCatalog){
        this(continent,erosion,temperature,humidity,regionalSelector,smoothTransitions,expandedCatalog,calibratedCatalog,spatialAuditCatalog,0);
    }
    public GeoMorphMetricDensity(DensityFunction continent,DensityFunction erosion,DensityFunction temperature,DensityFunction humidity,DensityFunction regionalSelector,boolean smoothTransitions,boolean expandedCatalog,boolean calibratedCatalog,boolean spatialAuditCatalog,int elevationMode){
        this(continent,erosion,temperature,humidity,regionalSelector,smoothTransitions,expandedCatalog,calibratedCatalog,spatialAuditCatalog,elevationMode,false);
    }
    public GeoMorphMetricDensity(DensityFunction continent,DensityFunction erosion,DensityFunction temperature,DensityFunction humidity,DensityFunction regionalSelector,boolean smoothTransitions,boolean expandedCatalog,boolean calibratedCatalog,boolean spatialAuditCatalog,int elevationMode,boolean extremeCatalog){
        this(continent,erosion,temperature,humidity,regionalSelector,smoothTransitions,expandedCatalog,calibratedCatalog,spatialAuditCatalog,elevationMode,extremeCatalog,0);
    }
    public GeoMorphMetricDensity(DensityFunction continent,DensityFunction erosion,DensityFunction temperature,DensityFunction humidity,DensityFunction regionalSelector,boolean smoothTransitions,boolean expandedCatalog,boolean calibratedCatalog,boolean spatialAuditCatalog,int elevationMode,boolean extremeCatalog,int hydrologyVersion){
        GeoMorphElevation19.validate(elevationMode);
        if(hydrologyVersion<0||hydrologyVersion>1||hydrologyVersion!=0&&!extremeCatalog)
            throw new IllegalArgumentException("hydrology requires versioned extreme catalog");
        this.hydrologyVersion=hydrologyVersion;
        if(extremeCatalog&&elevationMode==0)throw new IllegalArgumentException("regional extreme catalog requires versioned elevation");
        this.extremeCatalog=extremeCatalog;
        if(elevationMode!=0&&!spatialAuditCatalog)throw new IllegalArgumentException("elevation mapping requires spatial catalog");
        this.elevationMode=elevationMode;
        this.spatialAuditCatalog=spatialAuditCatalog;
        this.calibratedCatalog=calibratedCatalog;
        this.continent=continent;this.erosion=erosion;this.temperature=temperature;this.humidity=humidity;this.regionalSelector=regionalSelector;
        this.smoothTransitions=smoothTransitions;this.expandedCatalog=expandedCatalog;
    }
    public static final MapCodec<GeoMorphMetricDensity> MAP_CODEC=RecordCodecBuilder.<GeoMorphMetricDensity>mapCodec(i->i.group(
        DensityFunction.HOLDER_HELPER_CODEC.fieldOf("continent").forGetter(d->d.continent),
        DensityFunction.HOLDER_HELPER_CODEC.fieldOf("erosion").forGetter(d->d.erosion),
        DensityFunction.HOLDER_HELPER_CODEC.fieldOf("temperature").forGetter(d->d.temperature),
        DensityFunction.HOLDER_HELPER_CODEC.fieldOf("humidity").forGetter(d->d.humidity),
        DensityFunction.HOLDER_HELPER_CODEC.fieldOf("regional_selector").forGetter(d->d.regionalSelector),
        Codec.BOOL.optionalFieldOf("smooth_transitions",false).forGetter(d->d.smoothTransitions),
        Codec.BOOL.optionalFieldOf("expanded_catalog",false).forGetter(d->d.expandedCatalog),
        Codec.BOOL.optionalFieldOf("calibrated_catalog",false).forGetter(d->d.calibratedCatalog),
        Codec.BOOL.optionalFieldOf("spatial_audit_catalog",false).forGetter(d->d.spatialAuditCatalog),
        Codec.intRange(0,2).optionalFieldOf("elevation_mode",0).forGetter(d->d.elevationMode),
        Codec.BOOL.optionalFieldOf("extreme_catalog",false).forGetter(d->d.extremeCatalog),
        Codec.intRange(0,1).optionalFieldOf("hydrology_version",0).forGetter(d->d.hydrologyVersion)
    ).apply(i,GeoMorphMetricDensity::new));
    private static final KeyDispatchDataCodec<GeoMorphMetricDensity> DISPATCH=KeyDispatchDataCodec.of(MAP_CODEC);
    private DensityFunction.SinglePointContext point(int x,int z){
        return new DensityFunction.SinglePointContext(x,0,z);
    }
    /** Regional anchor selection only needs climate/proxy fields on land.
     * Ocean and coastal samples avoid evaluating irrelevant shifted noises. */
    private GeoMorphMetric.Context at(int x,int z){
        var c=point(x,z);
        double land=continent.compute(c);
        if(land<=0)return new GeoMorphMetric.Context(land,0,0,0,0);
        double erosionValue=erosion.compute(c);
        if(land<.13)return new GeoMorphMetric.Context(land,erosionValue,0,0,0);
        return new GeoMorphMetric.Context(land,erosionValue,temperature.compute(c),
                humidity.compute(c),regionalSelector.compute(c));
    }
    /** Full fingerprint deliberately samples every world-seeded field, even
     * when a selected fingerprint point happens to fall in ocean. */
    private GeoMorphMetric.Context fullAt(int x,int z){
        var c=point(x,z);
        return new GeoMorphMetric.Context(continent.compute(c),erosion.compute(c),
                temperature.compute(c),humidity.compute(c),regionalSelector.compute(c));
    }
    private GeoMorphMetric.Engine engine(){
        GeoMorphMetric.Engine current=engine.get();
        if(current!=null)return current;
        GeoMorphMetric.Engine created=new GeoMorphMetric.Engine(fingerprint(),this::at,smoothTransitions,expandedCatalog,calibratedCatalog,spatialAuditCatalog,elevationMode!=0);
        if(engine.compareAndSet(null,created))return created;
        return engine.get();
    }
    private GeoMorphExtreme21.Engine extreme(){
        var current=extreme.get();if(current!=null)return current;
        var created=new GeoMorphExtreme21.Engine(fingerprint());
        if(extreme.compareAndSet(null,created))return created;
        return extreme.get();
    }
    /** Density codecs do not expose RandomState directly. Fingerprint several
     * world-seeded climate/continental samples rather than one noise channel. */
    private long fingerprint(){
        long hash=0x6a09e667f3bcc909L;
        int[][] points={{1793,-2489},{-7301,1091},{45113,17003},{-33107,-59021},
                {8129,44017},{-91001,2203},{60013,-77009},{-17011,93001}};
        for(int[] point:points){
            GeoMorphMetric.Context c=fullAt(point[0],point[1]);
            hash=GeoMorphMetric.mix(hash^Double.doubleToLongBits(c.continent())
                    ^Long.rotateLeft(Double.doubleToLongBits(c.erosion()),7)
                    ^Long.rotateLeft(Double.doubleToLongBits(c.temperature()),17)
                    ^Long.rotateLeft(Double.doubleToLongBits(c.moisture()),29)
                    ^Long.rotateLeft(Double.doubleToLongBits(c.regionalSelector()),41)
                    ^(((long)point[0])<<32)^(point[1]&0xffffffffL));
        }
        return hash;
    }
    @Override public double compute(DensityFunction.FunctionContext ctx){
        if(!DensityPerfSampler.ENABLED)return computeUnprofiled(ctx);
        long started=DensityPerfSampler.begin(DensityPerfSampler.Stage.GEOMORPH_METRIC);
        try{return computeUnprofiled(ctx);}
        finally{DensityPerfSampler.finish(DensityPerfSampler.Stage.GEOMORPH_METRIC,started);}
    }
    private double computeUnprofiled(DensityFunction.FunctionContext ctx){
        int x=ctx.blockX(),z=ctx.blockZ();
        GeoMorphColumnMemo m=memo.get();
        boolean hit=m.lookup(x,z);
        if(DensityPerfSampler.ENABLED)DensityPerfSampler.horizontalMemoProbe(hit);
        if(hit)return m.value();
        double mapped=rawMapped(x,z);
        double value=(hydrologyVersion==0||mapped<=0?mapped:hydro().sample(x,z,mapped).terrain())/128.0;
        m.store(value);return value;
    }
    public boolean hydrologyEnabled(){return hydrologyVersion==1;}
    private GeoMorphHydrology29.Engine hydro(){
        var current=hydro.get();if(current!=null)return current;
        var created=new GeoMorphHydrology29.Engine(this::rawMapped);
        if(hydro.compareAndSet(null,created))return created;
        return hydro.get();
    }
    public long riverBand(int x,int z){
        if(!hydrologyEnabled())return 0;
        double original=rawMapped(x,z);
        if(original<=0)return 0;
        return hydro().sample(x,z,original).band(elevationMode==2?ExtendedVerticalMath.SEA_LEVEL:GeoMorphMetric.SEA_Y);
    }
    private double rawMapped(int x,int z){
        var point=point(x,z);
        double land=continent.compute(point);
        if(!Double.isFinite(land))throw new IllegalStateException("non-finite continental signal");
        double height;
        if(land<=0){
            height=GeoMorphMetric.SEA_Y+(elevationMode==0?118*GeoMorphMetric.clamp(land,-1,1):GeoMorphElevation19.rawOcean(land));
            if(extremeCatalog&&land<-.025)height=GeoMorphMetric.SEA_Y+extreme().ocean(x,z,height-GeoMorphMetric.SEA_Y,land);
        }else{
            double erosionValue=erosion.compute(point);
            GeoMorphMetric.Context context=land<.13
                    ?new GeoMorphMetric.Context(land,erosionValue,0,0,0)
                    :new GeoMorphMetric.Context(land,erosionValue,temperature.compute(point),
                            humidity.compute(point),regionalSelector.compute(point));
            height=engine().height(x,z,context);
            if(elevationMode!=0)height+=GeoMorphElevation19.highlandDatum(land,erosionValue);
            if(extremeCatalog&&land>.14)height=GeoMorphMetric.SEA_Y+extreme().land(x,z,height-GeoMorphMetric.SEA_Y,
                    land,erosionValue,context.temperature());
        }
        // The existing gradient is (63-y)/128; this signal is (height-63)/128.
        return GeoMorphElevation19.map(height-GeoMorphMetric.SEA_Y,elevationMode);
    }
    @Override public DensityFunction mapAll(DensityFunction.Visitor visitor){
        DensityFunction c=continent.mapAll(visitor),e=erosion.mapAll(visitor),
                t=temperature.mapAll(visitor),h=humidity.mapAll(visitor),s=regionalSelector.mapAll(visitor);
        // Reuse only when every mapped child is the identical object. Never
        // share a cache across changed seeds or mutable NoiseChunk wrappers.
        return visitor.apply(c==continent&&e==erosion&&t==temperature&&h==humidity&&s==regionalSelector
                ?this:new GeoMorphMetricDensity(c,e,t,h,s,smoothTransitions,expandedCatalog,calibratedCatalog,spatialAuditCatalog,elevationMode,extremeCatalog,hydrologyVersion));
    }
    @Override public double minValue(){return elevationMode==0?(GeoMorphMetric.MIN_Y-GeoMorphMetric.SEA_Y)/128.0:-GeoMorphElevation19.OCEAN_CAP/128.0;}
    @Override public double maxValue(){return elevationMode==0?(GeoMorphMetric.MAX_Y-GeoMorphMetric.SEA_Y)/128.0:GeoMorphElevation19.landCap(elevationMode)/128.0;}
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec(){return DISPATCH;}
}


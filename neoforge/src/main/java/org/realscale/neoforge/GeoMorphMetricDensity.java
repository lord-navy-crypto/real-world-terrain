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
    private static final boolean HYDRO_AUDIT=Boolean.getBoolean("realscale.hydrology.audit");
    private static final java.util.concurrent.atomic.AtomicInteger HYDRO_PLANS=new java.util.concurrent.atomic.AtomicInteger();
    private final AtomicReference<GeoMorphHydrology29.Engine> hydro=new AtomicReference<>();
    private final AtomicReference<GeoMorphHydrology30.Engine> hydro30=new AtomicReference<>();
    private final AtomicReference<GeoMorphHydrology31.Engine> hydro31=new AtomicReference<>();
    private final AtomicReference<GeoMorphHydrology32.Engine> hydro32=new AtomicReference<>();
    private final AtomicReference<GeoMorphExtreme21.Engine> extreme=new AtomicReference<>();
    private final AtomicReference<GeoMorphMetric.Engine> engine=new AtomicReference<>();
    private final AtomicReference<Long> megaSeed=new AtomicReference<>();
    private final AtomicReference<GeoMorphMegaCaves40.Engine> megaEngine=new AtomicReference<>();
    private final ThreadLocal<GeoMorphGeology37.Memo> geologyMemo=ThreadLocal.withInitial(GeoMorphGeology37.Memo::new);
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
        if(hydrologyVersion<0||hydrologyVersion>10||hydrologyVersion!=0&&!extremeCatalog)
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
        Codec.intRange(0,10).optionalFieldOf("hydrology_version",0).forGetter(d->d.hydrologyVersion)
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
        double value=mapped/128.0;
        long band=0;
        if(hydrologyVersion!=0&&mapped>0){
            var sample=hydroSample(x,z,mapped);
            value=sample.terrain()/128.0;
            band=sample.band(elevationMode==2?ExtendedVerticalMath.SEA_LEVEL:GeoMorphMetric.SEA_Y);
            if(HYDRO_AUDIT&&HYDRO_PLANS.get()<16){
                if(band!=0&&HYDRO_PLANS.getAndIncrement()<16)
                    System.err.println("REALSCALE_HYDRO_PLAN29 "+x+" "+(int)band+" "+z);
            }
        }
        if(hydrologyVersion>=6&&band==0&&Math.abs(mapped)<32&&Math.abs(continent.compute(point(x,z)))<.15)
            value+=hydroLake().coastalDeposit(x,z,mapped)/128.0;
        m.store(value,band);return value;
    }
    public boolean hydrologyEnabled(){return hydrologyVersion!=0;}
    private GeoMorphHydrology29.Engine hydro(){
        var current=hydro.get();if(current!=null)return current;
        var created=new GeoMorphHydrology29.Engine(this::rawMapped);
        if(hydro.compareAndSet(null,created))return created;
        return hydro.get();
    }
    private GeoMorphHydrology29.Sample hydroSample(int x,int z,double original){
        if(hydrologyVersion==1)return hydro().sample(x,z,original);
        if(hydrologyVersion>=4)return hydroLake().sample(x,z,original);
        if(hydrologyVersion==3){
            var v3=hydro31.get();
            if(v3==null){
                hydro31.compareAndSet(null,new GeoMorphHydrology31.Engine(this::rawMapped,this::hydroRunoff));
                v3=hydro31.get();
            }
            return v3.sample(x,z,original);
        }
        var current=hydro30.get();
        if(current==null){
            hydro30.compareAndSet(null,new GeoMorphHydrology30.Engine(this::rawMapped));
            current=hydro30.get();
        }
        return current.sample(x,z,original);
    }
    private GeoMorphHydrology32.Engine hydroLake(){
        var v4=hydro32.get();
        if(v4==null){
            hydro32.compareAndSet(null,new GeoMorphHydrology32.Engine(this::rawMapped,this::hydroRunoff,hydrologyVersion>=5,hydrologyVersion>=8,hydrologyVersion>=9,hydrologyVersion>=10));
            v4=hydro32.get();
        }
        return v4;
    }
    private int hydroRunoff(int x,int z){
        var p=point(x,z);
        return GeoMorphHydrology31.runoffUnits(humidity.compute(p),temperature.compute(p));
    }
    public long riverBand(int x,int z){
        if(!hydrologyEnabled())return 0;
        GeoMorphColumnMemo m=memo.get();
        if(!m.lookup(x,z))computeUnprofiled(point(x,z));
        return m.band();
    }
    /** CI-only: search seeded terrain, not the final blocks, for physically
     * testable channel centers. No generation order or production state changes. */
    public void auditTargets(int startX,int startZ){
        if(!HYDRO_AUDIT||!hydrologyEnabled())return;
        if(megaEnabled40()&&Boolean.getBoolean("realscale.mega.audit")){auditMega40(startX,startZ);if(detailEnabled41())auditDetail41(startX,startZ);}
        int[][] origins={{startX,startZ},{0,0},{-8192,8192},{8192,-8192},{-32768,0},{32768,0},
                {0,-32768},{0,32768},{-49152,2048},{-16384,65536},{65536,-65536},{-65536,-65536}};
        int found=0;
        for(int[] origin:origins){
            int bx=Math.floorDiv(origin[0],GeoMorphHydrology29.STEP)*GeoMorphHydrology29.STEP;
            int bz=Math.floorDiv(origin[1],GeoMorphHydrology29.STEP)*GeoMorphHydrology29.STEP;
            boolean done=false;
            for(int dz=-4;dz<=4&&!done;dz++)for(int dx=-4;dx<=4;dx++){
                int x=bx+dx*GeoMorphHydrology29.STEP,z=bz+dz*GeoMorphHydrology29.STEP;
                long band=riverBand(x,z);
                if(band!=0&&(int)band-(int)(band>>32)>=2){
                    System.err.println("REALSCALE_HYDRO_TARGET29 "+x+" "+((int)band-1)+" "+z);
                    found++;done=true;break;
                }
            }
            if(found>=3)break;
        }
        if(hydrologyVersion>=4){
            // Two separated submerged columns at one stage, using the same real
            // seeded terrain and exact aquifer band as runtime.
            int sea=elevationMode==2?ExtendedVerticalMath.SEA_LEVEL:GeoMorphMetric.SEA_Y;
            for(int k=0;k<Math.min(6,origins.length);k++){
                for(var points:hydroLake().auditLakes(origins[k][0],origins[k][1])){
                int[] first=null;int y=0,lx=0,lz=0;double firstDepth=0;
                for(int[] pt:points){
                    double h=rawMapped(pt[0],pt[1]);
                    var lake=hydroLake().lakeAt(pt[0],pt[1],h);
                    if(lake==null||lake.level-h<5)continue;
                    long band=hydroLake().sample(pt[0],pt[1],h).band(sea);
                    if(band==0||(int)band-1<(int)(band>>32))continue;
                    int top=(int)band-1;
                    if(first==null){first=pt;y=top;lx=lake.x;lz=lake.z;firstDepth=lake.level-h;}
                    else if(top==y&&lx==lake.x&&lz==lake.z&&Math.hypot(pt[0]-first[0],pt[1]-first[1])>=32){
                        System.err.println("REALSCALE_LAKE_DEPTH32 "+firstDepth+" "+(lake.level-h));
                        System.err.println("REALSCALE_LAKE_TARGET32 "+first[0]+" "+y+" "+first[1]);
                        System.err.println("REALSCALE_LAKE_TARGET32 "+pt[0]+" "+y+" "+pt[1]);
                        return;
                    }
                }
            }
            }
            System.err.println("REALSCALE_LAKE_TARGET32_NOT_FOUND");
        }

    }
    /** Seeded audit probes strongly interior cave voxels, away from walls.
     * A generated block check independently verifies those predictions. */
    private void auditMega40(int startX,int startZ){
        int sea=elevationMode==2?ExtendedVerticalMath.SEA_LEVEL:GeoMorphMetric.SEA_Y;
        int[][] origins={{startX,startZ},{-49152,2048},{24000,40600},{-32400,-63200},
                {30600,33000},{-80900,-80900},{48300,-24700},{8192,-8192},{-8192,8192}};
        int air=0,wet=0;
        for(var origin:origins){
            double[] c=GeoMorphMegaCaves40.center(megaSeed(),Math.floorDiv(origin[0],256),Math.floorDiv(origin[1],256));
            for(int dx:new int[]{0,24,-24,48,-48}){
                int x=(int)c[0]+dx,z=(int)c[1];
                var column=geologyColumn(x,z);
                if(column.mega()==null||column.surface()<sea+300)continue;
                if(air<2){
                    int y=(int)Math.round(column.surface()-c[2]);
                    if(column.mega().strength(y)>.65&&!column.mega().flooded(y)){
                        System.err.println("REALSCALE_MEGA40_AIR "+x+" "+y+" "+z);air++;
                    }
                }
                if(wet==0)for(int d=(int)c[2]+20;d<(int)c[2]+60;d+=4){
                    int y=(int)column.surface()-d;
                    if(column.mega().strength(y)>.32&&column.mega().flooded(y)){
                        System.err.println("REALSCALE_MEGA40_WATER "+x+" "+y+" "+z);wet++;break;
                    }
                }
                if(air>=2&&wet>=1)return;
            }
        }
        System.err.println("REALSCALE_MEGA40_AUDIT_INCOMPLETE air="+air+" water="+wet);
    }
    private void auditDetail41(int x,int z){
        int sea=elevationMode==2?ExtendedVerticalMath.SEA_LEVEL:GeoMorphMetric.SEA_Y;
        int[][] origins={{x,z},{-49152,2048},{24000,40600},{-32400,-63200},{30600,33000},{-80900,-80900},{48300,-24700}};
        for(var o:origins){
            double[] room=GeoMorphMegaCaves40.center(megaSeed(),Math.floorDiv(o[0],256),Math.floorDiv(o[1],256));
            for(int dz=-36;dz<=36;dz+=6)for(int dx=-36;dx<=36;dx+=6){
                int xx=(int)room[0]+dx,zz=(int)room[1]+dz;
                var c=geologyColumn(xx,zz);
                if(c.mega()==null||c.mega().detail()==null||c.surface()<sea+300)continue;
                for(int d=(int)(room[2]-room[4]*.85);d<(int)(room[2]+room[4]*.85);d+=4){
                    int y=(int)c.surface()-d;
                    if(c.mega().plainStrength41(y)>.45&&c.strength(y)<.08){
                        System.err.println("REALSCALE_MEGA41_ROCK "+xx+" "+y+" "+zz);return;
                    }
                }
            }
        }
        System.err.println("REALSCALE_MEGA41_ROCK_NOT_FOUND");
    }
    public boolean geologyEnabled(){return hydrologyVersion>=6;}
    public boolean rechargeEnabled38(){return hydrologyVersion>=7;}
    public boolean megaEnabled40(){return hydrologyVersion>=8;}
    public boolean detailEnabled41(){return hydrologyVersion>=9;}
    private long megaSeed(){
        Long seed=megaSeed.get();
        if(seed==null){megaSeed.compareAndSet(null,fingerprint());seed=megaSeed.get();}
        return seed;
    }
    public GeoMorphGeology37.Column geologyColumn(int x,int z){
        return geologyMemo.get().get(x,z,()->{
            int sea=elevationMode==2?ExtendedVerticalMath.SEA_LEVEL:GeoMorphMetric.SEA_Y;
            double surface=sea+128*computeUnprofiled(point(x,z));
            if(surface<=sea+40)return GeoMorphGeology37.column(x,z,surface,sea,new GeoMorphGeology37.Weights(0,0,0),0,0);
            long band=riverBand(x,z);
            var weights=engine().geology(x,z);
            var column=GeoMorphGeology37.column(x,z,surface,sea,weights,band,regionalSelector.compute(point(x,z)),rechargeEnabled38());
            if(!megaEnabled40())return column;
            var engine=megaEngine.get();
            if(engine==null){megaEngine.compareAndSet(null,new GeoMorphMegaCaves40.Engine(megaSeed(),(xx,zz)->sea+(int)Math.round(rawMapped(xx,zz)),sea,detailEnabled41(),hydrologyVersion>=10));engine=megaEngine.get();}
            var mega=engine.column(x,z,surface,sea,weights.karst(),weights.volcanic(),weights.fracture(),band);
            return new GeoMorphGeology37.Column(column.surface(),column.sea(),column.karst(),column.volcanic(),column.fracture(),
                    column.channel(),column.tube(),column.joint(),column.waterHead(),column.recharge(),mega);
        });
    }
    /** Fast seed-consistent estimate omits regional drainage; finalists always
     * use the exact generated terrain. */
    public double rawAltitude37(int x,int z){return rawMapped(x,z);}
    public double surface37(int x,int z){
        return (elevationMode==2?ExtendedVerticalMath.SEA_LEVEL:GeoMorphMetric.SEA_Y)+128*computeUnprofiled(point(x,z));
    }
    public boolean geologyMayFlood37(int x,int y,int z){
        int sea=elevationMode==2?ExtendedVerticalMath.SEA_LEVEL:GeoMorphMetric.SEA_Y;
        if(y<=sea+8)return false;
        double depth=surface37(x,z)-y;
        return depth>=0&&depth<=(megaEnabled40()?GeoMorphMegaCaves40.MAX_DEPTH:240)&&(depth>=32||detailEnabled41()&&GeoMorphCaveDetail41.springCandidate(x,z)||rechargeEnabled38()&&riverBand(x,z)!=0)&&geologyColumn(x,z).flooded(y);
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
            if(hydrologyVersion>=10)height+=GeoMorphTectonics42.relief(x,z,land,erosionValue,context.regionalSelector());
            else if(detailEnabled41())height+=GeoMorphTectonics41.relief(x,z,land,erosionValue,context.regionalSelector());
            else if(hydrologyVersion>=8)height+=GeoMorphTectonics40.relief(x,z,land,erosionValue,context.regionalSelector());
            if(extremeCatalog&&land>.14)height=GeoMorphMetric.SEA_Y+extreme().land(x,z,height-GeoMorphMetric.SEA_Y,
                    land,erosionValue,context.temperature());
        }
        if(hydrologyVersion>=6 && land<.25){
            // All coast modifiers taper at the inland limit; pre-map ocean
            // depths still obey the existing independent 111-block cap.
            double e=land>-.24?erosion.compute(point):0,t=land>-.24?temperature.compute(point):0,m=land>-.24?humidity.compute(point):0,r=regionalSelector.compute(point);
            height=GeoMorphMetric.SEA_Y+GeoMorphCoast37.relief(height-GeoMorphMetric.SEA_Y,land,e,t,m,r,x,z);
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


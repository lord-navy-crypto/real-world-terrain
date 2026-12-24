package org.realscale.neoforge;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** Experimental meter-native procedural morphology. Coefficients are authored
 * prototype values, NOT DEM fits. No legacy generator calls this class. */
public final class GeoMorphMetric {
    public static final int SEA_Y=63, MIN_Y=-64, MAX_Y=2031, CELL=4096;
    public static final int DENSITY_SAMPLE_SPACING_BLOCKS=4;
    /** Preserve the existing 24m micro-relief floor with six 4m cells. */
    public static final int MIN_RESOLVABLE_WAVELENGTH_SAMPLES=6;
    public static final double MIN_RESOLVABLE_WAVELENGTH_METERS=MIN_RESOLVABLE_WAVELENGTH_SAMPLES*DENSITY_SAMPLE_SPACING_BLOCKS;
    public static final int MAX_ACTIVE=3, CACHE_LIMIT=256;
    private static final int CACHE_WAYS=4;
    private static final GeoMorphProfile[] PROFILES=GeoMorphProfile.values();
    private static final GeoMorphProfile[][] EXPANDED=buildExpanded();
    private static GeoMorphProfile[][] buildExpanded(){
        GeoMorphProfile[][] groups=new GeoMorphProfile[12][];
        for(int g=0;g<12;g++)groups[g]=new GeoMorphProfile[(g==0||g==2||g==6||g==10)?9:8];
        for(var p:PROFILES)groups[p.group][p.variant]=p;
        return groups;
    }
    private static final ThreadLocal<GeoMorphCellularSiteMemo> CELLULAR_SITE_MEMO=
            ThreadLocal.withInitial(GeoMorphCellularSiteMemo::new);

    private static final double TAU=2*Math.PI;
    private static final double MAX_OCEAN_DEPTH_METERS=118.0;
    private static final double MAX_CONTINENTAL_RISE_METERS=110.0;
    private static final double MAX_EROSIONAL_UPLIFT_METERS=330.0;
    private static final double MIN_ANCHOR_AMPLITUDE_MULTIPLIER=0.8;
    private static final double MAX_ANCHOR_AMPLITUDE_MULTIPLIER=1.2;
    private static final double MIN_MICRO_AMPLITUDE_MULTIPLIER=0.8;
    private static final double MAX_MICRO_AMPLITUDE_MULTIPLIER=1.0;
    static {
        if(minimumPossibleHeightMeters()<MIN_Y||maximumPossibleHeightMeters()>MAX_Y)
            throw new ExceptionInInitializerError("GeoMorph profile envelope exceeds dimension height");
    }

    static double resolveMicroWavelengthMeters(double candidateMeters,double jitter){
        if(!Double.isFinite(candidateMeters)||candidateMeters<=0||!Double.isFinite(jitter)||jitter<=0)
            throw new IllegalArgumentException("invalid micro-relief wavelength");
        return Math.max(candidateMeters*jitter,MIN_RESOLVABLE_WAVELENGTH_METERS);
    }
    static double minimumPossibleHeightMeters(){return SEA_Y-MAX_OCEAN_DEPTH_METERS;}
    static double maximumPossibleHeightMeters(){
        double maxAmplitude=0,maxMicroAmplitude=0;
        for(GeoMorphProfile profile:PROFILES){
            maxAmplitude=Math.max(maxAmplitude,profile.amplitude);
            maxMicroAmplitude=Math.max(maxMicroAmplitude,profile.microAmplitude);
        }
        return SEA_Y+MAX_CONTINENTAL_RISE_METERS+MAX_EROSIONAL_UPLIFT_METERS
                +2.0*maxAmplitude*MAX_ANCHOR_AMPLITUDE_MULTIPLIER
                +maxMicroAmplitude*MAX_MICRO_AMPLITUDE_MULTIPLIER;
    }
    @FunctionalInterface public interface Environment { Context at(int x,int z); }
    /** Seeded regional proxies. They are not a measured climate or geology map. */
    public record Context(double continent,double erosion,double temperature,double moisture,double regionalSelector) {
        public Context {
            if(!Double.isFinite(continent)||!Double.isFinite(erosion)||!Double.isFinite(temperature)||!Double.isFinite(moisture)||!Double.isFinite(regionalSelector))
                throw new IllegalArgumentException("non-finite environmental input");
        }
    }
    record Anchor(GeoMorphProfile profile,double axisCos,double axisSin,double amplitudeMeters,double wavelengthMeters,double microAmplitudeMeters,double microWavelengthMeters,boolean needsChannel,boolean needsSecondOctave,boolean needsRadial,boolean needsCellularRadial,long seed) {}
    private record CachedAnchor(int x,int z,Anchor anchor) {}
    public static final class Engine {
        private final long seed;
        private final Environment environment;
        private final boolean smoothTransitions,expandedCatalog,calibratedCatalog,spatialAuditCatalog;
        private final boolean adaptiveAdjacency;
        private final ThreadLocal<GeoMorphSmoothTransition.Cell> smoothCell=
                ThreadLocal.withInitial(GeoMorphSmoothTransition.Cell::new);
        // Fixed-size four-way set-associative cache. Atomic slots remove the global
        // synchronized LRU bottleneck; collisions only trigger recomputation.
        private final AtomicReferenceArray<CachedAnchor> anchors;
        private final int cacheBucketMask;
        private final AtomicInteger occupied=new AtomicInteger();
        // The shared four-way cache handles cross-thread reuse; this tiny exact
        // memo avoids repeated atomic probes for neighboring samples on one worker.
        private final ThreadLocal<GeoMorphAnchorMemo> localAnchors=
                ThreadLocal.withInitial(GeoMorphAnchorMemo::new);
        private final ThreadLocal<GeoMorphTriangleMemo> trianglePlans=
                ThreadLocal.withInitial(GeoMorphTriangleMemo::new);
        public Engine(long seed,Environment environment) {
            this(seed,environment,false);
        }
        public Engine(long seed,Environment environment,boolean smoothTransitions) {
            this(seed,environment,smoothTransitions,false);
        }
        public Engine(long seed,Environment environment,boolean smoothTransitions,boolean expandedCatalog) {
            this(seed,environment,smoothTransitions,expandedCatalog,false);
        }
        public Engine(long seed,Environment environment,boolean smoothTransitions,boolean expandedCatalog,boolean calibratedCatalog) {
            this(seed,environment,smoothTransitions,expandedCatalog,calibratedCatalog,false);
        }
        public Engine(long seed,Environment environment,boolean smoothTransitions,boolean expandedCatalog,boolean calibratedCatalog,boolean spatialAuditCatalog) {
            this(seed,environment,smoothTransitions,expandedCatalog,calibratedCatalog,spatialAuditCatalog,false);
        }
        public Engine(long seed,Environment environment,boolean smoothTransitions,boolean expandedCatalog,boolean calibratedCatalog,boolean spatialAuditCatalog,boolean adaptiveAdjacency) {
            if(adaptiveAdjacency&&!spatialAuditCatalog)throw new IllegalArgumentException("adaptive adjacency requires spatial catalog");
            this.adaptiveAdjacency=adaptiveAdjacency;
            if(spatialAuditCatalog&&(!calibratedCatalog||!smoothTransitions||!expandedCatalog))
                throw new IllegalArgumentException("spatial audit requires smooth calibrated expanded catalog");
            this.spatialAuditCatalog=spatialAuditCatalog;
            if(calibratedCatalog&&!expandedCatalog)throw new IllegalArgumentException("calibration requires expanded catalog");
            this.calibratedCatalog=calibratedCatalog;
            this.seed=seed;this.environment=java.util.Objects.requireNonNull(environment);
            this.smoothTransitions=smoothTransitions;this.expandedCatalog=expandedCatalog;
            int slots=RealScalePerformanceProfile.cacheSlots("geomorph_anchor",CACHE_LIMIT);
            this.anchors=new AtomicReferenceArray<>(slots);
            this.cacheBucketMask=(slots/CACHE_WAYS)-1;
        }
        public int cachedAnchors(){return occupied.get();}
        int anchorCacheCapacity(){return anchors.length();}
        Anchor anchor(int ax,int az) {
            GeoMorphAnchorMemo local=localAnchors.get();
            Anchor localHit=local.get(ax,az);
            if(localHit!=null){
                if(DensityPerfSampler.ENABLED)DensityPerfSampler.geomorphAnchorCacheProbe(true);
                return localHit;
            }
            long h=mix(seed ^ mix(ax*0x9e3779b97f4a7c15L) ^ mix(az*0xc2b2ae3d27d4eb4fL));
            long regionHash=mix(((long)ax<<32)^(az&0xffffffffL));
            int bucket=(int)(regionHash&cacheBucketMask)*CACHE_WAYS;
            int victim=(int)(mix(h+29)&(CACHE_WAYS-1));
            Anchor candidate=null;
            CachedAnchor replacement=null;
            for(;;) {
                int empty=-1;
                for(int way=0;way<CACHE_WAYS;way++){
                    int slot=bucket+way;
                    CachedAnchor old=anchors.get(slot);
                    if(old!=null&&old.x()==ax&&old.z()==az){
                        if(DensityPerfSampler.ENABLED)DensityPerfSampler.geomorphAnchorCacheProbe(true);
                        local.put(ax,az,old.anchor());
                        return old.anchor();
                    }
                    if(old==null&&empty<0)empty=slot;
                }
                if(candidate==null){
                    Context c=environment.at(Math.multiplyExact(ax,CELL),Math.multiplyExact(az,CELL));
                    int group=group(c,h);
                    int variant=(int)Long.remainderUnsigned(mix(h+13),expandedCatalog?EXPANDED[group].length:6);
                    GeoMorphProfile profile=expandedCatalog?EXPANDED[group][variant]:PROFILES[group*6+variant];
                    double angle=TAU*unit(mix(h+1));
                    double amplitude=(spatialAuditCatalog?GeoMorphCalibration100V2.amplitude(profile):calibratedCatalog?GeoMorphCalibration100.amplitude(profile):profile.amplitude)*(MIN_ANCHOR_AMPLITUDE_MULTIPLIER
                            +(MAX_ANCHOR_AMPLITUDE_MULTIPLIER-MIN_ANCHOR_AMPLITUDE_MULTIPLIER)*unit(mix(h+2)));
                    double wavelength=(spatialAuditCatalog?GeoMorphCalibration100V2.wavelength(profile):calibratedCatalog?GeoMorphCalibration100.wavelength(profile):profile.wavelength)*(.8+.4*unit(mix(h+3)));
                    if(spatialAuditCatalog)wavelength=GeoMorphResolutionPolicy.macroWavelength(profile,wavelength);
                    candidate=new Anchor(profile,Math.cos(angle),Math.sin(angle),amplitude,wavelength,
                            (spatialAuditCatalog?GeoMorphCalibration100V2.microAmplitude(profile):profile.microAmplitude)*(MIN_MICRO_AMPLITUDE_MULTIPLIER
                                    +(MAX_MICRO_AMPLITUDE_MULTIPLIER-MIN_MICRO_AMPLITUDE_MULTIPLIER)*unit(mix(h+4))),
                            resolveMicroWavelengthMeters(spatialAuditCatalog?GeoMorphCalibration100V2.microWavelength(profile):profile.microWavelength,.9+.2*unit(mix(h+5))),
                            usesChannel(group,variant),usesSecondOctave(group,variant),
                            usesRadial(group,variant),usesCellularRadial(group,variant),h);
                    replacement=new CachedAnchor(ax,az,candidate);
                }
                int slot=empty>=0?empty:bucket+victim;
                CachedAnchor old=anchors.get(slot);
                if(old!=null&&old.x()==ax&&old.z()==az){
                    if(DensityPerfSampler.ENABLED)DensityPerfSampler.geomorphAnchorCacheProbe(true);
                    local.put(ax,az,old.anchor());
                    return old.anchor();
                }
                if(anchors.compareAndSet(slot,old,replacement)){
                    if(old==null)occupied.incrementAndGet();
                    if(DensityPerfSampler.ENABLED)DensityPerfSampler.geomorphAnchorCacheProbe(false);
                    local.put(ax,az,candidate);
                    return candidate;
                }
            }
        }
        /** Three shared triangle vertices; on shared edges the third weight
         * is exactly zero. shared-edge weights and their first derivatives agree; seam tests are included. */
        /** Sample the one-meter heightfield using this engine's regional context. */
        public double heightAt(int x,int z){return height(x,z,environment.at(x,z));}
        public double offset(int x,int z) {
            int ix=Math.floorDiv(x,CELL),iz=Math.floorDiv(z,CELL);
            double u=Math.floorMod(x,CELL)/(double)CELL,v=Math.floorMod(z,CELL)/(double)CELL;
            if(smoothTransitions)return smoothCell.get().sample(this,ix,iz,u,v,x,z,adaptiveAdjacency);
            boolean upper=u+v>1;
            GeoMorphTriangleMemo memo=trianglePlans.get();
            GeoMorphTriangleMemo.Plan plan=memo.get(ix,iz,upper);
            if(DensityPerfSampler.ENABLED)DensityPerfSampler.geomorphTrianglePlanProbe(plan!=null);
            if(plan==null){
                plan=upper
                        ?new GeoMorphTriangleMemo.Plan(ix+1,iz+1,ix,iz+1,ix+1,iz)
                        :new GeoMorphTriangleMemo.Plan(ix,iz,ix+1,iz,ix,iz+1);
                memo.put(ix,iz,upper,plan);
            }
            if(!upper)return blend(x,z,plan,1-u-v,u,v);
            return blend(x,z,plan,u+v-1,1-u,1-v);
        }
        private double blend(int x,int z,GeoMorphTriangleMemo.Plan plan,double wa,double wb,double wc){
            double a=smooth(wa),b=smooth(wb),c=smooth(wc);
            Anchor aa=a>0?plan.a(this):null,bb=b>0?plan.b(this):null,cc=c>0?plan.c(this):null;
            // Penalize geologically implausible pairings. The support of each
            // vertex depends only on the other vertices' weights, so a zero
            // third weight cannot change a shared-edge result.
            double ea=a>0?a*GeoMorphTransitionRules.support(aa.profile().group,
                    bb==null?-1:bb.profile().group,b,cc==null?-1:cc.profile().group,c):0;
            double eb=b>0?b*GeoMorphTransitionRules.support(bb.profile().group,
                    aa==null?-1:aa.profile().group,a,cc==null?-1:cc.profile().group,c):0;
            double ec=c>0?c*GeoMorphTransitionRules.support(cc.profile().group,
                    aa==null?-1:aa.profile().group,a,bb==null?-1:bb.profile().group,b):0;
            double sum=ea+eb+ec,result=0;
            if(ea>0)result+=ea*shape(aa,x,z);
            if(eb>0)result+=eb*shape(bb,x,z);
            if(ec>0)result+=ec*shape(cc,x,z);
            return sum>0?result/sum:0;
        }
        GeoMorphGeology37.Weights geology(int x,int z){
            int ix=Math.floorDiv(x,CELL),iz=Math.floorDiv(z,CELL);
            double u=GeoMorphCoast37.ease(Math.floorMod(x,CELL)/(double)CELL);
            double v=GeoMorphCoast37.ease(Math.floorMod(z,CELL)/(double)CELL);
            double karst=0,volcanic=0,fracture=0;
            for(int dz=0;dz<2;dz++)for(int dx=0;dx<2;dx++){
                double w=(dx==0?1-u:u)*(dz==0?1-v:v);
                if(w==0)continue;
                int group=anchor(ix+dx,iz+dz).profile().group;
                if(group==7)karst+=w;
                if(group==6)volcanic+=w;
                if(group==0||group==1||group==4)fracture+=w;
            }
            return new GeoMorphGeology37.Weights(karst,volcanic,fracture);
        }
        public double height(int x,int z,Context c) {
            java.util.Objects.requireNonNull(c,"context");
            double continental=clamp(c.continent,-1,1),erosion=clamp(c.erosion,-1,1);
            // Meter datum is sea level. Land base is an environmental lowland
            // reference; ocean depth remains in meters. No vertical scaling.
            double base=SEA_Y+(continental<0?MAX_OCEAN_DEPTH_METERS*continental:
                    (smoothTransitions?GeoMorphSmoothTransition.coastalRise(continental):MAX_CONTINENTAL_RISE_METERS*continental)
                    +MAX_EROSIONAL_UPLIFT_METERS*(smoothTransitions?GeoMorphSmoothTransition.ease(continental):smooth(continental))*smooth((erosion+1)/2));
            // Ocean columns have no land morphology. Return before touching
            // the regional cache or evaluating any profile/noise kernels.
            if(continental<=0)return base;
            // Macro shape returns [0, 2*anchorAmplitude] meters plus bounded micro-relief.
            // The worst-case anchor amplitude includes the 1.2 multiplier: 648m.
            // Conservative maximum surface: 503 + 2*648 + 8 = 1807m.
            double height=base+(smoothTransitions?GeoMorphSmoothTransition.ease(continental/.32):smooth(continental/.32))*offset(x,z);
            if(!Double.isFinite(height)||height<MIN_Y||height>MAX_Y)
                throw new IllegalStateException("metric height outside world budget: "+height);
            return height;
        }
    }
    private static int group(Context c,long h) {
        double regional=clamp(c.regionalSelector,-1,1),t=clamp(c.temperature,-1,1),m=clamp(c.moisture,-1,1),r=clamp(c.erosion,-1,1);
        double pick=unit(h);
        if(clamp(c.continent,-1,1)<.13)return pick<.65?10:11;
        if(t<-.45)return r>.15?4:(pick<.75?5:11);
        if(regional>.62)return 6;
        if(regional<-.52&&m>-.25)return 7;
        if(m<-.48)return pick<.58?8:9;
        if(r>.45)return pick<.68?0:1;
        if(r>.02)return pick<.55?2:1;
        if(m>.5&&pick<.28)return 11;
        return pick<.75?3:2;
    }
    static boolean usesChannel(int group,int variant){
        if(variant>=6)return switch(group){
            case 2 -> variant==6||variant==7||variant==8;
            case 3 -> variant==6||variant==7;
            case 4 -> variant==7;
            case 7 -> variant==7;
            case 9 -> variant==6;
            case 10 -> variant==7;
            default -> false;
        };
        return switch(group){
            case 1 -> variant==1||variant==2;
            case 2 -> true;
            case 3 -> variant==0||variant==1||variant==3||variant==5;
            case 4 -> variant==0||variant==1||variant==4;
            case 5 -> variant==2;
            case 7 -> variant==4;
            case 9 -> variant==0||variant==5;
            case 10 -> variant>=2;
            case 11 -> variant==1||variant==3;
            default -> false;
        };
    }
    static boolean usesSecondOctave(int group,int variant){
        if(variant>=6)return switch(group){
            case 0 -> variant==8;
            case 1 -> variant==6;
            case 5 -> variant==7;
            case 6 -> variant==6||variant==8;
            case 8 -> variant==6||variant==7;
            case 10 -> variant==8;
            default -> false;
        };
        return switch(group){
            case 0 -> variant==0||variant==1||variant==4;
            case 1 -> variant==1||variant==4;
            case 2 -> variant==4||variant==5;
            case 3 -> variant==1;
            case 5 -> variant==4;
            case 6 -> variant==4;
            case 8 -> variant==3||variant==5;
            case 9 -> variant==1||variant==3;
            case 10 -> variant==1;
            default -> false;
        };
    }
    static boolean usesCellularRadial(int group,int variant){
        return usesRadial(group,variant)
                &&(variant>=6||group==6||group==7||group==9||group==11);
    }
    static boolean usesRadial(int group,int variant){
        if(variant>=6)return switch(group){
            case 0 -> variant==7||variant==8;
            case 1 -> variant==7;
            case 3 -> variant==6;
            case 4 -> variant==6;
            case 5 -> variant==6;
            case 6 -> variant==7||variant==8;
            case 7 -> variant==6||variant==7;
            case 9 -> variant==7;
            case 11 -> variant==6||variant==7;
            default -> false;
        };
        return switch(group){
            case 3 -> variant==2||variant==4;
            case 4 -> variant==2||variant==5;
            case 5 -> variant==0||variant==3;
            case 6 -> variant!=4;
            case 7 -> variant!=4&&variant!=5;
            case 9 -> variant==2||variant==4;
            case 11 -> variant==0||variant==2||variant==4||variant==5;
            default -> false;
        };
    }
    /** All returned heights are meters, wavelength uses horizontal meters.
     * Shared process primitives with 72 distinct authored configurations.
     * This is a first prototype, not a physical process simulator. */
    static double shape(Anchor a,double x,double z){
        GeoMorphProfile p=a.profile;
        double w=a.wavelengthMeters;
        double amp=a.amplitudeMeters;
        double cos=a.axisCos,sin=a.axisSin;
        double u=(x*cos+z*sin)/w, v=(-x*sin+z*cos)/w;
        double warp=.27*noise(a.seed,u*.33,v*.33);
        double q=u+warp,r=v+.23*noise(a.seed+3,u*.31,v*.31);
        double n=noise(a.seed+4,q,r);
        double n2=a.needsSecondOctave()?noise(a.seed+7,q*2.7,r*2.7):0.0;
        double ridge=1-Math.abs(n);
        // Fluvial/glacial/karst/arid/coastal families use nested noise
        // contours as a branching drainage proxy, not parallel sine grooves.
        boolean needsChannel=a.needsChannel();
        double channel=needsChannel?drainageChannel(a.seed,q,r):0.0;
        boolean needsRadial=a.needsRadial();
        double radial=0.0,mound=0.0;
        if(needsRadial){
            radial=a.needsCellularRadial()
                    ?cellularRadius(a.seed+19,q,r)
                    :unitCellRadius(q,r);
            mound=Math.max(0,1-radial);
        }
        double f=switch(p.group){
            case 0 -> switch(p.variant){
                case 0 -> .7*square(ridge)+.18*n2;
                case 1 -> .65*Math.tanh(4*n)+.2*n2;
                case 2 -> pow4(ridge);
                case 3 -> .45*n+.24*noise(a.seed,q*.4,r*.4);
                case 4 -> .58*n+.18*n2;
                case 6 -> .78*pow4(1-Math.abs(Math.sin(TAU*(q+.14*n))))+.12*n;
                case 7 -> .95*Math.pow(mound,.65)-.18*pow4(ridge);
                case 8 -> .7*Math.max(0,1-radial)*(.75+.25*n2)-.25*n;
                default -> .6*Math.tanh(3*Math.sin(TAU*q))+.2*n;
            };
            case 1 -> switch(p.variant){
                case 0 -> .65+.24*n;
                case 1 -> .55-.7*square(channel)+.18*n2;
                case 2 -> .48*n-.30*(1-channel);
                case 3 -> -.65*Math.exp(-8*q*q)+.21*n;
                case 4 -> -.65*ridge+.17*n2;
                case 6 -> .75*smooth((n+.15)*6)-.2+.12*n2;
                case 7 -> .8*square(mound)+.1*n;
                default -> .7*smooth((n+.15)*4)-.25;
            };
            case 2 -> switch(p.variant){
                case 0 -> -(1-channel)*.9;
                case 1 -> -pow4(1-channel);
                case 2 -> -pow12(1-channel);
                case 3 -> -.55*Math.floor(channel*5)/5+.16*n;
                case 4 -> -.8*pow5(1-channel)+.18*Math.tanh(5*n2);
                case 6 -> -.7*pow5(1-channel)-.2*pow4(1-Math.abs(n));
                case 7 -> -.82*pow7(1-channel)+.13*Math.sin(TAU*(q+.4*n));
                case 8 -> -.63*pow4(1-channel)+.27*smooth((n+.1)*9);
                default -> -.65*pow3(1-channel)+.2*n2;
            };
            case 3 -> switch(p.variant){
                case 0 -> .2*n-.3*pow6(1-channel);
                case 1 -> .25*n2-.45*pow4(1-channel);
                case 2 -> .72*mound*(.8+.2*n);
                case 3 -> .2*n-.35*pow3(1-channel);
                case 4 -> -.8*Math.exp(-square((radial-.55)*12));
                case 6 -> .72*Math.max(0,1-radial)*(.6+.4*Math.cos(TAU*q*3))-.22*pow5(1-channel);
                case 7 -> .33*Math.sin(TAU*(q+.4*n))*square(channel)-.35*pow6(1-channel);
                default -> .45*Math.exp(-square((channel-.35)*10))-.22*n;
            };
            case 4 -> switch(p.variant){
                case 0 -> -Math.exp(-pow4(channel/.45));
                case 1 -> -Math.exp(-pow4(channel/.35));
                case 2 -> -.8*Math.pow(mound,.6)+.1*n;
                case 3 -> pow5(ridge);
                case 4 -> -.7*Math.exp(-pow4(channel/.3))+.2*n;
                case 6 -> .78*mound*(.65+.35*Math.tanh(4*q))-.16*ridge;
                case 7 -> -.78*Math.exp(-pow4(channel/.32))+.22*pow4(ridge);
                default -> -.7*Math.pow(mound,1.5);
            };
            case 5 -> switch(p.variant){
                case 0 -> .75*Math.exp(-square((radial-.6)*8));
                case 1 -> .7*pow3(ridge)*(.55+.45*Math.cos(TAU*r));
                case 2 -> .75*pow10(1-channel);
                case 3 -> -.8*square(mound);
                case 4 -> .35*n+.16*n2;
                case 6 -> .82*Math.exp(-square((radial-.82)*9))-.2*mound;
                case 7 -> .38*n+.25*n2;
                default -> .4*Math.floor((n+1)*5)/5-.25;
            };
            case 6 -> switch(p.variant){
                case 0 -> Math.pow(mound,1.6);
                case 1 -> Math.pow(mound,2.8);
                case 2 -> .7*Math.exp(-square((radial-.48)*7))-.22*mound;
                case 3 -> Math.pow(mound,3.5)-.24*pow12(mound);
                case 4 -> .55*smooth((n+.3)*3)+.16*n2;
                case 6 -> .72*smooth((n+.1)*7)*(.72+.28*Math.cos(TAU*r))+.14*n2;
                case 7 -> .65*Math.exp(-square((radial-.72)*13))-.85*square(mound);
                case 8 -> .92*Math.pow(mound,.95)+.07*n2;
                default -> pow7(mound);
            };
            case 7 -> switch(p.variant){
                case 0 -> Math.pow(mound,.48);
                case 1 -> Math.pow(mound,1.15)+.12*n;
                case 2 -> -Math.pow(mound,1.6);
                case 3 -> -.8*Math.pow(mound,.7);
                case 4 -> -.9*pow5(1-channel);
                case 6 -> -.85*Math.pow(mound,1.2)+.25*pow4(ridge);
                case 7 -> -.72*square(mound)*(.65+.35*Math.cos(TAU*q))-.18*pow5(1-channel);
                default -> .38*n+.35*pow6(ridge);
            };
            case 8 -> switch(p.variant){
                case 0 -> dune(q+.1*n);
                case 1 -> dune(q+.24*Math.cos(TAU*r))*square(.5+.5*Math.cos(TAU*r));
                case 2 -> (dune(q)+dune(r)+dune(q+r))/3;
                case 3 -> dune(q+.15*n2);
                case 4 -> dune(q-.21*Math.cos(TAU*r))*(.6+.4*n);
                case 6 -> .16*dune(q+.2*n)+.22*n2;
                case 7 -> .7*dune(q+.15*n)+.16*dune(q*4+.3*n2);
                default -> .7*pow4(ridge)+.18*n2;
            };
            case 9 -> switch(p.variant){
                case 0 -> .68*ridge-.3*pow4(1-channel);
                case 1 -> .4*n+.15*n2;
                case 2 -> .15*n-.35*mound;
                case 3 -> .35*n2;
                case 4 -> square(mound);
                case 6 -> .40*n-.25*pow4(1-channel)+.24*smooth((n+.25)*3);
                case 7 -> .58*pow4(ridge)-.32*pow4(mound);
                default -> -.75*pow6(1-channel);
            };
            case 10 -> switch(p.variant){
                case 0 -> .65*Math.tanh(5*n);
                case 1 -> .24*n+.12*n2;
                case 2 -> .7*pow4(1-channel);
                case 3 -> .12*n-.25*pow4(1-channel);
                case 4 -> -.6*pow3(1-channel);
                case 6 -> .58*smooth((n+.3)*8)+.17*smooth((n-.2)*8)-.3;
                case 7 -> .68*Math.exp(-square((channel-.28)*10))*(.6+.4*n)-.35*pow6(1-channel);
                case 8 -> .63*smooth((n+.18)*8)-.24+.12*n2;
                default -> .22*n-.35*pow5(1-channel);
            };
            case 11 -> switch(p.variant){
                case 0 -> .2*n-.25*mound;
                case 1 -> .15*n-.18*pow3(1-channel);
                case 2 -> -.8*Math.pow(mound,.75);
                case 3 -> .5*pow7(1-channel)+.2*pow7(1-Math.abs(Math.sin(TAU*r)));
                case 4 -> Math.pow(mound,2.5);
                case 6 -> .65*Math.exp(-square((radial-.73)*10))-.35*mound;
                case 7 -> .42*pow3(ridge)-.32*square(mound);
                default -> -.6*Math.pow(mound,1.1);
            };
            default -> throw new AssertionError();
        };
        // Shift the normalized shape into [0,2] before applying its meter
        // amplitude. This defines a low-point datum without clipping or
        // compressing vertical relief.
        double micro=noise(a.seed+17,x/a.microWavelengthMeters,z/a.microWavelengthMeters);
        return amp*(clamp(f,-1,1)+1.0)+a.microAmplitudeMeters*micro;
    }
    /** Bounded unit-cell radial coordinate; components are each in [-0.5,0.5]. */
    private static double unitCellRadius(double q,double r){
        double dx=q-Math.floor(q)-.5,dz=r-Math.floor(r)-.5;
        return 2.0*Math.sqrt(dx*dx+dz*dz);
    }
    /** Jittered 3x3 cellular distance for volcanic cones, karst towers,
     * desert residual hills and periglacial mounds. Nearest-site search keeps
     * the field continuous across cell boundaries without regular cone grids. */
    static double cellularRadius(long seed,double x,double z){
        long ix=(long)Math.floor(x),iz=(long)Math.floor(z);
        double nearest=Double.POSITIVE_INFINITY;
        GeoMorphCellularSiteMemo memo=CELLULAR_SITE_MEMO.get();
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
            long cx=ix+dx,cz=iz+dz;
            boolean hit=memo.load(seed,cx,cz);
            if(DensityPerfSampler.ENABLED)DensityPerfSampler.geomorphCellularSiteProbe(hit);
            double ox=x-memo.siteX(),oz=z-memo.siteZ();
            double distance=ox*ox+oz*oz;
            if(distance<nearest)nearest=distance;
        }
        return Math.sqrt(nearest)*1.7;
    }
    /** Multi-scale warped contour field. Low absolute values form connected,
     * branching valley corridors; it is a visual proxy, not a routed watershed. */
    static double drainageChannel(long seed,double q,double r){
        double broad=Math.abs(noise(seed+8,q*.31,r*.31));
        double branch=Math.abs(noise(seed+9,q*.83,r*.83));
        return clamp(Math.min(.72*broad+.18*branch,.52*branch+.12),0,1);
    }
    private static double square(double x){return x*x;}
    private static double pow3(double x){return x*x*x;}
    private static double pow4(double x){double x2=x*x;return x2*x2;}
    private static double pow5(double x){double x2=x*x;return x2*x2*x;}
    private static double pow6(double x){double x2=x*x;return x2*x2*x2;}
    private static double pow7(double x){double x2=x*x;return x2*x2*x2*x;}
    private static double pow10(double x){double x2=x*x;double x4=x2*x2;return x4*x4*x2;}
    private static double pow12(double x){double x2=x*x;double x4=x2*x2;double x8=x4*x4;return x8*x4;}
    private static double dune(double q){return (Math.sin(TAU*q)+.25*Math.sin(2*TAU*q+.5))/1.25;}
    static double smooth(double t){t=clamp(t,0,1);return t*t*(3-2*t);}
    static double clamp(double x,double lo,double hi){return Math.max(lo,Math.min(hi,x));}
    static long mix(long z){z=(z^(z>>>30))*0xbf58476d1ce4e5b9L;z=(z^(z>>>27))*0x94d049bb133111ebL;return z^(z>>>31);}
    static double unit(long h){return (h>>>11)*0x1.0p-53;}
    /** Exact C2 interpolation with bounded per-worker lattice corner reuse. */
    static double noise(long seed,double x,double z){
        return GeoMorphLatticeMemo22.local().sample(seed,x,z,false);
    }
}

package org.realscale.neoforge;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** Experimental meter-native procedural morphology. Coefficients are authored
 * prototype values, NOT DEM fits. No legacy generator calls this class. */
public final class GeoMorphMetric {
    public static final int SEA_Y=63, MIN_Y=-64, MAX_Y=2031, CELL=4096;
    public static final int MAX_ACTIVE=3, CACHE_LIMIT=256;
    public enum Profile {
        FOLD_MOUNTAINS(0,0,180,1800),
        FAULT_BLOCK_MOUNTAINS(0,1,300,2200),
        SHARP_ALPINE_RIDGES(0,2,400,1200),
        ROUNDED_OLD_MOUNTAINS(0,3,180,2000),
        DISSECTED_HILLS(0,4,70,850),
        CUESTA_RIDGES(0,5,120,1200),
        HIGH_PLATEAU(1,0,180,3000),
        DISSECTED_PLATEAU(1,1,190,2400),
        LOESS_PLATEAU(1,2,100,850),
        RIFT_BASIN(1,3,160,2500),
        INTERMONTANE_BASIN(1,4,90,2200),
        MESA_BUTTE(1,5,110,650),
        V_VALLEY(2,0,90,450),
        INCISED_CANYON(2,1,180,700),
        SLOT_CANYON(2,2,35,95),
        RIVER_TERRACES(2,3,45,600),
        WATERFALL_GORGE(2,4,110,500),
        MEANDER_BEDROCK(2,5,90,950),
        MEANDER_FLOODPLAIN(3,0,8,850),
        BRAIDED_RIVER(3,1,7,340),
        ALLUVIAL_FAN(3,2,45,950),
        INLAND_DELTA(3,3,10,1200),
        OXBOW_LAKES(3,4,5,450),
        LEVEE_BACKSWAMP(3,5,4,200),
        U_VALLEY(4,0,160,900),
        FJORD(4,1,300,1800),
        CIRQUE(4,2,150,550),
        ARETE_HORN(4,3,330,1400),
        HANGING_VALLEY(4,4,130,600),
        GLACIAL_TROUGH_LAKE(4,5,55,850),
        MORAINE_RIDGES(5,0,35,350),
        DRUMLIN_FIELD(5,1,30,220),
        ESKER(5,2,16,180),
        KETTLE_LAKES(5,3,12,170),
        OUTWASH_PLAIN(5,4,10,700),
        KAME_TERRACE(5,5,28,450),
        SHIELD_VOLCANO(6,0,310,1700),
        STRATOVOLCANO(6,1,540,1000),
        CALDERA(6,2,220,1050),
        CINDER_CONES(6,3,95,280),
        LAVA_PLATEAU(6,4,85,2000),
        VOLCANIC_NECK(6,5,160,220),
        TOWER_KARST(7,0,120,190),
        CONE_KARST(7,1,100,160),
        DOLINE_FIELD(7,2,35,130),
        POLJE(7,3,45,700),
        KARST_GORGE(7,4,95,400),
        PAVEMENT_KARST(7,5,12,110),
        LINEAR_DUNES(8,0,30,220),
        BARCHAN_DUNES(8,1,22,160),
        STAR_DUNES(8,2,65,420),
        TRANSVERSE_DUNES(8,3,24,100),
        PARABOLIC_DUNES(8,4,30,250),
        YARDANG_FIELD(8,5,17,100),
        BADLANDS(9,0,70,190),
        PEDIMENT(9,1,25,1300),
        PLAYA(9,2,5,1000),
        DESERT_PAVEMENT(9,3,6,160),
        INSELBERG(9,4,240,550),
        WADI(9,5,35,450),
        SEA_CLIFFS(10,0,60,300),
        SANDY_BEACH(10,1,8,200),
        BARRIER_ISLAND(10,2,12,380),
        TIDAL_FLAT(10,3,3,450),
        ESTUARY(10,4,20,1000),
        RIVER_DELTA(10,5,12,600),
        PEAT_BOG(11,0,3,600),
        FEN(11,1,4,450),
        THERMOKARST_LAKES(11,2,12,200),
        PATTERNED_GROUND(11,3,2,20),
        PINGO(11,4,35,130),
        COASTAL_LAGOON(11,5,8,450);
        final int group, variant;
        final double amplitude, wavelength;
        Profile(int group,int variant,double amplitude,double wavelength) {
            this.group=group;this.variant=variant;this.amplitude=amplitude;this.wavelength=wavelength;
        }
        public String id(){return name().toLowerCase(java.util.Locale.ROOT);}
    }
    private static final Profile[] PROFILES=Profile.values();
    private static final double TAU=2*Math.PI;
    @FunctionalInterface public interface Environment { Context at(int x,int z); }
    /** Seeded regional proxies. They are not a measured climate or geology map. */
    public record Context(double continent,double erosion,double temperature,double moisture,double geologyProxy) {
        public Context {
            if(!Double.isFinite(continent)||!Double.isFinite(erosion)||!Double.isFinite(temperature)||!Double.isFinite(moisture)||!Double.isFinite(geologyProxy))
                throw new IllegalArgumentException("non-finite environmental input");
        }
    }
    record Anchor(Profile profile,double angle,double amplitudeScale,double wavelengthScale,long seed) {}
    private record CachedAnchor(int x,int z,Anchor anchor) {}
    public static final class Engine {
        private final long seed;
        private final Environment environment;
        // Fixed-size direct-mapped cache. Atomic slots remove the global
        // synchronized LRU bottleneck; collisions only trigger recomputation.
        private final AtomicReferenceArray<CachedAnchor> anchors=new AtomicReferenceArray<>(CACHE_LIMIT);
        private final AtomicInteger occupied=new AtomicInteger();
        public Engine(long seed,Environment environment) {
            this.seed=seed;this.environment=java.util.Objects.requireNonNull(environment);
        }
        public int cachedAnchors(){return occupied.get();}
        private Anchor anchor(int ax,int az) {
            long h=mix(seed ^ mix(ax*0x9e3779b97f4a7c15L) ^ mix(az*0xc2b2ae3d27d4eb4fL));
            int slot=(int)(mix(((long)ax<<32)^(az&0xffffffffL))&(CACHE_LIMIT-1));
            for(;;) {
                CachedAnchor old=anchors.get(slot);
                if(old!=null && old.x()==ax && old.z()==az)return old.anchor();
                Context c=environment.at(Math.multiplyExact(ax,CELL),Math.multiplyExact(az,CELL));
                int group=group(c,h),variant=(int)Long.remainderUnsigned(mix(h+13),6);
                Anchor value=new Anchor(PROFILES[group*6+variant],TAU*unit(mix(h+1)),
                        .8+.4*unit(mix(h+2)),.8+.4*unit(mix(h+3)),h);
                CachedAnchor replacement=new CachedAnchor(ax,az,value);
                if(anchors.compareAndSet(slot,old,replacement)) {
                    if(old==null)occupied.incrementAndGet();
                    return value;
                }
            }
        }
        /** Three shared triangle vertices; on shared edges the third weight
         * is exactly zero. shared-edge weights and their first derivatives agree; seam tests are included. */
        public double offset(int x,int z) {
            int ix=Math.floorDiv(x,CELL),iz=Math.floorDiv(z,CELL);
            double u=Math.floorMod(x,CELL)/(double)CELL,v=Math.floorMod(z,CELL)/(double)CELL;
            if(u+v<=1) return blend(x,z,ix,iz,1-u-v,ix+1,iz,u,ix,iz+1,v);
            return blend(x,z,ix+1,iz+1,u+v-1,ix,iz+1,1-u,ix+1,iz,1-v);
        }
        private double blend(int x,int z,int ax,int az,double wa,int bx,int bz,double wb,int cx,int cz,double wc){
            double a=smooth(wa),b=smooth(wb),c=smooth(wc),sum=a+b+c;
            double result=0;
            if(a>0)result+=a*shape(anchor(ax,az),x,z);
            if(b>0)result+=b*shape(anchor(bx,bz),x,z);
            if(c>0)result+=c*shape(anchor(cx,cz),x,z);
            return result/sum;
        }
        public double height(int x,int z,Context c) {
            double continental=clamp(c.continent,-1,1),erosion=clamp(c.erosion,-1,1);
            // Meter datum is sea level. Land base is an environmental lowland
            // reference; ocean depth remains in meters. No vertical scaling.
            double base=SEA_Y+(continental<0?118*continental:110*continental+
                    330*smooth(continental)*smooth((erosion+1)/2));
            // Shape kernels return [0, 2*amplitude] meters. The authored
            // amplitude envelope <=540m and <=1.2 variation stays in Y bounds.
            double height=base+smooth(continental/.32)*offset(x,z);
            if(!Double.isFinite(height)||height<MIN_Y||height>MAX_Y)
                throw new IllegalStateException("metric height outside world budget: "+height);
            return height;
        }
    }
    private static int group(Context c,long h) {
        double g=clamp(c.geologyProxy,-1,1),t=clamp(c.temperature,-1,1),m=clamp(c.moisture,-1,1),r=clamp(c.erosion,-1,1);
        double pick=unit(h);
        if(clamp(c.continent,-1,1)<.13)return pick<.65?10:11;
        if(t<-.45)return r>.15?4:(pick<.75?5:11);
        if(g>.62)return 6;
        if(g<-.52&&m>-.25)return 7;
        if(m<-.48)return pick<.58?8:9;
        if(r>.45)return pick<.68?0:1;
        if(r>.02)return pick<.55?2:1;
        if(m>.5&&pick<.28)return 11;
        return pick<.75?3:2;
    }
    /** All returned heights are meters, wavelength uses horizontal meters.
     * Shared process primitives with 72 distinct authored configurations.
     * This is a first prototype, not a physical process simulator. */
    static double shape(Anchor a,double x,double z){
        Profile p=a.profile;
        double w=p.wavelength*a.wavelengthScale;
        double amp=p.amplitude*a.amplitudeScale;
        double cos=Math.cos(a.angle),sin=Math.sin(a.angle);
        double u=(x*cos+z*sin)/w, v=(-x*sin+z*cos)/w;
        double warp=.27*noise(a.seed,u*.33,v*.33);
        double q=u+warp,r=v+.23*noise(a.seed+3,u*.31,v*.31);
        double n=noise(a.seed+4,q,r),n2=noise(a.seed+7,q*2.7,r*2.7);
        double ridge=1-Math.abs(n),channel=Math.abs(Math.sin(TAU*(q+.22*noise(a.seed+8,r*.37,q*.12))));
        double radial=Math.hypot(q-Math.floor(q)-.5,r-Math.floor(r)-.5)*2;
        double mound=Math.max(0,1-radial);
        double f=switch(p.group){
            case 0 -> switch(p.variant){
                case 0 -> .7*Math.pow(ridge,2)+.18*n2;
                case 1 -> .65*Math.tanh(4*n)+.2*n2;
                case 2 -> Math.pow(ridge,4);
                case 3 -> .45*n+.24*noise(a.seed,q*.4,r*.4);
                case 4 -> .58*n+.18*n2;
                default -> .6*Math.tanh(3*Math.sin(TAU*q))+.2*n;
            };
            case 1 -> switch(p.variant){
                case 0 -> .65+.24*n;
                case 1 -> .55-.7*Math.pow(channel,2)+.18*n2;
                case 2 -> .48*n-.30*(1-channel);
                case 3 -> -.65*Math.exp(-8*q*q)+.21*n;
                case 4 -> -.65*ridge+.17*n2;
                default -> .7*smooth((n+.15)*4)-.25;
            };
            case 2 -> switch(p.variant){
                case 0 -> -(1-channel)*.9;
                case 1 -> -Math.pow(1-channel,4);
                case 2 -> -Math.pow(1-channel,12);
                case 3 -> -.55*Math.floor(channel*5)/5+.16*n;
                case 4 -> -.8*Math.pow(1-channel,5)+.18*Math.tanh(5*n2);
                default -> -.65*Math.pow(1-channel,3)+.2*n2;
            };
            case 3 -> switch(p.variant){
                case 0 -> .2*n-.3*Math.pow(1-channel,6);
                case 1 -> .25*n2-.45*Math.pow(1-channel,4);
                case 2 -> .72*mound*(.8+.2*n);
                case 3 -> .2*n-.35*Math.pow(1-channel,3);
                case 4 -> -.8*Math.exp(-Math.pow((radial-.55)*12,2));
                default -> .45*Math.exp(-Math.pow((channel-.35)*10,2))-.22*n;
            };
            case 4 -> switch(p.variant){
                case 0 -> -Math.exp(-Math.pow(channel/.45,4));
                case 1 -> -Math.exp(-Math.pow(channel/.35,4));
                case 2 -> -.8*Math.pow(mound,.6)+.1*n;
                case 3 -> Math.pow(ridge,5);
                case 4 -> -.7*Math.exp(-Math.pow(channel/.3,4))+.2*n;
                default -> -.7*Math.pow(mound,1.5);
            };
            case 5 -> switch(p.variant){
                case 0 -> .75*Math.exp(-Math.pow((radial-.6)*8,2));
                case 1 -> .7*Math.pow(ridge,3)*(.55+.45*Math.cos(TAU*r));
                case 2 -> .75*Math.pow(1-channel,10);
                case 3 -> -.8*Math.pow(mound,2);
                case 4 -> .35*n+.16*n2;
                default -> .4*Math.floor((n+1)*5)/5-.25;
            };
            case 6 -> switch(p.variant){
                case 0 -> Math.pow(mound,1.6);
                case 1 -> Math.pow(mound,2.8);
                case 2 -> .7*Math.exp(-Math.pow((radial-.48)*7,2))-.22*mound;
                case 3 -> Math.pow(mound,3.5)-.24*Math.pow(mound,12);
                case 4 -> .55*smooth((n+.3)*3)+.16*n2;
                default -> Math.pow(mound,7);
            };
            case 7 -> switch(p.variant){
                case 0 -> Math.pow(mound,.48);
                case 1 -> Math.pow(mound,1.15)+.12*n;
                case 2 -> -Math.pow(mound,1.6);
                case 3 -> -.8*Math.pow(mound,.7);
                case 4 -> -.9*Math.pow(1-channel,5);
                default -> .38*n+.35*Math.pow(ridge,6);
            };
            case 8 -> switch(p.variant){
                case 0 -> dune(q+.1*n);
                case 1 -> dune(q+.24*Math.cos(TAU*r))*Math.pow(.5+.5*Math.cos(TAU*r),2);
                case 2 -> (dune(q)+dune(r)+dune(q+r))/3;
                case 3 -> dune(q+.15*n2);
                case 4 -> dune(q-.21*Math.cos(TAU*r))*(.6+.4*n);
                default -> .7*Math.pow(ridge,4)+.18*n2;
            };
            case 9 -> switch(p.variant){
                case 0 -> .68*ridge-.3*Math.pow(1-channel,4);
                case 1 -> .4*n+.15*n2;
                case 2 -> .15*n-.35*mound;
                case 3 -> .35*n2;
                case 4 -> Math.pow(mound,2);
                default -> -.75*Math.pow(1-channel,6);
            };
            case 10 -> switch(p.variant){
                case 0 -> .65*Math.tanh(5*n);
                case 1 -> .24*n+.12*n2;
                case 2 -> .7*Math.pow(1-channel,4);
                case 3 -> .12*n-.25*Math.pow(1-channel,4);
                case 4 -> -.6*Math.pow(1-channel,3);
                default -> .22*n-.35*Math.pow(1-channel,5);
            };
            case 11 -> switch(p.variant){
                case 0 -> .2*n-.25*mound;
                case 1 -> .15*n-.18*Math.pow(1-channel,3);
                case 2 -> -.8*Math.pow(mound,.75);
                case 3 -> .5*Math.pow(1-channel,7)+.2*Math.pow(1-Math.abs(Math.sin(TAU*r)),7);
                case 4 -> Math.pow(mound,2.5);
                default -> -.6*Math.pow(mound,1.1);
            };
            default -> throw new AssertionError();
        };
        // Shift the normalized shape into [0,1] before applying its meter
        // amplitude. This defines a low-point datum without clipping or
        // compressing vertical relief.
        return amp*(clamp(f,-1,1)+1.0);
    }
    private static double dune(double q){return (Math.sin(TAU*q)+.25*Math.sin(2*TAU*q+.5))/1.25;}
    static double smooth(double t){t=clamp(t,0,1);return t*t*(3-2*t);}
    static double clamp(double x,double lo,double hi){return Math.max(lo,Math.min(hi,x));}
    static long mix(long z){z=(z^(z>>>30))*0xbf58476d1ce4e5b9L;z=(z^(z>>>27))*0x94d049bb133111ebL;return z^(z>>>31);}
    static double unit(long h){return (h>>>11)*0x1.0p-53;}
    static double noise(long seed,double x,double z){
        long i=(long)Math.floor(x),j=(long)Math.floor(z);
        double u=smooth(x-i),v=smooth(z-j);
        double a=value(seed,i,j),b=value(seed,i+1,j),c=value(seed,i,j+1),d=value(seed,i+1,j+1);
        return (a+(b-a)*u)*(1-v)+(c+(d-c)*u)*v;
    }
    private static double value(long seed,long x,long z){return 2*unit(mix(seed^mix(x*0x9e3779b97f4a7c15L)^mix(z*0xc2b2ae3d27d4eb4fL)))-1;}
}

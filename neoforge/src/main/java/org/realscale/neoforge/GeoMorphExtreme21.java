package org.realscale.neoforge;

import java.util.Locale;

/** 20 independent regional processes on top of the frozen 100-model local catalog.
 * Provisional meter-native authored controls, not fitted geologic simulations. */
public final class GeoMorphExtreme21 {
    public enum Profile {
        MEGACANYON(false,2400,1800,18000),
        DENDRITIC_CANYON_NETWORK(false,1900,1350,12000),
        MEGAFLOOD_COULEE(false,850,380,8000),
        CATARACT_AMPHITHEATER(false,900,550,5500),
        MASSIF_ROCK_FACE(false,2900,2300,9000),
        GREAT_ESCARPMENT(false,2450,1900,22000),
        FAULT_GRABEN(false,1700,550,16000),
        TRIANGULAR_FAULT_FACETS(false,1850,1300,6500),
        TEPUI_MASSIF(false,2300,1700,8500),
        GLACIAL_OVERDEEPENING(false,2100,1500,12000),
        ICEFIELD_DIVIDE(false,3300,1700,23000),
        LANDSLIDE_COMPLEX(false,1650,1000,7000),
        VOLCANIC_SECTOR_COLLAPSE(false,3000,2200,13000),
        VOLCANIC_FISSURE_ZONE(false,1000,500,15000),
        SUBMARINE_CANYON(true,0,3000,9000),
        SEAMOUNT(true,0,2600,12000),
        GUYOT(true,0,3500,15000),
        MID_OCEAN_RIDGE(true,0,2400,30000),
        OCEANIC_TRENCH(true,0,6200,26000),
        ABYSSAL_HILLS(true,0,650,5000);
        public final boolean marine;
        public final double datum,relief,wavelength;
        Profile(boolean marine,double datum,double relief,double wavelength){
            this.marine=marine;this.datum=datum;this.relief=relief;this.wavelength=wavelength;
        }
        public String id(){return name().toLowerCase(Locale.ROOT);}
    }
    public static final int LOCAL_COUNT=100, REGIONAL_COUNT=20, TOTAL_COUNT=120;
    public static final int LAND_CELL=16384, OCEAN_CELL=32768;
    private static final Profile[] PROFILES=Profile.values();
    private GeoMorphExtreme21(){}
    static double ease(double x){return GeoMorphSmoothTransition.ease(x);}
    static double clamp(double x,double a,double b){return Math.max(a,Math.min(b,x));}
    static double sq(double x){return x*x;}
    static double mix(double a,double b,double t){return a+(b-a)*t;}
    static double union(double a,double b){return a+b-a*b;}
    // Quintic lattice interpolation (zero first/second derivative at lattice edges).
    static double field(long seed,double x,double z){
        return GeoMorphLatticeMemo22.local().sample(seed,x,z,true);
    }
    private static double incision(double distance,double floorWidth,double wallWidth){
        return 1-ease((Math.abs(distance)-floorWidth)/wallWidth);
    }
    private static double dome(double r,double inner,double outer){return 1-ease((r-inner)/(outer-inner));}
    record Anchor(Profile profile,long seed,double cos,double sin,double strength,double x,double z){}
    static Anchor anchor(long world,int ix,int iz,boolean marine){
        long h=GeoMorphMetric.mix(world^GeoMorphMetric.mix((long)ix*0x94d049bb133111ebL)^GeoMorphMetric.mix((long)iz*0x9e3779b97f4a7c15L)^(marine?0xf43b41235b56ef9aL:0x843a21dc4ef90ba1L));
        int n=marine?6:14,index=(int)Long.remainderUnsigned(h,n)+(marine?14:0);
        double roll=GeoMorphMetric.unit(GeoMorphMetric.mix(h+1)),angle=2*Math.PI*GeoMorphMetric.unit(GeoMorphMetric.mix(h+2));
        // Inactive terrestrial anchors preserve the older landforms. Marine
        // anchors also leave occasional abyssal/shelf baseline regions.
        double strength=roll<(marine?.80:.42)?1:0;
        int cell=marine?OCEAN_CELL:LAND_CELL;
        return new Anchor(PROFILES[index],h,Math.cos(angle),Math.sin(angle),strength,(double)ix*cell,(double)iz*cell);
    }
    /** Signed raw geomorphology: a plateau datum minus incision, or a
     * positive/negative bathymetric relief relative to the regional ocean. */
    static double shape(Profile p,long seed,double u,double v,double base){
        double w=p.wavelength;
        double q=u/w,r=v/w;
        // Abyssal hills need neither warped channels nor radial distances.
        boolean abyss=p==Profile.ABYSSAL_HILLS;
        boolean needsBroad=!p.marine||abyss;
        double broad=needsBroad?field(seed,q*.55,r*.55):0;
        double fine=p.marine?0:field(seed+13,q*7,r*7);
        double warped=abyss?q:q+.20*field(seed+1,q*.8,r*.8);
        double along=abyss?r:r+.11*field(seed+2,q,r);
        boolean needsChannel=switch(p){
            case MEGACANYON,DENDRITIC_CANYON_NETWORK,MEGAFLOOD_COULEE,FAULT_GRABEN,
                GLACIAL_OVERDEEPENING,ICEFIELD_DIVIDE,VOLCANIC_FISSURE_ZONE,
                SUBMARINE_CANYON,MID_OCEAN_RIDGE,OCEANIC_TRENCH -> true;
            default -> false;
        };
        double channel=needsChannel?Math.sin(Math.PI*(warped+.15*Math.sin(along*3))):0;
        double cross=switch(p){
            case DENDRITIC_CANYON_NETWORK,TRIANGULAR_FAULT_FACETS,ICEFIELD_DIVIDE -> Math.sin(Math.PI*(along+.42*warped+.10*broad));
            default -> 0;
        };
        double rad=switch(p){
            case CATARACT_AMPHITHEATER,MASSIF_ROCK_FACE,TEPUI_MASSIF,LANDSLIDE_COMPLEX,
                 VOLCANIC_SECTOR_COLLAPSE,SEAMOUNT,GUYOT -> Math.hypot(warped,along);
            default -> 0;
        };
        double small=35*fine;
        if(p.marine){
            // Preserve land/ocean sign; absolute depths are mapped later with
            // the established independent 111-block ocean compression.
            double depth=Math.max(0,-base),delta=switch(p){
                case SUBMARINE_CANYON -> -p.relief*incision(channel,.025,.29);
                case SEAMOUNT -> p.relief*dome(rad,.03,.72);
                case GUYOT -> p.relief*dome(rad,.22,.63);
                case MID_OCEAN_RIDGE -> p.relief*(incision(channel,.05,.47)-.28*incision(channel,.005,.07));
                case OCEANIC_TRENCH -> -p.relief*incision(channel,.015,.24);
                case ABYSSAL_HILLS -> p.relief*(.65*broad+.35*field(seed+19,q*2.5,r*2.5));
                default -> throw new AssertionError(p);
            };
            // Soft multiplicative limit of positive uplift: retain submerged summit.
            return delta>=0?-depth/(1+delta/Math.max(1,depth)):-depth+delta;
        }
        double h=switch(p){
            case MEGACANYON -> p.datum-p.relief*incision(channel,.055,.29)+120*broad;
            case DENDRITIC_CANYON_NETWORK -> p.datum-p.relief*union(incision(channel,.025,.26),.73*incision(cross,.018,.20))+90*broad;
            case MEGAFLOOD_COULEE -> p.datum-p.relief*incision(channel,.14,.16)+65*broad;
            case CATARACT_AMPHITHEATER -> p.datum-p.relief*dome(rad,.20,.31)+100*broad;
            case MASSIF_ROCK_FACE -> 330+p.relief*dome(rad,.24,.43)+180*broad;
            case GREAT_ESCARPMENT -> 300+p.relief*ease((Math.sin(Math.PI*warped)+.16)/.21)+140*broad;
            case FAULT_GRABEN -> p.datum-p.relief*incision(channel,.20,.15)+100*broad;
            case TRIANGULAR_FAULT_FACETS -> 250+p.relief*ease((Math.sin(Math.PI*warped)+.1)/.48)*(.48+.52*ease((cross+1)/2))+80*broad;
            case TEPUI_MASSIF -> 330+p.relief*dome(rad,.28,.40)+90*broad;
            case GLACIAL_OVERDEEPENING -> p.datum-p.relief*incision(channel,.16,.42)*dome(Math.abs(along),.30,.85)+100*broad;
            case ICEFIELD_DIVIDE -> p.datum-p.relief*union(incision(channel,.025,.24),.7*incision(cross,.015,.21))+180*broad;
            case LANDSLIDE_COMPLEX -> p.datum-p.relief*dome(rad,.18,.36)*ease((along+.20)/.32)+250*dome(Math.hypot(warped,along-.37),.10,.55)+110*fine;
            case VOLCANIC_SECTOR_COLLAPSE -> 450+p.relief*dome(rad,.02,.85)*(1-.80*incision(warped,.09,.38)*ease((along+.03)/.35))+100*broad;
            case VOLCANIC_FISSURE_ZONE -> 450+p.relief*(.70*incision(channel,.055,.31)-.18*incision(channel,.008,.047)) +80*broad;
            default -> throw new AssertionError(p);
        };
        // Raw valley floor never undercuts sea here. The bounds above give
        // positive minima; keep local detail without multiplying mountain datum.
        return Math.max(1,h+small+.08*Math.max(0,base));
    }
    static double target(Anchor a,double x,double z,double base){
        double dx=x-a.x,dz=z-a.z;
        return shape(a.profile,a.seed,dx*a.cos+dz*a.sin,-dx*a.sin+dz*a.cos,base);
    }
    static double gate(Profile p,double continental,double erosion,double temperature){
        if(p.marine)return ease((-continental-.025)/.27);
        double inland=ease((continental-.14)/.28);
        // Ice-related relief is favored in cold regions; non-glacial shapes
        // remain independent of the biome registry.
        if(p==Profile.GLACIAL_OVERDEEPENING||p==Profile.ICEFIELD_DIVIDE)
            return inland*ease((.25-temperature)/.65);
        return inland*(.8+.2*ease((erosion+1)/2));
    }
    /** Region plans are thread-confined, allocation only on cell changes. */
    public static final class Engine {
        private final long seed;
        private final ThreadLocal<Plan> land=ThreadLocal.withInitial(Plan::new),ocean=ThreadLocal.withInitial(Plan::new);
        public Engine(long seed){this.seed=seed;}
        private static final class Plan{
            int ix,iz;boolean valid;
            final Anchor[] a=new Anchor[4];
            final double[] weights=new double[4];
            final double[] mismatch=new double[16];
            final int[] active=new int[4];
            int count;
            void reset(long seed,int ix,int iz,boolean marine){
                valid=true;this.ix=ix;this.iz=iz;count=0;
                for(int i=0;i<4;i++){
                    a[i]=anchor(seed,ix+(i&1),iz+(i>>>1),marine);
                    if(a[i].strength!=0)active[count++]=i;
                }
                for(int i=0;i<4;i++)for(int j=0;j<4;j++)
                    mismatch[i*4+j]=1-GeoMorphAdjacency21.score(a[i].profile,a[j].profile);
            }
        }
        public double land(double x,double z,double base,double continental,double erosion,double temperature){
            if(continental<=.14)return base;
            return sample(x,z,base,continental,erosion,temperature,false);
        }
        public double ocean(double x,double z,double base,double continental){
            if(continental>=-.025)return base;
            return sample(x,z,base,continental,0,0,true);
        }
        private double sample(double x,double z,double base,double c,double erosion,double temperature,boolean marine){
            int size=marine?OCEAN_CELL:LAND_CELL,ix=(int)Math.floor(x/size),iz=(int)Math.floor(z/size);
            Plan plan=(marine?ocean:land).get();
            if(!plan.valid||plan.ix!=ix||plan.iz!=iz)plan.reset(seed,ix,iz,marine);
            if(plan.count==0)return base+0.0;
            double u=ease(x/size-ix),v=ease(z/size-iz),delta=0;
            for(int k=0;k<plan.count;k++){
                int i=plan.active[k];Anchor a=plan.a[i];
                plan.weights[i]=a.strength*((i&1)==0?1-u:u)*((i>>>1)==0?1-v:v)*gate(a.profile,c,erosion,temperature);
            }
            for(int k=0;k<plan.count;k++){
                int i=plan.active[k];double weight=plan.weights[i];if(weight==0)continue;
                Anchor a=plan.a[i];double mismatch=0;
                for(int l=0;l<plan.count;l++){
                    int j=plan.active[l];
                    if(j!=i&&plan.weights[j]>0)mismatch+=plan.weights[j]*plan.mismatch[i*4+j];
                }
                weight*=1-.25*mismatch;
                delta+=weight*(target(a,x,z,base)-base);
            }
            return base+delta;
        }
    }
}

package org.realscale.neoforge;

/** Regional lithology proxies using blended actual GeoMorph anchor groups.
 * A bounded cave field and perched water head, not a groundwater solver.
 * Both density and aquifer evaluate the same analytic passage geometry. */
public final class GeoMorphGeology37 {
    private GeoMorphGeology37(){}
    public record Weights(double karst,double volcanic,double fracture){}
    public record Column(double surface,int sea,double karst,double volcanic,double fracture,
                         double channel,double tube,double joint,double waterHead,double recharge,GeoMorphMegaCaves40.Column mega){
        public Column(double surface,int sea,double karst,double volcanic,double fracture,double channel,double tube,double joint,double waterHead,double recharge){
            this(surface,sea,karst,volcanic,fracture,channel,tube,joint,waterHead,recharge,null);
        }
        public Column(double surface,int sea,double karst,double volcanic,double fracture,double channel,double tube,double joint,double waterHead){
            this(surface,sea,karst,volcanic,fracture,channel,tube,joint,waterHead,0);
        }
        boolean eligible(int y){double depth=surface-y;return depth>=32&&depth<=240&&y>sea+8;}
        public double strength(int y){
            double depth=surface-y;
            double shaft=y>sea+8?GeoMorphGroundwater38.shaft(depth,recharge):0;
            double giant=mega==null?0:mega.strength(y);
            if(!eligible(y))return Math.max(shaft,giant);
            double k=(channel*channel+sq((depth-72)/13.0));
            double v=(tube*tube+sq((depth-49)/7.0));
            double f=(joint*joint+sq((depth-116)/64.0));
            return Math.max(giant,Math.max(shaft,Math.max(positive(1-k)*karst,Math.max(positive(1-v)*volcanic,positive(1-f)*fracture))));
        }
        public boolean flooded(int y){
            if(mega!=null&&mega.flooded(y))return true;
            if(y<=sea+8||y>=waterHead)return false;
            if(GeoMorphGroundwater38.shaft(surface-y,recharge)>.12)return true;
            return eligible(y)&&karst>.35&&positive(1-channel*channel-sq((surface-y-72)/13.0))*karst>.12;
        }
    }
    static double sq(double x){return x*x;}
    static double positive(double v){return Math.max(0,v);}
    public static Column column(int x,int z,double surface,int sea,Weights weights,long band,double regional){
        return column(x,z,surface,sea,weights,band,regional,false);
    }
    public static Column column(int x,int z,double surface,int sea,Weights weights,long band,double regional,boolean connect){
        double altitude=surface-sea;
        double mountain=GeoMorphCoast37.ease((altitude-300)/700);
        double k=weights.karst(),v=weights.volcanic(),f=weights.fracture()*mountain;
        double phase=regional*2.3;
        double rx= x+19*Math.sin(z/43.0+phase),rz=z+22*Math.sin(x/73.0-phase);
        // Interconnected sinuous carbonate conduits versus aligned lava tubes.
        double a=Math.abs(Math.sin(rx/47.0+phase))/.16,b=Math.abs(Math.sin(rz/53.0-phase))/.16;
        double channel=Math.min(a,b),cross=Math.max(a,b);
        double tube=Math.abs(Math.sin((rx+.37*rz)/91.0+phase))/.11;
        double joint=Math.abs(Math.sin((x-.83*z)/27.0+phase))/.10;
        double head=band==0?surface-73:Math.min(surface-49,(int)band-45);
        double recharge=connect?GeoMorphGroundwater38.recharge(k,channel,cross,band,surface,sea):0;
        return new Column(surface,sea,k,v,f,channel,tube,joint,
                GeoMorphGroundwater38.waterHead(head,surface,band,recharge),recharge);
    }
    static double carve(java.util.Optional<net.minecraft.world.level.levelgen.DensityFunction> input,
                        net.minecraft.world.level.levelgen.DensityFunction.FunctionContext ctx,double original){
        // Do not request geological metadata for air, surface roof or deep strata.
        if(input.isEmpty()||original<=0||original>3.0)return 0;
        var f=GeoMorphPreliminaryDensity.unwrap(input.get());
        if(!(f instanceof GeoMorphMetricDensity metric)||!metric.geologyEnabled())return 0;
        if(original>1.875&&!metric.megaEnabled40())return 0;
        // Preserve the old 32-block roof except at an explicit V7 recharge
        // point under modeled standing/flowing surface water.
        if(original<.25&&(!metric.rechargeEnabled38()||metric.riverBand(ctx.blockX(),ctx.blockZ())==0)){
            if(!metric.detailEnabled41()||!GeoMorphCaveDetail41.springCandidate(ctx.blockX(),ctx.blockZ()))return 0;
            var c=metric.geologyColumn(ctx.blockX(),ctx.blockZ());
            if(c.mega()==null||c.mega().detail()==null||c.mega().detail().spring()<=.12)return 0;
        }
        double strength=metric.geologyColumn(ctx.blockX(),ctx.blockZ()).strength(ctx.blockY());
        return strength>.12?-2.4*strength:0;
    }
    /** Exact, thread-confined bounded cache. Hits reuse terrain/water/geology
     * for every vertical voxel; collisions cause recalculation only. */
    static final class Memo {
        private final int N=RealScalePerformanceProfile.cacheSlots("geomorph_geology_column",256);
        private final long[] keys=new long[N];
        private final Column[] values=new Column[N];
        Column get(int x,int z,java.util.function.Supplier<Column> loader){
            long key=((long)x<<32)|(z&0xffffffffL);
            int i=(x*0x9e3779b9^Integer.rotateLeft(z*0x85ebca6b,13))&(N-1);
            if(values[i]==null||keys[i]!=key){values[i]=loader.get();keys[i]=key;}
            return values[i];
        }
    }
}

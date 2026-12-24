package org.realscale.neoforge;

/** Seeded chamber-and-gallery network, evaluated in local surface-depth space.
 * Artistic scale; bounded static hydrogeology rather than a time-dependent solver.
 * Adjacent cells use identical canonical endpoints, regardless of generation order. */
public final class GeoMorphMegaCaves40 {
    public static final int STEP=256, MAX_DEPTH=384;
    private GeoMorphMegaCaves40(){}
    private record Room(double x,double z,double depth,double radius,double vertical,int style){}
    private static long mix(long v){v=(v^(v>>>30))*0xbf58476d1ce4e5b9L;v=(v^(v>>>27))*0x94d049bb133111ebL;return v^(v>>>31);}
    private static double unit(long v){return (mix(v)>>>11)*0x1.0p-53;}
    static double ease(double x){x=Math.max(0,Math.min(1,x));return x*x*x*(x*(6*x-15)+10);}
    private static Room room(int gx,int gz,long seed){
        long h=mix(seed^((long)gx*0x9e3779b97f4a7c15L)^((long)gz*0x632be59bd9b4e019L));
        return new Room(gx*(double)STEP+STEP/2+(unit(h)-.5)*42,
                gz*(double)STEP+STEP/2+(unit(h+1)-.5)*42,155+60*unit(h+2),
                72+38*unit(h+3),38+37*unit(h+4),(int)(unit(h+5)*3));
    }
    /** Three room styles: dome, elongated cathedral and high canyon. */
    private static double roomShape(Room r,int x,int z){
        double dx=(x-r.x)/r.radius,dz=(z-r.z)/r.radius;
        if(r.style==1){dx*=.74;dz*=1.18;}
        if(r.style==2){dx*=1.35;dz*=.88;}
        return dx*dx+dz*dz;
    }
    private record Span(double horizontal,double depth,double vertical,boolean chamber,boolean lower,double head){}
    public record Column(double surface,int sea,Span[] spans,double pillar,double head,double recharge,double scale,GeoMorphCaveDetail41.Detail detail,double cascadeBottom,double springBottom){
        public Column(double surface,int sea,Span[] spans,double pillar,double head,double recharge,double scale,GeoMorphCaveDetail41.Detail detail){this(surface,sea,spans,pillar,head,recharge,scale,detail,-1,-1);}
        public Column(double surface,int sea,Span[] spans,double pillar,double head,double recharge,double scale){this(surface,sea,spans,pillar,head,recharge,scale,null);}
        public double strength(int y){
            double d=surface-y;
            if(y<=sea+12||d<0||d>MAX_DEPTH)return 0;
            if(d<32)return Math.max(recharge>.12?recharge:0,detail==null?0:detail.spring());
            double best=detail!=null&&detail.spring()>.12&&d<(springBottom>=0?springBottom:260)?detail.spring():0;
            if(cascadeBottom>=0&&d<=cascadeBottom)best=Math.max(best,recharge);
            if(recharge>.12&&cascadeBottom<0)for(var s:spans)if(s.chamber&&s.horizontal<.38&&d<=s.depth*scale)best=Math.max(best,recharge);
            for(var s:spans){
                double u=(d-s.depth*scale)/(s.vertical*scale);
                double q=s.horizontal+u*u;
                if(detail!=null&&s.chamber&&q<1)q+=detail.solid(s.horizontal,u,d,y-(Double.isFinite(s.head)?s.head:head));
                // Sparse natural supporting columns are limited to chamber cores.
                if(s.chamber&&pillar>.88&&s.horizontal<.72)q+=1.25*ease((pillar-.88)/.12);
                best=Math.max(best,Math.max(0,1-q));
            }
            return Math.max(recharge>.12&&d<50?recharge:0,best*ease((d-32)/18))*ease((y-sea-12)/16);
        }
        public double plainStrength41(int y){return detail==null?strength(y):new Column(surface,sea,spans,pillar,head,recharge,scale,null).strength(y);}
        public boolean flooded(int y){
            if(strength(y)<=.12)return false;
            if(detail!=null&&detail.spring()>.12&&surface-y<(springBottom>=0?springBottom:260))return true;
            if(recharge>.12&&surface-y<(cascadeBottom>=0?cascadeBottom:125))return true;
            // Wet floor / lower galleries only: upper vaulted space stays open.
            for(var s:spans){
                double d=surface-y,u=(d-s.depth*scale)/(s.vertical*scale);
                if(y<(Double.isFinite(s.head)?s.head:head)&&s.horizontal+u*u<.88&&(s.lower?u>-.2:u>.42))return true;
            }
            return false;
        }
    }
    public static boolean dynamicWater(Column c,int y){
        return c.detail!=null&&c.flooded(y)&&((c.detail.spring()>.12&&c.surface-y<4)||
            (c.detail.cascade()&&(c.surface-y>=27&&c.surface-y<=34||c.cascadeBottom>=0&&Math.abs(c.surface-y-c.cascadeBottom)<3)));
    }
    private static void edge(java.util.ArrayList<Span> spans,Room a,Room b,int x,int z,double ah,double bh){
        double vx=b.x-a.x,vz=b.z-a.z,dx=x-a.x,dz=z-a.z;
        double t=Math.max(0,Math.min(1,(dx*vx+dz*vz)/(vx*vx+vz*vz)));
        double offsetX=dx-vx*t,offsetZ=dz-vz*t;
        // The gallery grows near each chamber, narrowing between rooms.
        double radius=11+8*Math.abs(2*t-1);
        double q=(offsetX*offsetX+offsetZ*offsetZ)/(radius*radius);
        double stage=ah+(bh-ah)*t;
        if(q<1)spans.add(new Span(q,a.depth+(b.depth-a.depth)*t,15+10*Math.abs(2*t-1),false,false,stage));
        double lowerQ=q/(.70*.70);
        if(lowerQ<1)spans.add(new Span(lowerQ,a.depth+(b.depth-a.depth)*t+45,16,false,true,stage));
    }
    public static Column column(long seed,int x,int z,double surface,int sea,double karst,double volcanic,double fracture,long band){
        return new Engine(seed).column(x,z,surface,sea,karst,volcanic,fracture,band);
    }
    public static final class Engine {
        private final long seed;
        private final java.util.function.IntBinaryOperator ground;
        private final int sea;
        private final boolean detail,hydraulic;
        public Engine(long seed){this(seed,null,0);}
        // Absolute heads sampled once per canonical chamber. The same shared
        // endpoints produce a consistent interpolated hydraulic grade on each link.
        public Engine(long seed,java.util.function.IntBinaryOperator ground,int sea){this(seed,ground,sea,false);}
        public Engine(long seed,java.util.function.IntBinaryOperator ground,int sea,boolean detail){this(seed,ground,sea,detail,false);}
        public Engine(long seed,java.util.function.IntBinaryOperator ground,int sea,boolean detail,boolean hydraulic){this.seed=seed;this.ground=ground;this.sea=sea;this.detail=detail;this.hydraulic=hydraulic;}
        private double stage(Room room){
            if(ground==null)return Double.NaN;
            int surface=ground.applyAsInt((int)Math.round(room.x),(int)Math.round(room.z));
            double scale=Math.max(.30,Math.min(1,(surface-sea-28)/240.0));
            return Math.max(sea+12,surface-(room.depth+18)*scale);
        }
        private static final class Tile {int gx,gz;Room[][] rooms;double[][] heads;}
        private final ThreadLocal<Tile> tile=ThreadLocal.withInitial(Tile::new);
        private final ThreadLocal<Tile[]> detailedTiles=ThreadLocal.withInitial(()->new Tile[]{new Tile(),new Tile(),new Tile(),new Tile()});
        public Column column(int x,int z,double surface,int sea,double karst,double volcanic,double fracture,long band){
        // Large chambers are intentionally common inland, but not in shallow ocean crust.
        if(surface-sea<92)return new Column(surface,sea,new Span[0],0,sea,0,1);
        int gx=Math.floorDiv(x,STEP),gz=Math.floorDiv(z,STEP);
        var spans=new java.util.ArrayList<Span>(5);
        Tile t=detail?detailedTiles.get()[((gx&1)<<1)|(gz&1)]:tile.get();
        if(t.rooms==null||t.gx!=gx||t.gz!=gz){
            t.gx=gx;t.gz=gz;t.rooms=new Room[4][4];t.heads=new double[4][4];
            for(int iz=0;iz<4;iz++)for(int ix=0;ix<4;ix++){t.rooms[iz][ix]=room(gx+ix-1,gz+iz-1,seed);t.heads[iz][ix]=stage(t.rooms[iz][ix]);}
        }
        for(int iz=gz-1;iz<=gz+1;iz++)for(int ix=gx-1;ix<=gx+1;ix++){
            int j=iz-gz+1,i=ix-gx+1;
            Room a=t.rooms[j][i];double ah=t.heads[j][i];
            double q=roomShape(a,x,z);
            if(q<1)spans.add(new Span(q,a.depth,a.vertical,true,false,ah));
            edge(spans,a,t.rooms[j][i+1],x,z,ah,t.heads[j][i+1]);
            edge(spans,a,t.rooms[j+1][i],x,z,ah,t.heads[j+1][i]);
        }
        // Vertical levels have the same plan, but geological facies control floor
        // and wet-zone character. The alternating high/low room centers create
        // varied roofs instead of a single level empty plane.
        double pillar=Math.abs(Math.sin(x/21.0+Math.sin(z/39.0))*Math.sin(z/23.0+Math.sin(x/33.0)));
        double scale=Math.max(.30,Math.min(1,(surface-sea-28)/240));
        double head=band!=0?Math.min(surface-38,(int)band-65):
                surface-(185-35*karst+20*volcanic)*scale;
        double recharge=0;
        if(band!=0&&karst>.55&&Math.abs(Math.sin(x/47.0))<.10&&Math.abs(Math.sin(z/53.0))<.10)
            for(var s:spans)if(s.chamber&&s.horizontal<.38)recharge=Math.max(recharge,.75*ease((karst-.55)/.3));
        GeoMorphCaveDetail41.Detail decoration=null;
        if(detail){
            double spring=0;
            // A narrow pressure outlet on a lower gallery whose interpolated
            // hydraulic grade intersects dry ground. Never open an ocean roof.
            if(band==0&&karst>.48&&surface>sea+96&&GeoMorphCaveDetail41.springCandidate(x,z))
                for(var s:spans)if(s.lower&&s.horizontal<.15&&Double.isFinite(s.head)&&s.head>=surface+2)
                    spring=Math.max(spring,.8*ease((.15-s.horizontal)/.12)*ease((karst-.48)/.32));
            decoration=GeoMorphCaveDetail41.detail(x,z,karst,fracture,spring,recharge>.12);
        }
        double cascadeBottom=-1,springBottom=-1;
        if(hydraulic){
            for(var s:spans){
                if(recharge>.12&&s.chamber&&s.horizontal<.38)
                    cascadeBottom=Math.max(cascadeBottom,(s.depth+s.vertical*.48)*scale);
                if(decoration!=null&&decoration.spring()>.12&&s.lower&&s.horizontal<.15&&Double.isFinite(s.head)&&s.head>=surface+2)
                    springBottom=Math.max(springBottom,(s.depth+8)*scale);
            }
            double safe=Math.min(MAX_DEPTH,surface-sea-29);
            if(cascadeBottom>=0)cascadeBottom=Math.min(safe,cascadeBottom);
            if(springBottom>=0)springBottom=Math.min(safe,springBottom);
        }
        return new Column(surface,sea,spans.toArray(Span[]::new),pillar,head,recharge,scale,decoration,cascadeBottom,springBottom);
    }
    }
    // Exposed for deterministic geometry tests, not a worldgen command.
    static double[] center(long seed,int gx,int gz){Room r=room(gx,gz,seed);return new double[]{r.x,r.z,r.depth,r.radius,r.vertical};}
}
